package com.eldercare.controller;

import com.eldercare.constants.CenterTime;
import com.eldercare.constants.Constants;
import com.eldercare.constants.Message;
import com.eldercare.constants.SessionKeys;
import com.eldercare.dto.AdmissionChange;
import com.eldercare.dto.AdmissionEnrollment;
import com.eldercare.model.Account;
import com.eldercare.model.Role;
import com.eldercare.service.AccountService;
import com.eldercare.service.AdmissionPaymentService;
import com.eldercare.service.AdmissionService;
import com.eldercare.utils.AdmissionDocuments;
import com.eldercare.utils.AdmissionPdfDocuments;
import com.eldercare.utils.MedicalFormParser;
import com.eldercare.utils.SepayClient;
import com.eldercare.utils.SepayConfig;
import com.eldercare.utils.Validation;
import com.eldercare.view.View;

import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.MultipartConfig;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Set;

/**
 * Admission requests for families, staff and managers.
 * <ul>
 *   <li>GET /admissions: list, or work queues for staff and managers</li>
 *   <li>/admissions/new: family request form</li>
 *   <li>/admissions/inventory: manager adds rooms and beds</li>
 *   <li>/admissions/{id}: detail page; POST applies a workflow action</li>
 *   <li>GET /admissions/{id}/proof|medical: download an attached PDF</li>
 * </ul>
 */
@WebServlet("/admissions/*")
@MultipartConfig(maxFileSize = AdmissionDocuments.MAX_SIZE, maxRequestSize = 4L * AdmissionDocuments.MAX_SIZE + 131072)
public final class AdmissionServlet extends HttpServlet {
    private static final int MAX_NOTE = 500;
    private static final int MAX_CONTRACT_TERMS = 12000;
    private static final String ADMISSION_NOTICE_KEY = "admissionNotice";
    private static final String SEPAY_NOTICE_KEY = "sepayNotice";
    private static final String SEPAY_ERROR_KEY = "sepayError";
    private static final String SEPAY_PG_ORDER_PREFIX = "sepayPgOrder_";
    private final AccountService accounts = new AccountService();
    private final AdmissionService admissions = new AdmissionService();
    private final AdmissionPaymentService payments = new AdmissionPaymentService();
    private final AdmissionDocuments documents = new AdmissionDocuments();
    private final MedicalFormParser medicalParser = new MedicalFormParser();
    private final SepayClient sepayClient = new SepayClient();

