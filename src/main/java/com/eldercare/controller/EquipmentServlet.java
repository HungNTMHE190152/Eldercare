package com.eldercare.controller;

import com.eldercare.constants.EquipmentLabels;
import com.eldercare.constants.SessionKeys;
import com.eldercare.dto.EquipmentDetails;
import com.eldercare.service.EquipmentImportService;
import com.eldercare.model.Account;
import com.eldercare.model.Role;
import com.eldercare.service.AccountService;
import com.eldercare.repository.EquipmentRepository;

import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.annotation.MultipartConfig;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.Part;

import java.io.IOException;
import java.io.InputStream;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.NoSuchElementException;
import java.util.Objects;

@WebServlet("/equipment/*")
@MultipartConfig(fileSizeThreshold = 1024 * 256, maxFileSize = 2 * 1024 * 1024, maxRequestSize = 2300000)
public final class EquipmentServlet extends HttpServlet {
    private final AccountService accounts = new AccountService();
    private final EquipmentRepository equipment = new EquipmentRepository();
    private final EquipmentImportService equipmentImport = new EquipmentImportService(equipment);

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response) throws IOException, ServletException {
        handle(request, response, false);
    }

    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response) throws IOException, ServletException {
        handle(request, response, true);
    }

    private void handle(HttpServletRequest request, HttpServletResponse response, boolean post)
            throws IOException, ServletException {
        request.setCharacterEncoding("UTF-8");
        response.setHeader("Cache-Control", "no-store");
        var session = request.getSession(false);
        if (session == null || !(session.getAttribute(SessionKeys.USER_ID) instanceof Integer userId)) {
            response.sendRedirect(request.getContextPath() + "/login");
            return;
        }
        try {
            var active = accounts.findActive(userId);
            if (active.isEmpty()) {
                session.invalidate();
                response.sendRedirect(request.getContextPath() + "/login");
                return;
            }
            Account actor = active.get();
            boolean manager = actor.role() == Role.MANAGER;
            if (!manager && actor.role() != Role.STAFF) {
                response.sendError(403);
                return;
            }
            Object csrf = session.getAttribute(SessionKeys.CSRF);
            if (post) {
                String submittedCsrf;
                try {
                    submittedCsrf = request.getParameter("csrf");
                } catch (IllegalStateException exception) {
                    response.sendError(413, "File nhập thiết bị vượt quá giới hạn 2 MB.");
                    return;
                }
                if (csrf == null || !csrf.equals(submittedCsrf)) {
                    response.sendError(403);
                    return;
                }
            }
            request.setAttribute("csrf", csrf);
            request.setAttribute("manager", manager);
            request.setAttribute("labels", EquipmentLabels.STATUS);
            request.setAttribute("categories", EquipmentLabels.CATEGORIES);
            request.setAttribute("issueStatuses", EquipmentLabels.ISSUE_STATUS);
            request.setAttribute("issuePriorities", EquipmentLabels.ISSUE_PRIORITY);
            request.setAttribute("issuePriorityOptions", EquipmentLabels.ISSUE_PRIORITIES);
            String path = Objects.toString(request.getPathInfo(), "/");
            if ("/template".equals(path)) {
                if (!manager || post) {
                    response.sendError(403);
                    return;
                }
                response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
                response.setHeader("Content-Disposition", "attachment; filename=eldercare-equipment-template.xlsx");
                response.getOutputStream().write(EquipmentImportService.xlsxTemplate());
                return;
            } else if ("/import".equals(path)) {
                if (!manager || !post || !"import".equals(request.getParameter("action"))) {
                    response.sendError(403);
                    return;
                }
                try {
                    Part file = request.getPart("file");
                    if (file == null || file.getSize() == 0) {
                        throw new IllegalArgumentException("Chọn file Excel hoặc CSV cần nhập.");
                    }
                    byte[] content;
                    try (InputStream input = file.getInputStream()) {
                        content = input.readNBytes(EquipmentImportService.MAX_BYTES + 1);
                    }
                    if (content.length > EquipmentImportService.MAX_BYTES) {
                        throw new IllegalArgumentException("File nhập thiết bị không được vượt quá 2 MB.");
                    }
                    int count = equipmentImport.importFile(actor, file.getSubmittedFileName(), content);
                    response.sendRedirect(request.getContextPath() + "/equipment?imported=" + count);
                    return;
                } catch (IllegalArgumentException | IllegalStateException exception) {
                    response.setStatus(400);
                    request.setAttribute("error", exception.getMessage());
                    request.setAttribute("items", equipment.inventory());
                    request.getRequestDispatcher("/WEB-INF/view/equipment.jsp").forward(request, response);
                    return;
                }
            } else if ("/issues".equals(path)) {
                if (!manager) {
                    response.sendError(403);
                    return;
                }
                if (post) {
                    try {
                        int issueId = number(request.getParameter("issueId"));
                        String action = request.getParameter("action");
                        if ("acceptIssue".equals(action)) {
                            equipment.acceptIssue(actor, issueId, field(request, "repairParty", 160),
                                    optionalField(request, "expectedCompletion", 10, true),
                                    field(request, "actionPlan", 1500),
                                    optionalField(request, "relocationPlan", 500),
                                    request.getParameter("residentSafetyConfirmed") != null);
                        } else if ("completeRepair".equals(action)) {
                            equipment.completeRepair(actor, issueId, field(request, "repairNotes", 1500));
                        } else if ("retryRepair".equals(action)) {
                            equipment.retryRepair(actor, issueId, field(request, "inspectionNotes", 1500));
                        } else if ("verifyIssue".equals(action)) {
                            equipment.verifyIssue(actor, issueId, field(request, "status", 30),
                                    field(request, "resolution", 1000));
                        } else {
                            response.sendError(400);
                            return;
                        }
                        response.sendRedirect(request.getContextPath() + "/equipment/issues?updated=1");
                        return;
                    } catch (IllegalArgumentException | IllegalStateException exception) {
                        response.setStatus(exception instanceof IllegalStateException ? 409 : 400);
                        request.setAttribute("error", exception.getMessage());
                    }
                }
                request.setAttribute("issues", equipment.openIssues(actor.id()));
                request.setAttribute("issueHistory", equipment.recentResolvedIssues(actor.id()));
                request.setAttribute("updated", "1".equals(request.getParameter("updated")));
                request.getRequestDispatcher("/WEB-INF/view/equipment-issues.jsp").forward(request, response);
                return;
            } else if ("/report".equals(path)) {
                if (manager) {
                    response.sendError(403);
                    return;
                }
                if (post) {
                    try {
                        if (!"reportIssue".equals(request.getParameter("action"))) {
                            throw new IllegalArgumentException("Thao tác không hợp lệ.");
                        }
                        String asset = Objects.toString(request.getParameter("asset"), "");
                        reportAsset(actor, asset, field(request, "severity", 20),
                                field(request, "details", 2000), field(request, "immediateAction", 1000));
                        response.sendRedirect(request.getContextPath() + "/equipment/report?reported=1");
                        return;
                    } catch (IllegalArgumentException | IllegalStateException exception) {
                        response.setStatus(exception instanceof IllegalStateException ? 409 : 400);
                        request.setAttribute("error", exception.getMessage());
                        request.setAttribute("selectedAsset", request.getParameter("asset"));
                    }
                }
                request.setAttribute("items", equipment.reportableAssets());
                request.setAttribute("reportSubmitted", "1".equals(request.getParameter("reported")));
                if (!post) {
                    request.setAttribute("selectedAsset", request.getParameter("asset"));
                }
                request.getRequestDispatcher("/WEB-INF/view/equipment-report.jsp").forward(request, response);
                return;
            } else if (!post && "/".equals(path)) {
                request.setAttribute("items", equipment.inventory());
                String imported = request.getParameter("imported");
                if (imported != null && imported.matches("[0-9]{1,5}")) {
                    request.setAttribute("importedCount", imported);
                }
                request.setAttribute("deleted", "1".equals(request.getParameter("deleted")));
            } else if ("/new".equals(path) || path.matches("/[1-9][0-9]{0,9}")) {
                boolean creating = "/new".equals(path);
                if (creating && !manager) {
                    response.sendError(403);
                    return;
                }
                Integer id = creating ? null : number(path.substring(1));
                request.setAttribute("creating", creating);
                if (post) {
                    try {
                        String action = request.getParameter("action");
                        if ("save".equals(action) && manager) {
                            int destination = submit(request, actor, id);
                            response.sendRedirect(request.getContextPath() + "/equipment/" + destination + "?saved=1");
                        } else if ("delete".equals(action) && manager && id != null) {
                            equipment.delete(actor, id);
                            response.sendRedirect(request.getContextPath() + "/equipment?deleted=1");
                        } else if ("reportIssue".equals(action) && id != null) {
                        equipment.reportIssue(actor, id, "MEDIUM", field(request, "details", 2000),
                                "Đã tạm ngưng sử dụng và báo Manager kiểm tra.");
                            response.sendRedirect(request.getContextPath() + "/equipment/" + id + "?reported=1");
                        } else {
                            response.sendError(403);
                        }
                        return;
                    } catch (IllegalArgumentException | IllegalStateException exception) {
                        response.setStatus(exception instanceof IllegalStateException ? 409 : 400);
                        request.setAttribute("error", exception.getMessage());
                        request.setAttribute("saveFailed", "save".equals(request.getParameter("action")));
                        request.setAttribute("issueFailed", "reportIssue".equals(request.getParameter("action")));
                    }
                }
                if (id != null) {
                    request.setAttribute("item", equipment.detail(id));
                }
                if (manager) {
                    equipment.options().forEach(request::setAttribute);
                }
                request.setAttribute("saved", "1".equals(request.getParameter("saved")));
                request.setAttribute("reported", "1".equals(request.getParameter("reported")));
            } else {
                response.sendError(404);
                return;
            }
            request.getRequestDispatcher("/WEB-INF/view/equipment.jsp").forward(request, response);
        } catch (SecurityException exception) {
            response.sendError(403);
        } catch (NoSuchElementException | IllegalArgumentException exception) {
            response.sendError(404);
        } catch (SQLException exception) {
            log("Equipment management operation failed", exception);
            response.sendError(503, "Danh mục thiết bị tạm thời không khả dụng.");
        }
    }

    private int submit(HttpServletRequest request, Account actor, Integer id) throws SQLException {
        if (!"save".equals(request.getParameter("action"))) {
            throw new IllegalArgumentException("Thao tác không hợp lệ.");
        }
        String location = Objects.toString(request.getParameter("location"), "");
        Integer floor = null;
        Integer room = null;
        if (location.startsWith("floor:")) {
            floor = number(location.substring(6));
        } else if (location.startsWith("room:")) {
            room = number(location.substring(5));
        } else if (!location.isEmpty()) {
            throw new IllegalArgumentException("Vị trí thiết bị không hợp lệ.");
        }
        return equipment.save(actor, id, new EquipmentDetails(field(request, "name", 149),
                field(request, "category", 80), optionalField(request, "manufacturer", 120),
                optionalField(request, "model", 120), optionalField(request, "serialNumber", 100),
                dateField(request, "purchaseDate"), dateField(request, "warrantyExpiry"),
                floor, room, field(request, "status", 30)));
    }

    private void reportAsset(Account actor, String selection, String severity, String details,
                             String immediateAction) throws SQLException {
        String[] parts = selection.split(":", 2);
        if (parts.length != 2) {
            throw new IllegalArgumentException("Chọn thiết bị hoặc giường cần báo cáo.");
        }
        int id = number(parts[1]);
        switch (parts[0]) {
            case "EQUIPMENT" -> equipment.reportIssue(actor, id, severity, details, immediateAction);
            case "BED" -> equipment.reportBedIssue(actor, id, severity, details, immediateAction);
            default -> throw new IllegalArgumentException("Chọn một tài sản hợp lệ.");
        }
    }

    private static String field(HttpServletRequest request, String name, int length) {
        String value = Objects.toString(request.getParameter(name), "").strip();
        if (value.isBlank() || value.length() > length) {
            throw new IllegalArgumentException("Điền đủ thông tin bắt buộc và kiểm tra độ dài nội dung.");
        }
        return value;
    }

    private static String optionalField(HttpServletRequest request, String name, int length) {
        String value = Objects.toString(request.getParameter(name), "").strip();
        if (value.isEmpty()) {
            return null;
        }
        if (value.length() > length) {
            throw new IllegalArgumentException("Một trong các trường thông tin thiết bị vượt quá độ dài cho phép.");
        }
        return value;
    }

    private static String optionalField(HttpServletRequest request, String name, int maxLength, boolean isoDate) {
        String value = optionalField(request, name, maxLength);
        if (isoDate && value != null && !value.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}")) {
            throw new IllegalArgumentException("Ngày dự kiến hoàn tất phải hợp lệ.");
        }
        return value;
    }

    private static LocalDate dateField(HttpServletRequest request, String name) {
        String value = Objects.toString(request.getParameter(name), "").strip();
        if (value.isEmpty()) {
            return null;
        }
        try {
            return LocalDate.parse(value);
        } catch (DateTimeParseException exception) {
            throw new IllegalArgumentException("Ngày mua và hạn bảo hành phải là ngày hợp lệ.");
        }
    }

    private static int number(String value) {
        try {
            int number = Integer.parseInt(value);
            if (number > 0) {
                return number;
            }
        } catch (NumberFormatException ignored) {
            // Missing and invalid IDs use the same response.
        }
        throw new IllegalArgumentException("Chọn một mục hợp lệ.");
    }
}
