<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" session="false" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<c:set var="reportableCount" value="0"/>
<c:forEach items="${items}" var="candidate"><c:if test="${candidate.status != 'RETIRED'}"><c:set var="reportableCount" value="${reportableCount + 1}"/></c:if></c:forEach>
<!doctype html>
<html lang="vi">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>Báo thiết bị hỏng | ElderCare</title>
    <%@ include file="stylesheet.jspf" %>
</head>
<body>
<%@ include file="app-header.jspf" %>
<main class="shell portal">
    <div class="workflow-toolbar">
        <div>
            <p class="eyebrow">Nhân viên</p>
            <h1>Báo thiết bị hỏng</h1>
            <p>Chọn thiết bị và mô tả vấn đề. Thiết bị sẽ tạm ngưng sử dụng để chờ Manager kiểm tra.</p>
        </div>
        <a class="quiet-link" href="${pageContext.request.contextPath}/equipment">← Danh mục thiết bị</a>
    </div>
    <c:if test="${not empty error}"><p class="error" role="alert"><c:out value="${error}"/></p></c:if>
    <c:choose>
        <c:when test="${reportableCount == 0}">
            <section class="workflow-card"><h2>Không có thiết bị để báo cáo</h2><p>Danh mục chưa có thiết bị hoặc toàn bộ thiết bị đã ngừng sử dụng.</p></section>
        </c:when>
        <c:otherwise>
            <form class="workflow-card workflow-action" method="post">
                <h2>Thông tin báo cáo</h2>
                <input type="hidden" name="csrf" value="${csrf}">
                <label>Thiết bị
                    <select name="equipmentId" required>
                        <option value="">Chọn thiết bị</option>
                        <c:forEach items="${items}" var="item">
                            <c:if test="${item.status != 'RETIRED'}">
                                <option value="${item.id}" ${selectedEquipment == item.id ? 'selected' : ''}>
                                    <c:out value="${item.name}"/> · <c:out value="${item.location}" default="Chưa phân bổ"/> · <c:out value="${labels[item.status]}" default="${item.status}"/>
                                </option>
                            </c:if>
                        </c:forEach>
                    </select>
                </label>
                <label>Mô tả tình trạng
                    <textarea name="details" rows="5" maxlength="2000" required placeholder="Ví dụ: bánh xe lăn bị kẹt; máy đo huyết áp không lên nguồn"><c:if test="${not empty error}"><c:out value="${param.details}"/></c:if></textarea>
                </label>
                <button class="button" type="submit" name="action" value="reportIssue">Gửi báo cáo cho Manager</button>
            </form>
        </c:otherwise>
    </c:choose>
</main>
</body>
</html>