    @Override
    protected void service(HttpServletRequest request, HttpServletResponse response) throws ServletException, IOException {
        if (!Set.of("GET", "HEAD", "POST").contains(request.getMethod())) {
            response.setHeader("Allow", "GET, HEAD, POST");
            View.displayError(response, 405);
            return;
        }
        response.setHeader("Cache-Control", "no-store");
        request.setCharacterEncoding("UTF-8");
        var session = request.getSession(false);
        if (session == null || !(session.getAttribute(SessionKeys.USER_ID) instanceof Integer id)) {
            View.redirect(request, response, "/login");
            return;
        }
        try {
            var signedIn = accounts.findActive(id);
            if (signedIn.isEmpty()) {
                session.invalidate();
                View.redirect(request, response, "/login");
                return;
            }
            var account = signedIn.get();
            request.setAttribute("account", account);
            request.setAttribute("role", account.role().name());
            request.setAttribute("csrf", session.getAttribute(SessionKeys.CSRF));
            request.setAttribute("statuses", Constants.ADMISSION_STATUS_LABELS);
            String path = Objects.toString(request.getPathInfo(), "/");
            boolean post = "POST".equals(request.getMethod());

            if ("/notifications/read".equals(path) && post) {
                if (!validToken(request, response)) {
                    return;
                }
                admissions.markNotificationsRead(account.id());
                String accept = Objects.toString(request.getHeader("Accept"), "");
                if (accept.contains("application/json") || "fetch".equals(request.getHeader("X-Requested-With"))) {
                    response.setContentType("application/json; charset=UTF-8");
                    response.getWriter().write("{\"unread\":0}");
                } else {
                    View.redirect(request, response, account.isCashier() ? "/admissions/payments" : "/admissions");
                }
                return;
            }

            if (!post && path.matches("/[1-9][0-9]{0,9}/medical")) {
                if (!account.canViewMedicalDocument()) {
                    throw new SecurityException();
                }
                int requestId = number(path.split("/")[1]);
                download(response, admissions.medicalDocumentKey(account, requestId), "medical", request.getMethod(),
                        "1".equals(request.getParameter("download")));
                return;
            }

            if ("/extract-medical".equals(path) && post) {
                if (account.role() != Role.FAMILY && account.role() != Role.ELDERLY) {
                    throw new SecurityException();
                }
                if (!validToken(request, response)) {
                    return;
                }
                extractMedicalJson(request, response);
                return;
            }

            if (!account.isAdmissionsViewer()) {
                throw new SecurityException();
            }

            if ("/".equals(path) && !post) {
                loadHeaderNotifications(request, account);
                if (session.getAttribute(ADMISSION_NOTICE_KEY) != null) {
                    request.setAttribute("notice", session.getAttribute(ADMISSION_NOTICE_KEY));
                    session.removeAttribute(ADMISSION_NOTICE_KEY);
                }
                String query = Validation.trimmed(request.getParameter("q"));
                if (query.length() > 150) {
                    query = query.substring(0, 150);
                }
                String statusFilter = Validation.trimmed(request.getParameter("status"));
                String roomFilter = Validation.trimmed(request.getParameter("room"));
                String sort = Validation.trimmed(request.getParameter("sort"));
                if (!Set.of("newest", "oldest", "start_asc", "name_asc").contains(sort)) {
                    sort = "newest";
                }
                int page = parsePositiveInt(request.getParameter("page"), 1);
                int pageSize = parsePageSize(request.getParameter("size"));
                request.setAttribute("q", query);
                request.setAttribute("statusFilter", statusFilter);
                request.setAttribute("roomFilter", roomFilter);
                request.setAttribute("sort", sort);

                var requests = admissions.list(account);
                populateListMetadata(request, account.role(), requests);
                request.setAttribute("openTransferCount", admissions.openTransferCount(account));
                List<Map<String, Object>> filtered;
                if (account.role() == Role.FAMILY || account.role() == Role.ELDERLY) {
                    filtered = filterAndSort(requests, query, statusFilter, roomFilter, sort);
                    request.setAttribute("totalBeforeFilter", requests.size());
                } else {
                    filtered = showQueue(request, account.role(), requests, query, statusFilter, roomFilter, sort);
                }
                paginate(request, filtered, page, pageSize);
                View.display(request, response, "admissions");
            } else if (!post && "/transfer-options".equals(path)) {
                var rooms = admissions.transferOptions(account, number(request.getParameter("admissionId")),
                        number(request.getParameter("roomType")));
                response.setContentType("application/json; charset=UTF-8");
                SepayClient.mapper().writeValue(response.getWriter(),rooms);
            } else if ("/transfers".equals(path)) {
                if (post) {
                    if (!validToken(request, response)) {
                        return;
                    }
                    int admissionId = number(request.getParameter("admissionId"));
                    executeAdvance(request, response, account, admissionId, true);
                } else {
                    loadHeaderNotifications(request, account);
                    showTransfers(request, response, account);
                }
            } else if ("/inventory".equals(path)) {
                if (account.role() != Role.MANAGER) {
                    throw new SecurityException();
                }
                String activeTab = "pricing".equals(request.getParameter("tab")) ? "pricing" : "beds";
                if (post) {
                    if (!validToken(request, response)) {
                        return;
                    }
                    String action = Validation.trimmed(request.getParameter("action"));
                    if ("updatePrice".equals(action)) {
                        activeTab = "pricing";
                        try {
                            String rawPrice = Validation.trimmed(request.getParameter("price"));
                            if (!Constants.AMOUNT.matcher(rawPrice).matches()) {
                                throw new IllegalArgumentException(Message.ROOM_PRICE_INVALID);
                            }
                            admissions.updateRoomTypePrice(
                                    number(request.getParameter("roomTypeId")),
                                    new BigDecimal(rawPrice),
                                    field(request, "description", 500, false));
                            session.setAttribute(ADMISSION_NOTICE_KEY, Message.FLASH_ROOM_PRICE_UPDATED);
                            View.redirect(request, response, "/admissions/inventory?tab=pricing");
                            return;
                        } catch (IllegalArgumentException | IllegalStateException exception) {
                            formError(request, response, exception);
                        }
                    } else if ("updateRoom".equals(action)) {
                        int roomId = number(request.getParameter("roomId"));
                        try {
                            String rawBedCount = Validation.trimmed(request.getParameter("bedCount"));
                            Integer desiredBeds = null;
                            if (!rawBedCount.isEmpty()) {
                                if (!rawBedCount.matches("[0-9]{1,2}")) {
                                    throw new IllegalArgumentException(Message.ADMISSION_CHOICE_INVALID);
                                }
                                desiredBeds = Integer.parseInt(rawBedCount);
                            }
                            boolean syncCodes = "yes".equals(request.getParameter("syncBedCodes"));
                            admissions.updateRoom(
                                    roomId,
                                    field(request, "roomNumber", 20, true),
                                    number(request.getParameter("roomType")),
                                    desiredBeds,
                                    syncCodes);
                            session.setAttribute(ADMISSION_NOTICE_KEY, Message.FLASH_ROOM_UPDATED);
                            View.redirect(request, response, "/admissions/inventory");
                            return;
                        } catch (IllegalArgumentException | IllegalStateException exception) {
                            request.setAttribute("openRoomId", roomId);
                            formError(request, response, exception);
                        }
                    } else if ("removeRoom".equals(action)) {
                        int roomId = number(request.getParameter("roomId"));
                        try {
                            admissions.removeRoom(roomId);
                            session.setAttribute(ADMISSION_NOTICE_KEY, Message.FLASH_ROOM_REMOVED);
                            View.redirect(request, response, "/admissions/inventory");
                            return;
                        } catch (IllegalArgumentException | IllegalStateException exception) {
                            request.setAttribute("openRoomId", roomId);
                            formError(request, response, exception);
                        }
                    } else if ("addBedToRoom".equals(action)) {
                        int roomId = number(request.getParameter("roomId"));
                        try {
                            admissions.addBedInRoom(
                                    roomId,
                                    field(request, "bed", 20, true),
                                    field(request, "bedCode", 40, false));
                            session.setAttribute(ADMISSION_NOTICE_KEY, Message.FLASH_BED_ADDED);
                            View.redirect(request, response, "/admissions/inventory");
                            return;
                        } catch (IllegalArgumentException | IllegalStateException exception) {
                            request.setAttribute("openRoomId", roomId);
                            formError(request, response, exception);
                        }
                    } else if ("updateBed".equals(action)) {
                        int roomId = number(request.getParameter("roomId"));
                        try {
                            admissions.updateBed(
                                    number(request.getParameter("bedId")),
                                    field(request, "bed", 20, true),
                                    field(request, "bedCode", 40, false));
                            session.setAttribute(ADMISSION_NOTICE_KEY, Message.FLASH_BED_UPDATED);
                            View.redirect(request, response, "/admissions/inventory");
                            return;
                        } catch (IllegalArgumentException | IllegalStateException exception) {
                            request.setAttribute("openRoomId", roomId);
                            formError(request, response, exception);
                        }
                    } else if ("toggleMaintenance".equals(action)) {
                        int roomId = number(request.getParameter("roomId"));
                        try {
                            admissions.toggleBedMaintenance(number(request.getParameter("bedId")));
                            session.setAttribute(ADMISSION_NOTICE_KEY, Message.FLASH_BED_MAINT_TOGGLED);
                            View.redirect(request, response, "/admissions/inventory");
                            return;
                        } catch (IllegalArgumentException | IllegalStateException exception) {
                            request.setAttribute("openRoomId", roomId);
                            formError(request, response, exception);
                        }
                    } else if ("removeBed".equals(action)) {
                        int roomId = number(request.getParameter("roomId"));
                        try {
                            admissions.removeBed(number(request.getParameter("bedId")));
                            session.setAttribute(ADMISSION_NOTICE_KEY, Message.FLASH_BED_REMOVED);
                            View.redirect(request, response, "/admissions/inventory");
                            return;
                        } catch (IllegalArgumentException | IllegalStateException exception) {
                            request.setAttribute("openRoomId", roomId);
                            formError(request, response, exception);
                        }
                    } else {
                        try {
                            String rawFloor = field(request, "floor", 2, true);
                            if (!rawFloor.matches("[0-9]{1,2}")) {
                                throw new IllegalArgumentException(Message.FLOOR_INVALID);
                            }
                            String rawCount = Validation.trimmed(request.getParameter("bedCount"));
                            int bedCount = 1;
                            if (!rawCount.isEmpty()) {
                                if (!rawCount.matches("[0-9]{1,2}")) {
                                    throw new IllegalArgumentException(Message.ADMISSION_CHOICE_INVALID);
                                }
                                bedCount = Integer.parseInt(rawCount);
                            }
                            int created = admissions.addRoomWithBeds(
                                    field(request, "building", 100, true),
                                    Integer.parseInt(rawFloor),
                                    field(request, "room", 20, true),
                                    number(request.getParameter("roomType")),
                                    bedCount,
                                    field(request, "bed", 20, false),
                                    field(request, "bedCode", 40, false));
                            session.setAttribute(ADMISSION_NOTICE_KEY,
                                    created > 1 ? Message.FLASH_ROOM_BEDS_ADDED.formatted(created) : Message.FLASH_BED_ADDED);
                            View.redirect(request, response, "/admissions/inventory");
                            return;
                        } catch (IllegalArgumentException | IllegalStateException exception) {
                            request.setAttribute("openAddModal", true);
                            formError(request, response, exception);
                        }
                    }
                } else if (session.getAttribute(ADMISSION_NOTICE_KEY) != null) {
                    request.setAttribute("notice", session.getAttribute(ADMISSION_NOTICE_KEY));
                    session.removeAttribute(ADMISSION_NOTICE_KEY);
                }
                loadHeaderNotifications(request, account);
                var beds = admissions.inventory();
                var rooms = admissions.inventoryRooms();
                request.setAttribute("activeTab", activeTab);
                request.setAttribute("fixedBuildings", Constants.FIXED_BUILDINGS);
                request.setAttribute("fixedFloors", Constants.FIXED_FLOORS);
                request.setAttribute("roomTypes", admissions.catalog().get("roomTypes"));
                request.setAttribute("beds", beds);
                request.setAttribute("scale", AdmissionService.scaleSummary(beds, rooms));
                request.setAttribute("openTransferCount", admissions.openTransferCount(account));
                View.display(request, response, "admission-inventory");
            } else if ("/new".equals(path)) {
                if (account.role() != Role.FAMILY && account.role() != Role.ELDERLY) {
                    throw new SecurityException();
                }
                if (post) {
                    create(request, response, account);
                } else {
                    loadHeaderNotifications(request, account);
                    showForm(request, response, account);
                }
            } else if (path.matches("/[1-9][0-9]{0,9}")) {
                int requestId = number(path.substring(1));
                if (post) {
                    advance(request, response, account, requestId);
                } else {
                    loadHeaderNotifications(request, account);
                    showDetail(request, response, account, requestId);
                }
            } else if (!post && path.matches("/[1-9][0-9]{0,9}/(proof|medical)")) {
                String[] segments = path.split("/");
                boolean asAttachment = "1".equals(request.getParameter("download"));
                download(response, admissions.detail(account, number(segments[1])).get(segments[2]), segments[2], request.getMethod(), asAttachment);
            } else if (!post && path.matches("/[1-9][0-9]{0,9}/(contract-pdf|payment-pdf)")) {
                String[] segments = path.split("/");
                int requestId = number(segments[1]);
                boolean asAttachment = "1".equals(request.getParameter("download"));
                boolean transferInvoice = "1".equals(request.getParameter("transfer"));
                var entry = admissions.detail(account, requestId);
                if ("contract-pdf".equals(segments[2])) {
                    var signed = new com.eldercare.service.StayLedger().signed(account,requestId);
                    if (signed != null) {
                        AdmissionPdfDocuments.writeHttpResponse(response,signed,"hop-dong-"+requestId+".pdf",request.getMethod(),asAttachment);
                        return;
                    }
                }
                boolean served = "contract-pdf".equals(segments[2])
                        ? AdmissionPdfDocuments.writeContractPdfResponse(response, entry, "hop-dong-" + requestId + ".pdf", request.getMethod(), asAttachment)
                        : AdmissionPdfDocuments.writeInvoicePdfResponse(response, entry,
                                (transferInvoice ? "hoa-don-doi-phong-" : "hoa-don-") + requestId + ".pdf",
                                request.getMethod(), asAttachment, transferInvoice);
                if (!served) {
                    View.displayError(response, 404);
                }
            } else if (path.matches("/[1-9][0-9]{0,9}/sepay")) {
                if (!account.isAdmissionsOperator() && account.role() != Role.ELDERLY) {
                    throw new SecurityException();
                }
                if (!post) {
                    loadHeaderNotifications(request, account);
                }
                handleSepay(request, response, account, number(path.split("/")[1]), post);
            } else if (!post && path.matches("/[1-9][0-9]{0,9}/payment-status")) {
                if (!account.isAdmissionsOperator() && account.role() != Role.ELDERLY) {
                    throw new SecurityException();
                }
                int requestId = number(path.split("/")[1]);
                var detail = payments.familySepayDetail(account, requestId, SepayConfig.fromEnvironment());
                @SuppressWarnings("unchecked")
                var invoice = (Map<String, Object>) detail.get("invoice");
                response.setContentType("application/json; charset=UTF-8");
                SepayClient.mapper().writeValue(response.getWriter(), AdmissionPaymentService.statusSnapshot(invoice));
            } else {
                View.displayError(response, 404);
            }
        } catch (SecurityException exception) {
            View.displayError(response, 403, Message.FORBIDDEN_ACTION);
        } catch (NoSuchElementException | IllegalArgumentException exception) {
            View.displayError(response, 404);
        } catch (SQLException exception) {
            log("Admission database operation failed", exception);
            View.displayError(response, 503, Message.ADMISSION_UNAVAILABLE);
        }
    }

