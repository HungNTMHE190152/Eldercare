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
@MultipartConfig(maxFileSize = AdmissionDocuments.MAX_SIZE, maxRequestSize = 2L * AdmissionDocuments.MAX_SIZE + 65536)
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

            if (!account.isAdmissionsOperator()) {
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
                List<Map<String, Object>> filtered;
                if (account.role() == Role.FAMILY) {
                    filtered = filterAndSort(requests, query, statusFilter, roomFilter, sort);
                    request.setAttribute("totalBeforeFilter", requests.size());
                } else {
                    filtered = showQueue(request, account.role(), requests, query, statusFilter, roomFilter, sort);
                }
                paginate(request, filtered, page, pageSize);
                View.display(request, response, "admissions");
            } else if ("/inventory".equals(path)) {
                if (account.role() != Role.MANAGER) {
                    throw new SecurityException();
                }
                if (post) {
                    if (!validToken(request, response)) {
                        return;
                    }
                    try {
                        String rawFloor = field(request, "floor", 2, true);
                        if (!rawFloor.matches("[0-9]{1,2}")) {
                            throw new IllegalArgumentException(Message.FLOOR_INVALID);
                        }
                        admissions.addBed(field(request, "building", 100, true), Integer.parseInt(rawFloor),
                                field(request, "room", 20, true), field(request, "bed", 20, true),
                                number(request.getParameter("roomType")));
                        View.redirect(request, response, "/admissions/inventory");
                        return;
                    } catch (IllegalArgumentException | IllegalStateException exception) {
                        formError(request, response, exception);
                    }
                }
                loadHeaderNotifications(request, account);
                request.setAttribute("roomTypes", admissions.catalog().get("roomTypes"));
                request.setAttribute("beds", admissions.inventory());
                View.display(request, response, "admission-inventory");
            } else if ("/new".equals(path)) {
                if (account.role() != Role.FAMILY) {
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
            } else if (path.matches("/[1-9][0-9]{0,9}/sepay")) {
                if (!post) {
                    loadHeaderNotifications(request, account);
                }
                handleSepay(request, response, account, number(path.split("/")[1]), post);
            } else if (!post && path.matches("/[1-9][0-9]{0,9}/payment-status")) {
                int requestId = number(path.split("/")[1]);
                var detail = admissions.detail(account, requestId);
                @SuppressWarnings("unchecked")
                var invoice = (Map<String, Object>) detail.get("initialPayment");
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
                new Queue("review", "Chờ xác minh", Set.of("PENDING")),
                new Queue("room", "Chờ giữ giường", Set.of("APPROVED")),
                new Queue("contract", "Lập / sửa hợp đồng", Set.of("ROOM_SELECTED", "CONTRACT_CHANGES")),
                new Queue("checkin", "Chờ tiếp nhận vào ở", Set.of("CONFIRMED"))) : List.of(
                new Queue("review", "Chờ duyệt lưu trú", Set.of("UNDER_REVIEW")),
                new Queue("contract", "Chờ duyệt hợp đồng", Set.of("WAITING_CONTRACT_APPROVAL")));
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
                String elderly = Objects.toString(row.get("elderly"), "").toLowerCase(Locale.ROOT);
                String elderlyCccd = Objects.toString(row.get("elderlyCccd"), "").toLowerCase(Locale.ROOT);
                String family = Objects.toString(row.get("family"), "").toLowerCase(Locale.ROOT);
                String familyCccd = Objects.toString(row.get("familyCccd"), "").toLowerCase(Locale.ROOT);
                String roomType = Objects.toString(row.get("roomType"), "").toLowerCase(Locale.ROOT);
                String roomTypeVi = Objects.toString(row.get("roomTypeVi"), "").toLowerCase(Locale.ROOT);
                boolean hit = idText.equals(numericNeedle) || ("#" + idText).contains(needle)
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

    private record Queue(String id, String label, Set<String> statuses) {
        boolean matches(Map<String, Object> row) {
            return statuses.contains(row.get("status"));
        }
    }

    /** Reads the request form, stores the PDFs and creates the request. PDFs are removed if anything fails. */
    private void create(HttpServletRequest request, HttpServletResponse response, Account account)
            throws IOException, ServletException, SQLException {
        if (!validToken(request, response)) {
            return;
        }
        String proof = null;
        String medical = null;
        boolean committed = false;
        try {
            LocalDate birth = date(request, "birth");
            LocalDate starts = date(request, "starts");
            LocalDate ends = date(request, "ends");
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
            String familyCccd = cccd(request, "familyCccd");
            if (elderlyCccd.equals(familyCccd)) {
                throw new IllegalArgumentException(Message.CCCD_DUPLICATE_SAME);
            }
            String rawCompanion = Validation.trimmed(request.getParameter("companionId"));
            Integer companionId = rawCompanion.isEmpty() ? null : number(rawCompanion);
            proof = documents.save(request.getPart("proof"), true);
            medical = documents.save(request.getPart("medical"), false);
            int id = admissions.create(account, new AdmissionEnrollment(
                    field(request, "name", 150, true), elderlyCccd, birth, gender, field(request, "address", 500, true),
                    field(request, "history", 4000, false), field(request, "allergies", 2000, false),
                    field(request, "relationship", 50, true), familyCccd, field(request, "authority", 255, false),
                    starts, ends, field(request, "care", 4000, false), number(request.getParameter("roomType")),
                    companionId, services, proof, medical));
            committed = true;
            request.getSession().setAttribute(ADMISSION_NOTICE_KEY, Message.FLASH_ADMISSION_CREATED);
            redirect(request, response, id);
        } catch (IllegalArgumentException | IllegalStateException exception) {
            formError(request, response, exception);
            loadHeaderNotifications(request, account);
            showForm(request, response, account);
        } finally {
            if (!committed) {
                discard(proof, medical);
            }
        }
    }

    /** Reads one workflow action from the detail page and passes it to the service. */
    private void advance(HttpServletRequest request, HttpServletResponse response, Account account, int id)
            throws IOException, ServletException, SQLException {
        if (!validToken(request, response)) {
            return;
        }
        String proof = null;
        String medical = null;
        boolean committed = false;
        try {
            String action = field(request, "action", 25, true);
            boolean draft = "draft".equals(action);
            if (Set.of("reserve", "confirm", "checkIn", "checkOut", "cancel", "releaseBed").contains(action) && !"yes".equals(request.getParameter("agreed"))) {
                throw new IllegalArgumentException(Message.CONFIRMATION_REQUIRED);
            }
            boolean noteRequired = draft || Set.of("requestDocuments", "reject", "reviseContract", "checkOut", "cancel", "releaseBed").contains(action);
            int noteMax = draft ? MAX_CONTRACT_TERMS : MAX_NOTE;
            String noteMessage = draft ? Message.CONTRACT_TERMS_REQUIRED.formatted(noteMax)
                    : noteRequired ? Message.ADMISSION_NOTE_REQUIRED.formatted(noteMax) : Message.ADMISSION_FIELD_INVALID;
            String note = Validation.text(request.getParameter("note"), noteMax, noteRequired, noteMessage);
            Integer bed = "reserve".equals(action) ? number(request.getParameter("bed")) : null;
            if ("supplement".equals(action)) {
                if (account.role() != Role.FAMILY) {
                    throw new SecurityException();
                }
                proof = documents.save(request.getPart("proof"), true);
                medical = documents.save(request.getPart("medical"), false);
            }
            var replacedFiles = admissions.advance(account, id, new AdmissionChange(action, note, bed, proof, medical));
            committed = true;
            discard(replacedFiles.toArray(String[]::new));
            request.getSession().setAttribute(ADMISSION_NOTICE_KEY, flashMessageForAction(action));
            redirect(request, response, id);
        } catch (IllegalArgumentException | IllegalStateException exception) {
            formError(request, response, exception);
            loadHeaderNotifications(request, account);
            showDetail(request, response, account, id);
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
        admissions.catalog().forEach(request::setAttribute);
        request.setAttribute("today", LocalDate.now(CenterTime.ZONE).toString());
        request.setAttribute("defaultFamilyCccd", admissions.familyCitizenId(account.id()));
        request.setAttribute("companionCandidates", admissions.companionCandidates(account.id()));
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
                        "FAMILY-" + account.id(),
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
        var path = documents.path((String) key);
        if (path == null || !Files.isRegularFile(path)) {
            View.displayError(response, 404);
            return;
        }
        response.setContentType("application/pdf");
        response.setHeader("X-Content-Type-Options", "nosniff");
        response.setHeader("X-Frame-Options", "SAMEORIGIN");
        String disposition = asAttachment ? "attachment" : "inline";
        response.setHeader("Content-Disposition", disposition + "; filename=\"" + kind + ".pdf\"");
        response.setContentLengthLong(Files.size(path));
        if (!"HEAD".equals(method)) {
            Files.copy(path, response.getOutputStream());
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
