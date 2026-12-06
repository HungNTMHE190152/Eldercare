package com.eldercare.controller;

import com.eldercare.dto.AdmissionChange;
import com.eldercare.dto.AdmissionEnrollment;

import com.eldercare.utils.AdmissionDocuments;
import com.eldercare.repository.AdmissionStore;
import com.eldercare.model.Account;
import com.eldercare.repository.Accounts;
import com.eldercare.model.Role;
import com.eldercare.constants.SessionKeys;
import com.eldercare.constants.CenterTime;

import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.MultipartConfig;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.nio.file.Files;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Set;

@WebServlet("/admissions/*")
@MultipartConfig(maxFileSize = AdmissionDocuments.MAX_SIZE, maxRequestSize = 2L * AdmissionDocuments.MAX_SIZE + 65536)
public final class AdmissionServlet extends HttpServlet {
    private final Accounts accounts = new Accounts();
    private final AdmissionStore admissions = new AdmissionStore();
    private final AdmissionDocuments documents = new AdmissionDocuments();

    @Override
    protected void service(HttpServletRequest request, HttpServletResponse response) throws ServletException, IOException {
        if (!Set.of("GET", "HEAD", "POST").contains(request.getMethod())) {
            response.setHeader("Allow", "GET, HEAD, POST");
            response.sendError(405);
            return;
        }
        response.setHeader("Cache-Control", "no-store");
        request.setCharacterEncoding("UTF-8");
        var session = request.getSession(false);
        if (session == null || !(session.getAttribute(SessionKeys.USER_ID) instanceof Integer id)) {
            response.sendRedirect(request.getContextPath() + "/login");
            return;
        }
        try {
            var signedIn = accounts.findActive(id);
            if (signedIn.isEmpty()) {
                session.invalidate();
                response.sendRedirect(request.getContextPath() + "/login");
                return;
            }
            var account = signedIn.get();
            if (!account.isAdmissionsOperator()) {
                throw new SecurityException();
            }
            request.setAttribute("account", account);
            request.setAttribute("role", account.role().name());
            request.setAttribute("csrf", session.getAttribute(SessionKeys.CSRF));
            request.setAttribute("statuses", AdmissionStore.STATUS_LABELS);
            String path = Objects.toString(request.getPathInfo(), "/");
            boolean post = "POST".equals(request.getMethod());

            if ("/".equals(path) && !post) {
                var requests = admissions.list(account);
                if (account.role() == Role.FAMILY) {
                    request.setAttribute("requests", requests);
                    request.setAttribute("notifications", admissions.notifications(account.id()));
                } else {
                    showQueue(request, account.role(), requests);
                }
                render(request, response, "admissions");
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
                            throw new IllegalArgumentException("Tầng phải là số từ 0 đến 99.");
                        }
                        admissions.addBed(field(request, "building", 100, true), Integer.parseInt(rawFloor),
                                field(request, "room", 20, true), field(request, "bed", 20, true),
                                number(request.getParameter("roomType")));
                        response.sendRedirect(request.getContextPath() + "/admissions/inventory");
                        return;
                    } catch (IllegalArgumentException | IllegalStateException exception) {
                        formError(request, response, exception);
                    }
                }
                request.setAttribute("roomTypes", admissions.catalog().get("roomTypes"));
                request.setAttribute("beds", admissions.inventory());
                render(request, response, "admission-inventory");
            } else if ("/new".equals(path)) {
                if (account.role() != Role.FAMILY) {
                    throw new SecurityException();
                }
                if (post) {
                    create(request, response, account);
                } else {
                    showForm(request, response);
                }
            } else if (path.matches("/[1-9][0-9]{0,9}")) {
                int requestId = number(path.substring(1));
                if (post) {
                    advance(request, response, account, requestId);
                } else {
                    showDetail(request, response, account, requestId);
                }
            } else if (!post && path.matches("/[1-9][0-9]{0,9}/(proof|medical)")) {
                String[] segments = path.split("/");
                download(response, admissions.detail(account, number(segments[1])).get(segments[2]), segments[2], request.getMethod());
            } else {
                response.sendError(404);
            }
        } catch (SecurityException exception) {
            response.sendError(403, "Bạn không có quyền thực hiện thao tác này.");
        } catch (NoSuchElementException | IllegalArgumentException exception) {
            response.sendError(404);
        } catch (SQLException exception) {
            log("Admission database operation failed", exception);
            response.sendError(503, "Hệ thống hồ sơ tạm thời không khả dụng. Vui lòng thử lại.");
        }
    }

    private static void showQueue(HttpServletRequest request, Role role, List<Map<String, Object>> requests) {
        var queues = role == Role.STAFF ? List.of(
                new Queue("review", "Chờ xác minh", Set.of("PENDING")),
                new Queue("room", "Chờ giữ giường", Set.of("APPROVED")),
                new Queue("contract", "Cần lập hoặc sửa hợp đồng", Set.of("ROOM_SELECTED", "CONTRACT_CHANGES")),
                new Queue("checkin", "Chờ check-in", Set.of("CONFIRMED"))) : List.of(
                new Queue("review", "Chờ duyệt lưu trú", Set.of("UNDER_REVIEW")),
                new Queue("contract", "Chờ duyệt hợp đồng", Set.of("WAITING_CONTRACT_APPROVAL")));
        String selected = Objects.toString(request.getParameter("queue"), "work");
        var work = requests.stream().filter(row -> queues.stream().anyMatch(queue -> queue.matches(row))).toList();
        var tabs = new java.util.ArrayList<Map<String, Object>>();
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
        request.setAttribute("queues", tabs);
        request.setAttribute("selectedQueue", known ? selected : "work");
        request.setAttribute("requests", visible);
    }

    private record Queue(String id, String label, Set<String> statuses) {
        boolean matches(Map<String, Object> row) {
            return statuses.contains(row.get("status"));
        }
    }

    private void create(HttpServletRequest request, HttpServletResponse response, Account account)
            throws IOException, ServletException, SQLException {
        if (!validToken(request, response)) {
            return;
        }
        String proof = null;
        String medical = null;
        boolean committed = false;
        try {
            LocalDate today = LocalDate.now(CenterTime.ZONE);
            LocalDate birth = date(request, "birth");
            LocalDate starts = date(request, "starts");
            LocalDate ends = date(request, "ends");
            if (birth.isAfter(today) || starts.isBefore(today) || !ends.isAfter(starts)) {
                throw new IllegalArgumentException("Kiểm tra ngày sinh, ngày dự kiến vào và ngày dự kiến kết thúc.");
            }
            String gender = field(request, "gender", 30, true);
            if (!Set.of("Nam", "Nữ", "Khác").contains(gender)) {
                throw new IllegalArgumentException("Vui lòng chọn giới tính.");
            }
            var services = new HashSet<Integer>();
            String[] selected = request.getParameterValues("service");
            if (selected != null) {
                for (String value : selected) {
                    services.add(number(value));
                }
            }
            proof = documents.save(request.getPart("proof"), true);
            medical = documents.save(request.getPart("medical"), false);
            int id = admissions.create(account, new AdmissionEnrollment(
                    field(request, "name", 150, true), birth, gender, field(request, "address", 500, true),
                    field(request, "history", 4000, false), field(request, "allergies", 2000, false),
                    field(request, "relationship", 50, true), field(request, "authority", 255, false),
                    starts, ends, field(request, "care", 4000, false), number(request.getParameter("roomType")),
                    services, proof, medical));
            committed = true;
            redirect(request, response, id);
        } catch (IllegalArgumentException | IllegalStateException exception) {
            formError(request, response, exception);
            showForm(request, response);
        } finally {
            if (!committed) {
                discard(proof, medical);
            }
        }
    }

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
            if (Set.of("reserve", "confirm", "checkIn").contains(action) && !"yes".equals(request.getParameter("agreed"))) {
                throw new IllegalArgumentException("Vui lòng đánh dấu xác nhận trước khi tiếp tục.");
            }
            boolean noteRequired = draft || Set.of("requestDocuments", "reject", "reviseContract").contains(action);
            String note = field(request, "note", draft ? 12000 : 500, noteRequired);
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
            redirect(request, response, id);
        } catch (IllegalArgumentException | IllegalStateException exception) {
            formError(request, response, exception);
            showDetail(request, response, account, id);
        } finally {
            if (!committed) {
                discard(proof, medical);
            }
        }
    }

    private boolean validToken(HttpServletRequest request, HttpServletResponse response) throws IOException {
        Object expected = request.getAttribute("csrf");
        try {
            if (expected != null && expected.equals(request.getParameter(SessionKeys.CSRF))) {
                return true;
            }
        } catch (IllegalStateException exception) {
            response.sendError(413, "Tệp tải lên vượt quá dung lượng cho phép.");
            return false;
        }
        response.sendError(403, "Phiên biểu mẫu không hợp lệ.");
        return false;
    }

    private void showForm(HttpServletRequest request, HttpServletResponse response)
            throws SQLException, IOException, ServletException {
        admissions.catalog().forEach(request::setAttribute);
        request.setAttribute("today", LocalDate.now(CenterTime.ZONE).toString());
        render(request, response, "admission-new");
    }

    private void showDetail(HttpServletRequest request, HttpServletResponse response, Account account, int id)
            throws SQLException, IOException, ServletException {
        request.setAttribute("entry", admissions.detail(account, id));
        render(request, response, "admission-detail");
    }

    private void download(HttpServletResponse response, Object key, String kind, String method) throws IOException {
        var path = documents.path((String) key);
        if (path == null || !Files.isRegularFile(path)) {
            response.sendError(404);
            return;
        }
        response.setContentType("application/pdf");
        response.setHeader("X-Content-Type-Options", "nosniff");
        response.setHeader("Content-Disposition", "attachment; filename=\"" + kind + ".pdf\"");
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
        String value = Objects.toString(request.getParameter(name), "").strip();
        if (value.length() > max || required && value.isEmpty()) {
            throw new IllegalArgumentException("Vui lòng điền đủ thông tin bắt buộc và kiểm tra độ dài nội dung.");
        }
        return value.isEmpty() ? null : value;
    }

    private static LocalDate date(HttpServletRequest request, String name) {
        try {
            var value = LocalDate.parse(field(request, name, 10, true));
            if (value.getYear() < 1753 || value.getYear() > 9998) {
                throw new IllegalArgumentException("Năm trong hồ sơ không hợp lệ.");
            }
            return value;
        } catch (DateTimeParseException exception) {
            throw new IllegalArgumentException("Vui lòng kiểm tra các trường ngày tháng.");
        }
    }

    private static int number(String input) {
        try {
            int number = Integer.parseInt(input);
            if (number > 0) {
                return number;
            }
        } catch (NumberFormatException ignored) {
            // All invalid identifiers receive the same response.
        }
        throw new IllegalArgumentException("Vui lòng chọn một giá trị hợp lệ.");
    }

    private static void formError(HttpServletRequest request, HttpServletResponse response, RuntimeException exception) {
        response.setStatus(exception instanceof IllegalStateException ? 409 : 400);
        request.setAttribute("error", exception.getMessage());
    }

    private static void redirect(HttpServletRequest request, HttpServletResponse response, int id) throws IOException {
        response.sendRedirect(request.getContextPath() + "/admissions/" + id);
    }

    private static void render(HttpServletRequest request, HttpServletResponse response, String view)
            throws ServletException, IOException {
        request.getRequestDispatcher("/WEB-INF/view/" + view + ".jsp").forward(request, response);
    }
}