    private void loadHeaderNotifications(HttpServletRequest request, Account account) throws SQLException {
        var tray = admissions.notificationTray(account);
        request.setAttribute("headerNotifications", tray.get("items"));
        request.setAttribute("unreadNotifications", tray.get("unread"));
    }

    private static final List<String> STATUS_ORDER = List.of(
            "PENDING", "NEEDS_DOCUMENTS", "UNDER_REVIEW", "APPROVED", "ROOM_SELECTED",
            "WAITING_CONTRACT_APPROVAL", "CONTRACT_CHANGES", "WAITING_CONFIRMATION",
            "CONFIRMED", "ADMITTED", "REJECTED", "CANCELLED");

    private static void populateListMetadata(HttpServletRequest request, Role role, List<Map<String, Object>> requests) {
        int processing = 0;
        int attention = 0;
        int admitted = 0;
        var roomOptions = new LinkedHashMap<String, String>();
        for (var row : requests) {
            String st = Objects.toString(row.get("status"), "");
            if ("ADMITTED".equals(st)) {
                admitted++;
            } else if (Set.of("NEEDS_DOCUMENTS", "CONTRACT_CHANGES", "REJECTED", "CANCELLED").contains(st)) {
                attention++;
            } else {
                processing++;
            }
            String rt = Objects.toString(row.get("roomType"), "");
            if (!rt.isBlank()) {
                roomOptions.putIfAbsent(rt, Objects.toString(row.get("roomTypeVi"), rt));
            }
        }
        var statusOptions = new LinkedHashMap<String, String>();
        for (String code : STATUS_ORDER) {
            if (role == Role.MANAGER && Constants.UNVERIFIED_ADMISSIONS.contains(code)) {
                continue;
            }
            String label = Constants.ADMISSION_STATUS_LABELS.get(code);
            if (label != null) {
                statusOptions.put(code, label);
            }
        }
        request.setAttribute("kpiTotal", requests.size());
        request.setAttribute("kpiProcessing", processing);
        request.setAttribute("kpiAttention", attention);
        request.setAttribute("kpiAdmitted", admitted);
        request.setAttribute("roomTypeOptions", roomOptions);
        request.setAttribute("statusOptions", statusOptions);
    }

