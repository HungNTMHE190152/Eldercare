<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" session="false" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<!doctype html>
<html lang="vi">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>Báo hỏng thiết bị hoặc giường | ElderCare</title>
    <%@ include file="stylesheet.jspf" %>
</head>
<body>
<%@ include file="app-header.jspf" %>
<main class="shell portal">
    <div class="workflow-toolbar">
        <div>
            <p class="eyebrow">Nhân viên</p>
            <h1>Báo sự cố thiết bị hoặc giường</h1>
            <p>Ghi mức độ ảnh hưởng, dấu hiệu hỏng và biện pháp an toàn đã thực hiện để Manager ưu tiên xử lý.</p>
        </div>
        <a class="quiet-link" href="${pageContext.request.contextPath}/equipment">← Danh mục thiết bị</a>
    </div>
    <c:if test="${reportSubmitted}"><p class="workflow-status" role="status">Đã gửi báo cáo cho Manager. Thiết bị được tạm ngưng; giường đang có người già sẽ được đánh dấu để Manager bố trí an toàn trước khi sửa.</p></c:if>
    <c:if test="${not empty error}"><p class="error" role="alert"><c:out value="${error}"/></p></c:if>
    <c:choose>
        <c:when test="${empty items}">
            <section class="workflow-card"><h2>Không có tài sản cần báo cáo</h2><p>Danh mục chưa có thiết bị hoặc giường có thể báo cáo, hoặc tất cả tài sản đã có báo cáo đang được theo dõi.</p></section>
        </c:when>
        <c:otherwise>
            <form class="workflow-card workflow-action" method="post">
                <h2>Thông tin sự cố</h2>
                <input type="hidden" name="csrf" value="${csrf}">
                <label>Thiết bị hoặc giường
                    <select name="asset" required>
                        <option value="">Chọn thiết bị hoặc giường</option>
                        <c:forEach items="${items}" var="item">
                            <c:set var="assetKey" value="${item.assetType}:${item.id}"/>
                            <option value="${assetKey}" ${selectedAsset == assetKey ? 'selected' : ''}>
                                <c:out value="${item.name}"/> · <c:out value="${item.category}"/> · <c:out value="${item.location}" default="Chưa phân bổ"/> · <c:out value="${item.statusLabel}"/><c:if test="${not empty item.residentName}"> · Đang có người già: <c:out value="${item.residentName}"/></c:if>
                            </option>
                        </c:forEach>
                    </select>
                </label>
                <label>Mức độ ảnh hưởng
                    <select name="severity" required>
                        <option value="">Chọn mức độ</option>
                        <c:forEach items="${issuePriorityOptions}" var="priority">
                            <option value="${priority}" ${param.severity == priority ? 'selected' : ''}><c:out value="${issuePriorities[priority]}"/></option>
                        </c:forEach>
                    </select>
                    <small>Khẩn cấp nếu có nguy cơ gây chấn thương hoặc ảnh hưởng trực tiếp đến người già.</small>
                </label>
                <label>Mô tả tình trạng
                    <textarea name="details" rows="5" maxlength="2000" required placeholder="Ví dụ: bánh xe lăn bị kẹt; máy đo huyết áp không lên nguồn"><c:if test="${not empty error}"><c:out value="${param.details}"/></c:if></textarea>
                </label>
                <label>Biện pháp an toàn tạm thời đã thực hiện
                    <textarea name="immediateAction" rows="3" maxlength="1000" required placeholder="Ví dụ: đã ngừng sử dụng, dán cảnh báo và báo người phụ trách"><c:if test="${not empty error}"><c:out value="${param.immediateAction}"/></c:if></textarea>
                </label>
                <button class="button" type="submit" name="action" value="reportIssue">Gửi báo cáo sự cố</button>
            </form>
        </c:otherwise>
    </c:choose>
</main>
</body>
</html>