    /** Splits the list into work queues: what this role has to act on now. */
    private static List<Map<String, Object>> showQueue(HttpServletRequest request, Role role, List<Map<String, Object>> requests,
                                                       String query, String statusFilter, String roomFilter, String sort) {
        var queues = role == Role.STAFF ? List.of(
                new Queue("review", "Chờ duyệt hồ sơ", Set.of("PENDING")),
                new Queue("room", "Chờ giữ giường", Set.of("APPROVED")),
                new Queue("contract", "Lập / sửa hợp đồng", Set.of("ROOM_SELECTED", "CONTRACT_CHANGES")),
                new Queue("checkin", "Chờ tiếp nhận vào ở", Set.of("CONFIRMED")),
                new Queue("transfer", "Đổi phòng", row -> row.get("pendingTransfers") instanceof Number n && n.intValue() > 0)) : List.of(
                new Queue("contract", "Chờ duyệt hợp đồng", Set.of("WAITING_CONTRACT_APPROVAL", "UNDER_REVIEW")));
        String selected = Objects.toString(request.getParameter("queue"), statusFilter.isBlank() ? "work" : "all");
        var work = requests.stream().filter(row -> queues.stream().anyMatch(queue -> queue.matches(row))).toList();
        var tabs = new ArrayList<Map<String, Object>>();
        tabs.add(Map.of("id", "work", "label", "Cần xử lý", "count", work.size()));
        tabs.add(Map.of("id", "all", "label", "Tất cả hồ sơ", "count", requests.size()));
        List<Map<String, Object>> visible = "all".equals(selected) ? requests : work;
        boolean known = "all".equals(selected) || "work".equals(selected);
        for (Queue queue : queues) {
            var matches = requests.stream().filter(queue::matches).toList();
            tabs.add(Map.of("id", queue.id(), "label", queue.label(), "count", matches.size()));
            if (queue.id().equals(selected)) {
                visible = matches;
                known = true;
            }
        }
        String selectedQueue = known ? selected : "work";
        request.setAttribute("queues", tabs);
        request.setAttribute("selectedQueue", selectedQueue);
        request.setAttribute("totalBeforeFilter", visible.size());
        return filterAndSort(visible, query, statusFilter, roomFilter, sort);
    }

    private static final int DEFAULT_PAGE_SIZE = 10;
    private static final Set<Integer> ALLOWED_PAGE_SIZES = Set.of(5, 10, 20, 50);

    private static int parsePositiveInt(String raw, int fallback) {
        String text = Validation.trimmed(raw);
        if (!text.matches("[1-9][0-9]{0,6}")) {
            return fallback;
        }
        return Integer.parseInt(text);
    }

    private static int parsePageSize(String raw) {
        int parsed = parsePositiveInt(raw, DEFAULT_PAGE_SIZE);
        return ALLOWED_PAGE_SIZES.contains(parsed) ? parsed : DEFAULT_PAGE_SIZE;
    }

    private static void paginate(HttpServletRequest request, List<Map<String, Object>> filtered, int page, int pageSize) {
        int totalFiltered = filtered.size();
        int totalPages = Math.max(1, (totalFiltered + pageSize - 1) / pageSize);
        int currentPage = Math.max(1, Math.min(page, totalPages));
        int fromIndex = (currentPage - 1) * pageSize;
        int toIndex = Math.min(fromIndex + pageSize, totalFiltered);
        List<Map<String, Object>> pageRows = totalFiltered == 0 ? List.of() : filtered.subList(fromIndex, toIndex);

        request.setAttribute("requests", pageRows);
        request.setAttribute("currentPage", currentPage);
        request.setAttribute("pageSize", pageSize);
        request.setAttribute("totalPages", totalPages);
        request.setAttribute("totalFiltered", totalFiltered);
        request.setAttribute("pageFrom", totalFiltered == 0 ? 0 : fromIndex + 1);
        request.setAttribute("pageTo", toIndex);
        request.setAttribute("pageNumbers", buildPageNumbers(currentPage, totalPages));
    }

    /** Returns page numbers to show, using 0 as an ellipsis marker when there are many pages. */
    public static List<Integer> buildPageNumbers(int currentPage, int totalPages) {
        var pages = new ArrayList<Integer>();
        if (totalPages <= 7) {
            for (int i = 1; i <= totalPages; i++) {
                pages.add(i);
            }
            return pages;
        }
        pages.add(1);
        int start = Math.max(2, currentPage - 1);
        int end = Math.min(totalPages - 1, currentPage + 1);
        if (currentPage <= 3) {
            end = 4;
        } else if (currentPage >= totalPages - 2) {
            start = totalPages - 3;
        }
        if (start > 2) {
            pages.add(0);
        }
        for (int i = start; i <= end; i++) {
            pages.add(i);
        }
        if (end < totalPages - 1) {
            pages.add(0);
        }
        pages.add(totalPages);
        return pages;
    }

    private static List<Map<String, Object>> filterAndSort(List<Map<String, Object>> rows, String query,
                                                           String statusFilter, String roomFilter, String sort) {
        String needle = query == null ? "" : query.toLowerCase(Locale.ROOT);
        String numericNeedle = needle.startsWith("#") ? needle.substring(1) : needle;
        var filtered = new ArrayList<Map<String, Object>>();
        for (var row : rows) {
            if (statusFilter != null && !statusFilter.isBlank()) {
                String rowStatus = Objects.toString(row.get("status"), "");
                if ("IN_PROGRESS".equals(statusFilter)) {
                    if (Set.of("ADMITTED", "REJECTED", "CANCELLED", "NEEDS_DOCUMENTS", "CONTRACT_CHANGES").contains(rowStatus)) {
                        continue;
                    }
                } else if ("ATTENTION".equals(statusFilter)) {
                    if (!Set.of("NEEDS_DOCUMENTS", "CONTRACT_CHANGES", "REJECTED", "CANCELLED").contains(rowStatus)) {
                        continue;
                    }
                } else if (!statusFilter.equals(rowStatus)) {
                    continue;
                }
            }
            if (roomFilter != null && !roomFilter.isBlank()
                    && !roomFilter.equals(Objects.toString(row.get("roomType"), ""))) {
                continue;
            }
            if (!needle.isBlank()) {
                String idText = Objects.toString(row.get("id"), "");
                String admCode = Objects.toString(row.get("admissionCode"), "").toLowerCase(Locale.ROOT);
                String elderly = Objects.toString(row.get("elderly"), "").toLowerCase(Locale.ROOT);
                String elderlyCccd = Objects.toString(row.get("elderlyCccd"), "").toLowerCase(Locale.ROOT);
                String family = Objects.toString(row.get("family"), "").toLowerCase(Locale.ROOT);
                String familyCccd = Objects.toString(row.get("familyCccd"), "").toLowerCase(Locale.ROOT);
                String roomType = Objects.toString(row.get("roomType"), "").toLowerCase(Locale.ROOT);
                String roomTypeVi = Objects.toString(row.get("roomTypeVi"), "").toLowerCase(Locale.ROOT);
                boolean hit = idText.equals(numericNeedle) || ("#" + idText).contains(needle)
                        || admCode.contains(needle)
                        || elderly.contains(needle) || elderlyCccd.contains(needle)
                        || family.contains(needle) || familyCccd.contains(needle)
                        || roomType.contains(needle) || roomTypeVi.contains(needle);
                if (!hit) {
                    continue;
                }
            }
            filtered.add(row);
        }
        Comparator<Map<String, Object>> cmp = switch (sort) {
            case "oldest" -> Comparator.comparingInt(r -> ((Number) r.get("id")).intValue());
            case "start_asc" -> Comparator.comparing(r -> Objects.toString(r.get("starts"), ""));
            case "name_asc" -> Comparator.comparing(r -> Objects.toString(r.get("elderly"), "").toLowerCase(Locale.ROOT));
            default -> Comparator.comparingInt((Map<String, Object> r) -> ((Number) r.get("id")).intValue()).reversed();
        };
        filtered.sort(cmp);
        return filtered;
    }

    private record Queue(String id, String label, java.util.function.Predicate<Map<String, Object>> matcher) {
        Queue(String id, String label, Set<String> statuses) {
            this(id, label, row -> statuses.contains(row.get("status")));
        }

        boolean matches(Map<String, Object> row) {
            return matcher.test(row);
        }
    }

    /** Reads the request form (1 or 2 people), stores documents and creates requests. Removes uploads on error. */
    private void create(HttpServletRequest request, HttpServletResponse response, Account account)
            throws IOException, ServletException, SQLException {
        if (!validToken(request, response)) {
            return;
        }
        String proof = null;
        String medical = null;
        String proof2 = null;
        String medical2 = null;
        boolean committed = false;
        try {
            boolean selfRegistration = account.role() == Role.ELDERLY;
            boolean dual = !selfRegistration && "2".equals(Validation.trimmed(request.getParameter("personCount")));
            LocalDate birth = date(request, "birth");
            LocalDate starts = date(request, "starts");
            int durationMonths = stayDurationMonths(request);
            LocalDate ends = AdmissionService.computeEndDate(starts, durationMonths);
            String gender = field(request, "gender", 30, true);
            if (!Constants.GENDERS.contains(gender)) {
                throw new IllegalArgumentException(Message.GENDER_REQUIRED);
            }
            var services = new HashSet<Integer>();
            String[] selected = request.getParameterValues("service");
            if (selected != null) {
                for (String value : selected) {
                    services.add(number(value));
                }
            }
            String elderlyCccd = cccd(request, "elderlyCccd");
            String familyCccd;
            String relationship;
            if (selfRegistration) {
                familyCccd = elderlyCccd;
                relationship = "Bản thân";
            } else {
                familyCccd = cccd(request, "familyCccd");
                if (elderlyCccd.equals(familyCccd)) {
                    throw new IllegalArgumentException(Message.CCCD_DUPLICATE_SAME);
                }
                relationship = field(request, "relationship", 50, true);
            }
            String authority = field(request, "authority", 255, false);
            if (selfRegistration && authority.isEmpty()) {
                authority = "Tự đăng ký trực tiếp";
            }
            String care = field(request, "care", 4000, false);
            int roomType = number(request.getParameter("roomType"));
            String rawCompanion = Validation.trimmed(request.getParameter("companionId"));
            Integer companionId = !selfRegistration && !dual && !rawCompanion.isEmpty() ? number(rawCompanion) : null;

            proof = documents.save(request.getPart("proof"), true,
                    selfRegistration ? Message.PROOF_IDENTITY_REQUIRED : Message.PROOF_REQUIRED);
            medical = documents.save(request.getPart("medical"), true, Message.MEDICAL_REQUIRED);
            var first = new AdmissionEnrollment(
                    field(request, "name", 150, true), elderlyCccd, birth, gender, field(request, "address", 500, true),
                    field(request, "history", 4000, false), field(request, "allergies", 2000, false),
                    relationship, familyCccd, authority,
                    starts, ends, care, roomType, companionId, services, proof, medical);

            if (!dual) {
                int id = admissions.create(account, first);
                committed = true;
                request.getSession().setAttribute(ADMISSION_NOTICE_KEY, Message.FLASH_ADMISSION_CREATED);
                redirect(request, response, id);
            } else {
                LocalDate birth2 = date(request, "birth2");
                String gender2 = field(request, "gender2", 30, true);
                if (!Constants.GENDERS.contains(gender2)) {
                    throw new IllegalArgumentException(Message.GENDER_REQUIRED);
                }
                String elderlyCccd2 = cccd(request, "elderlyCccd2");
                if (elderlyCccd2.equals(familyCccd)) {
                    throw new IllegalArgumentException(Message.CCCD_DUPLICATE_SAME);
                }
                if (elderlyCccd2.equals(elderlyCccd)) {
                    throw new IllegalArgumentException(Message.CCCD_DUPLICATE_PAIR);
                }
                var proof2Part = request.getPart("proof2");
                proof2 = proof2Part != null && proof2Part.getSize() > 0
                        ? documents.save(proof2Part, true, Message.PROOF_REQUIRED)
                        : documents.saveCopy(proof);
                medical2 = documents.save(request.getPart("medical2"), true, Message.MEDICAL_REQUIRED);
                String care2Raw = field(request, "care2", 4000, false);
                var second = new AdmissionEnrollment(
                        field(request, "name2", 150, true), elderlyCccd2, birth2, gender2,
                        field(request, "address2", 500, true),
                        field(request, "history2", 4000, false), field(request, "allergies2", 2000, false),
                        field(request, "relationship2", 50, true), familyCccd, authority,
                        starts, ends, care2Raw, roomType, null, services, proof2, medical2);
                boolean shareRoom = "yes".equals(request.getParameter("shareRoom"));
                int[] ids = admissions.createDual(account, first, second, shareRoom);
                committed = true;
                request.getSession().setAttribute(ADMISSION_NOTICE_KEY,
                        Message.FLASH_ADMISSION_CREATED_DUAL.formatted(ids[0], ids[1]));
                redirect(request, response, ids[0]);
            }
        } catch (IllegalArgumentException | IllegalStateException exception) {
            formError(request, response, exception);
            loadHeaderNotifications(request, account);
            showForm(request, response, account);
        } finally {
            if (!committed) {
                discard(proof, medical, proof2, medical2);
            }
        }
    }

    /** Reads one workflow action from the detail page and passes it to the service. */
    private void advance(HttpServletRequest request, HttpServletResponse response, Account account, int id)
            throws IOException, ServletException, SQLException {
        if (!validToken(request, response)) {
            return;
        }
        executeAdvance(request, response, account, id, false);
    }

    @SuppressWarnings("unchecked")
    private void showTransfers(HttpServletRequest request, HttpServletResponse response, Account account)
            throws SQLException, IOException, ServletException {
        var workspace = admissions.transferWorkspace(account);
        var transfers = (List<Map<String, Object>>) workspace.get("transfers");
        int trPending = 0;
        int trUnderReview = 0;
        int trAwaitingFamily = 0;
        int trAwaitingPayment = 0;
        int trApproved = 0;
        for (var tr : transfers) {
            Object st = tr.get("status");
            if ("PENDING".equals(st)) {
                trPending++;
            } else if ("UNDER_REVIEW".equals(st)) {
                trUnderReview++;
            } else if ("AWAITING_FAMILY".equals(st)) {
                trAwaitingFamily++;
            } else if ("AWAITING_PAYMENT".equals(st)) {
                trAwaitingPayment++;
            } else if ("APPROVED".equals(st)) {
                trApproved++;
            }
        }
        request.setAttribute("transfers", transfers);
        request.setAttribute("eligibleStays", workspace.get("eligibleStays"));
        request.setAttribute("transferRoomTypes", workspace.get("roomTypes"));
        request.setAttribute("trTotal", transfers.size());
        request.setAttribute("trPending", trPending);
        request.setAttribute("trUnderReview", trUnderReview);
        request.setAttribute("trAwaitingFamily", trAwaitingFamily);
        request.setAttribute("transferLabels", Constants.TRANSFER_STATUS_LABELS);
        request.setAttribute("trAwaitingPayment", trAwaitingPayment);
        request.setAttribute("trApproved", trApproved);
        request.setAttribute("openTransferCount", trPending + trUnderReview + trAwaitingFamily + trAwaitingPayment);
        var session = request.getSession(false);
        if (session != null && session.getAttribute(ADMISSION_NOTICE_KEY) != null) {
            request.setAttribute("notice", session.getAttribute(ADMISSION_NOTICE_KEY));
            session.removeAttribute(ADMISSION_NOTICE_KEY);
        }
        View.display(request, response, "admission-transfers");
    }

    private void executeAdvance(HttpServletRequest request, HttpServletResponse response, Account account, int id,
                                boolean fromTransfersTab)
            throws IOException, ServletException, SQLException {
        String proof = null;
        String medical = null;
        boolean committed = false;
        try {
            String action = field(request, "action", 25, true);
            boolean draft = "draft".equals(action);
            if (Set.of("reserve", "confirm", "checkIn", "checkOut", "cancel", "releaseBed",
                    "proposeTransferBed", "approveTransfer", "acceptTransfer").contains(action)
                    && !"yes".equals(request.getParameter("agreed"))) {
                throw new IllegalArgumentException(Message.CONFIRMATION_REQUIRED);
            }
            boolean noteRequired = Set.of(
                    "requestDocuments", "reject", "reviseContract", "checkOut", "cancel", "releaseBed",
                    "requestTransfer", "proposeTransferBed", "rejectTransfer").contains(action);
            int noteMax = draft ? MAX_CONTRACT_TERMS : MAX_NOTE;
            String noteMessage = noteRequired ? Message.ADMISSION_NOTE_REQUIRED.formatted(noteMax) : Message.ADMISSION_FIELD_INVALID;
            String note = Validation.text(request.getParameter("note"), noteMax, noteRequired, noteMessage);
            String rawBed = Validation.trimmed(request.getParameter("bed"));
            Integer bed = null;
            if (Set.of("reserve", "proposeTransferBed").contains(action)
                    || (Set.of("requestTransfer", "approveTransfer").contains(action) && !rawBed.isEmpty())) {
                bed = number(rawBed);
            }
            Integer targetRoomType = "requestTransfer".equals(action)
                    ? number(request.getParameter("targetRoomType")) : null;
            if ("supplement".equals(action)) {
                if (account.role() != Role.FAMILY && account.role() != Role.ELDERLY) {
                    throw new SecurityException();
                }
                proof = documents.save(request.getPart("proof"), true,
                        account.role() == Role.ELDERLY ? Message.PROOF_IDENTITY_REQUIRED : Message.PROOF_REQUIRED);
                medical = documents.save(request.getPart("medical"), false, Message.MEDICAL_REQUIRED);
            }
            Integer transferId = Set.of("proposeTransferBed","approveTransfer","rejectTransfer","acceptTransfer",
                    "declineTransfer","cancelTransfer").contains(action) ? number(request.getParameter("transferId")) : null;
            var replacedFiles = admissions.advance(account, id,
                    new AdmissionChange(action, note, bed, proof, medical, targetRoomType, transferId));
            committed = true;
            discard(replacedFiles.toArray(String[]::new));
            String flash = flashMessageForAction(action);
            if ("requestTransfer".equals(action) && admissions.hasTransferInStatus(id, "AWAITING_FAMILY")) {
                flash = "Đã tạo đề xuất chuyển giường và gửi gia đình / người cao tuổi xác nhận.";
            } else if ("requestTransfer".equals(action) && admissions.hasTransferInStatus(id, "UNDER_REVIEW")) {
                flash = Message.FLASH_TRANSFER_UNDER_REVIEW;
            } else if ("acceptTransfer".equals(action) && admissions.hasTransferInStatus(id, "AWAITING_PAYMENT")) {
                request.getSession().setAttribute(ADMISSION_NOTICE_KEY, Message.FLASH_TRANSFER_AWAITING_PAYMENT);
                View.redirect(request,response,"/admissions/" + id + "/sepay");
                return;
            }
            request.getSession().setAttribute(ADMISSION_NOTICE_KEY, flash);
            if (fromTransfersTab) {
                View.redirect(request, response, "/admissions/transfers");
            } else {
                redirect(request, response, id);
            }
        } catch (IllegalArgumentException | IllegalStateException exception) {
            formError(request, response, exception);
            loadHeaderNotifications(request, account);
            if (fromTransfersTab) {
                if ("requestTransfer".equals(request.getParameter("action"))) {
                    request.setAttribute("openCreateTransferModal", Boolean.TRUE);
                }
                showTransfers(request, response, account);
            } else {
                showDetail(request, response, account, id);
            }
        } finally {
            if (!committed) {
                discard(proof, medical);
            }
        }
    }

    private boolean validToken(HttpServletRequest request, HttpServletResponse response)
            throws IOException, ServletException {
        Object expected = request.getAttribute("csrf");
        try {
            String contentType = request.getContentType();
            if (contentType != null && contentType.toLowerCase(Locale.ROOT).startsWith("multipart/")) {
                request.getParts();
            }
            if (expected != null && expected.equals(request.getParameter(SessionKeys.CSRF))) {
                return true;
            }
            // Tomcat hides a too-large upload behind empty parameters; reading the parts reports it.
            if (request.getContentType() != null && request.getContentType().startsWith("multipart/")) {
                request.getParts();
            }
        } catch (IllegalStateException exception) {
            View.displayError(response, 413, Message.PDF_ONLY.formatted(AdmissionDocuments.MAX_MEGABYTES));
            return false;
        } catch (ServletException exception) {
            View.displayError(response, 400, Message.ADMISSION_FIELD_INVALID);
            return false;
        }
        View.displayError(response, 403, Message.INVALID_FORM_TOKEN);
        return false;
    }

    private void showForm(HttpServletRequest request, HttpServletResponse response, Account account)
            throws SQLException, IOException, ServletException {
        LocalDate today = LocalDate.now(CenterTime.ZONE);
        admissions.catalog().forEach(request::setAttribute);
        request.setAttribute("today", today.toString());
        request.setAttribute("minBirth", today.minusYears(Constants.MAX_ELDERLY_AGE).toString());
        request.setAttribute("maxBirth", today.minusYears(Constants.MIN_ELDERLY_AGE).toString());
        request.setAttribute("maxStarts", today.plusMonths(Constants.MAX_FUTURE_ADMISSION_MONTHS).toString());
        request.setAttribute("minAge", Constants.MIN_ELDERLY_AGE);
        request.setAttribute("maxAge", Constants.MAX_ELDERLY_AGE);
        request.setAttribute("maxFutureMonths", Constants.MAX_FUTURE_ADMISSION_MONTHS);
        request.setAttribute("stayTerms", Constants.STAY_TERM_MONTHS);
        request.setAttribute("defaultFamilyCccd", admissions.familyCitizenId(account.id()));
        request.setAttribute("selfRegistration", account.role() == Role.ELDERLY);
        request.setAttribute("defaultName", account.fullName());
        View.display(request, response, "admission-new");
    }

    private void showDetail(HttpServletRequest request, HttpServletResponse response, Account account, int id)
            throws SQLException, IOException, ServletException {
        var session = request.getSession(false);
        if (session != null && session.getAttribute(ADMISSION_NOTICE_KEY) != null) {
            request.setAttribute("notice", session.getAttribute(ADMISSION_NOTICE_KEY));
            session.removeAttribute(ADMISSION_NOTICE_KEY);
        }
        request.setAttribute("entry", admissions.detail(account, id));
        View.display(request, response, "admission-detail");
    }

    private static String flashMessageForAction(String action) {
        return switch (action) {
            case "supplement" -> Message.FLASH_ADMISSION_SUPPLEMENTED;
            case "verify" -> Message.FLASH_ADMISSION_VERIFIED;
            case "requestDocuments" -> Message.FLASH_ADMISSION_DOCS_REQUESTED;
            case "approve" -> Message.FLASH_ADMISSION_APPROVED;
            case "reject" -> Message.FLASH_ADMISSION_REJECTED;
            case "reserve" -> Message.FLASH_BED_RESERVED;
            case "draft" -> Message.FLASH_CONTRACT_DRAFTED;
            case "approveContract" -> Message.FLASH_CONTRACT_APPROVED;
            case "reviseContract" -> Message.FLASH_CONTRACT_REVISED;
            case "confirm" -> Message.FLASH_CONTRACT_CONFIRMED;
            case "checkIn" -> Message.FLASH_CHECKED_IN;
            case "cancel" -> Message.FLASH_ADMISSION_CANCELLED;
            case "releaseBed" -> Message.FLASH_BED_RELEASED;
            case "checkOut" -> Message.FLASH_CHECKED_OUT;
            case "requestTransfer" -> Message.FLASH_TRANSFER_REQUESTED;
            case "proposeTransferBed" -> Message.FLASH_TRANSFER_UNDER_REVIEW;
            case "approveTransfer" -> "Đã giữ giường mới và gửi đề xuất cho gia đình xác nhận.";
            case "acceptTransfer" -> "Đã chuyển phòng và lập phụ lục. Không phát sinh phí.";
            case "declineTransfer" -> "Đã từ chối đề xuất và nhả giường mới. Cư dân vẫn ở giường cũ.";
            case "rejectTransfer" -> Message.FLASH_TRANSFER_REJECTED;
            case "cancelTransfer" -> Message.FLASH_TRANSFER_CANCELLED;
            default -> "";
        };
    }

    private void handleSepay(HttpServletRequest request, HttpServletResponse response, Account account, int id, boolean post)
            throws SQLException, IOException, ServletException {
        var config = SepayConfig.fromEnvironment();
        var session = request.getSession(false);
        var entry = payments.familySepayDetail(account, id, config);
        @SuppressWarnings("unchecked")
        var invoice = (Map<String, Object>) entry.get("invoice");
        String paymentCode = invoice != null ? Objects.toString(invoice.get("paymentCode"), "") : "";
        String orderSessionKey = SEPAY_PG_ORDER_PREFIX + id;

        if (post) {
            if (!validToken(request, response)) {
                return;
            }
            String action = field(request, "action", 20, true);
            if (!"sync".equals(action)) {
                throw new IllegalArgumentException(Message.INVALID_ACTION);
            }
            try {
                boolean settledByOrder = false;
                if (config.isGatewayConfigured() && session != null
                        && session.getAttribute(orderSessionKey) instanceof String pendingOrder) {
                    var orderResult = payments.verifyAndSyncGatewayOrder(config, sepayClient, pendingOrder);
                    if (orderResult.isPresent() && (orderResult.get().applied() || orderResult.get().paid())) {
                        session.setAttribute(SEPAY_NOTICE_KEY, orderResult.get().message());
                        settledByOrder = true;
                    }
                }
                if (!settledByOrder) {
                    if (config.isGatewayConfigured() || config.isApiSyncConfigured()) {
                        var summary = payments.syncFromSepayApi(config, sepayClient, paymentCode.isBlank() ? null : paymentCode);
                        session.setAttribute(SEPAY_NOTICE_KEY, "Đã kiểm tra " + summary.checked()
                                + " giao dịch SePay: ghi nhận mới " + summary.recorded() + " khoản.");
                    } else {
                        session.setAttribute(SEPAY_NOTICE_KEY, "Hệ thống sử dụng Webhook SePay tự động. Trang sẽ tự cập nhật ngay khi ngân hàng báo có.");
                    }
                }
                View.redirect(request, response, "/admissions/" + id + "/sepay");
                return;
            } catch (IOException | InterruptedException exception) {
                if (exception instanceof InterruptedException) {
                    Thread.currentThread().interrupt();
                }
                response.setStatus(503);
                request.setAttribute("error", "Tạm thời không thể kiểm tra giao dịch SePay: " + exception.getMessage());
            }
        } else {
            String pgState = Objects.toString(request.getParameter("pg"), "");
            if (!pgState.isBlank() && session != null) {
                if ("success".equals(pgState) && config.isGatewayConfigured()) {
                    String orderParam = Objects.toString(request.getParameter("order"), "").strip();
                    String orderInvoice = orderParam.matches("[A-Za-z0-9_-]{4,100}") ? orderParam
                            : session.getAttribute(orderSessionKey) instanceof String saved ? saved : "";
                    if (!orderInvoice.isEmpty() && invoice != null
                            && invoice.get("invoiceId") instanceof Integer expectedInvoiceId
                            && config.extractInvoiceId(orderInvoice, "").orElse(-1) == expectedInvoiceId) {
                        try {
                            var verified = payments.verifyAndSyncGatewayOrder(config, sepayClient, orderInvoice);
                            if (verified.isPresent()) {
                                session.setAttribute(SEPAY_NOTICE_KEY, verified.get().message());
                            } else {
                                session.setAttribute(SEPAY_NOTICE_KEY, "Đang chờ SePay xác nhận đơn " + orderInvoice + ". Vui lòng kiểm tra lại sau ít giây.");
                            }
                        } catch (IOException | InterruptedException exception) {
                            if (exception instanceof InterruptedException) {
                                Thread.currentThread().interrupt();
                            }
                            session.setAttribute(SEPAY_ERROR_KEY, "Không thể xác minh đơn SePay vừa chuyển về: " + exception.getMessage());
                        }
                    }
                } else if ("cancel".equals(pgState)) {
                    session.setAttribute(SEPAY_NOTICE_KEY, "Bạn đã hủy thanh toán trên cổng SePay.");
                } else if ("error".equals(pgState)) {
                    session.setAttribute(SEPAY_ERROR_KEY, "Thanh toán trên cổng SePay chưa thành công. Vui lòng thử lại.");
                }
                View.redirect(request, response, "/admissions/" + id + "/sepay");
                return;
            }
            if (session != null) {
                if (session.getAttribute(SEPAY_NOTICE_KEY) != null) {
                    request.setAttribute("notice", session.getAttribute(SEPAY_NOTICE_KEY));
                    session.removeAttribute(SEPAY_NOTICE_KEY);
                }
                if (session.getAttribute(SEPAY_ERROR_KEY) != null) {
                    request.setAttribute("error", session.getAttribute(SEPAY_ERROR_KEY));
                    session.removeAttribute(SEPAY_ERROR_KEY);
                }
            }
        }

        if (config.isGatewayConfigured() && invoice != null && invoice.get("invoiceId") instanceof Integer invoiceId
                && Boolean.TRUE.equals(invoice.get("collectible")) && !Boolean.TRUE.equals(invoice.get("paid"))) {
            BigDecimal balance = (BigDecimal) invoice.get("balance");
            if (balance != null && balance.signum() > 0) {
                String orderInvoiceNumber = config.gatewayOrderInvoiceNumber(invoiceId);
                if (session != null) {
                    session.setAttribute(orderSessionKey, orderInvoiceNumber);
                }
                String callbackBase = config.resolveAppBaseUrl(request) + "/admissions/" + id + "/sepay";
                String encodedOrder = URLEncoder.encode(orderInvoiceNumber, StandardCharsets.UTF_8);
                var pgFields = config.buildGatewayCheckoutFields(
                        orderInvoiceNumber,
                        balance,
                        "Thanh toan ho so #" + id + " " + paymentCode,
                        account.role().name() + "-" + account.id(),
                        null,
                        callbackBase + "?pg=success&order=" + encodedOrder,
                        callbackBase + "?pg=error&order=" + encodedOrder,
                        callbackBase + "?pg=cancel&order=" + encodedOrder
                );
                request.setAttribute("pgCheckoutUrl", config.checkoutInitUrl());
                request.setAttribute("pgFields", pgFields);
                request.setAttribute("pgOrderInvoice", orderInvoiceNumber);
            }
        }
        request.setAttribute("entry", entry);
        View.display(request, response, "admission-sepay");
    }

    private void download(HttpServletResponse response, Object key, String kind, String method, boolean asAttachment) throws IOException {
        String keyText = (String) key;
        var path = documents.path(keyText);
        if (path == null || !Files.isRegularFile(path)) {
            View.displayError(response, 404);
            return;
        }
        String ext = AdmissionDocuments.extensionOf(keyText);
        response.setContentType(AdmissionDocuments.contentType(keyText));
        response.setHeader("X-Content-Type-Options", "nosniff");
        response.setHeader("X-Frame-Options", "SAMEORIGIN");
        String disposition = asAttachment ? "attachment" : "inline";
        response.setHeader("Content-Disposition", disposition + "; filename=\"" + kind + (ext != null ? ext : ".pdf") + "\"");
        response.setContentLengthLong(Files.size(path));
        if (!"HEAD".equals(method)) {
            Files.copy(path, response.getOutputStream());
        }
    }

    private void extractMedicalJson(HttpServletRequest request, HttpServletResponse response)
            throws IOException, ServletException {
        response.setContentType("application/json; charset=UTF-8");
        response.setHeader("Cache-Control", "no-store");
        var out = new LinkedHashMap<String, Object>();
        try {
            var part = request.getPart("file");
            if (part == null || part.getSize() == 0) {
                throw new IllegalArgumentException(Message.MEDICAL_REQUIRED);
            }
            byte[] bytes;
            try (var in = part.getInputStream()) {
                bytes = in.readNBytes(AdmissionDocuments.MAX_SIZE + 1);
            }
            var extracted = medicalParser.parse(bytes);
            out.put("success", true);
            out.put("data", extracted.toMap());
            SepayClient.mapper().writeValue(response.getWriter(), out);
        } catch (IllegalArgumentException | IllegalStateException exception) {
            response.setStatus(400);
            out.put("success", false);
            out.put("error", exception.getMessage());
            SepayClient.mapper().writeValue(response.getWriter(), out);
        } catch (IOException exception) {
            response.setStatus(500);
            out.put("success", false);
            out.put("error", "Không thể đọc tệp bệnh án: " + exception.getMessage());
            SepayClient.mapper().writeValue(response.getWriter(), out);
        }
    }

    private void discard(String... keys) {
        for (String key : keys) {
            try {
                documents.discard(key);
            } catch (IOException exception) {
                log("Could not remove uncommitted admission upload", exception);
            }
        }
    }

    private static String field(HttpServletRequest request, String name, int max, boolean required) {
        return Validation.text(request.getParameter(name), max, required, Message.ADMISSION_FIELD_INVALID);
    }

    private static String cccd(HttpServletRequest request, String name) {
        String value = Validation.trimmed(request.getParameter(name));
        if (!Constants.CCCD.matcher(value).matches()) {
            throw new IllegalArgumentException(Message.CCCD_INVALID);
        }
        return value;
    }

    private static LocalDate date(HttpServletRequest request, String name) {
        var value = Validation.date(field(request, name, 10, true), Message.ADMISSION_DATE_INVALID);
        if (value.getYear() < 1753 || value.getYear() > 9998) {
            throw new IllegalArgumentException(Message.ADMISSION_YEAR_INVALID);
        }
        return value;
    }

    private static int stayDurationMonths(HttpServletRequest request) {
        String raw = Validation.trimmed(request.getParameter("durationMonths"));
        if (!raw.matches("[0-9]{1,2}")) {
            throw new IllegalArgumentException(Message.ADMISSION_TERM_INVALID);
        }
        int months = Integer.parseInt(raw);
        if (!Constants.STAY_TERM_MONTHS.contains(months)) {
            throw new IllegalArgumentException(Message.ADMISSION_TERM_INVALID);
        }
        return months;
    }

    private static int number(String input) {
        return Validation.positiveId(input, Message.ADMISSION_CHOICE_INVALID);
    }

    /** 409 for a conflict with the current data, 400 for invalid input. */
    private static void formError(HttpServletRequest request, HttpServletResponse response, RuntimeException exception) {
        response.setStatus(exception instanceof IllegalStateException ? 409 : 400);
        request.setAttribute("error", exception.getMessage());
    }

    private static void redirect(HttpServletRequest request, HttpServletResponse response, int id) throws IOException {
        View.redirect(request, response, "/admissions/" + id);
    }
}
