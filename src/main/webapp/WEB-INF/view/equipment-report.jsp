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
            <h1>Báo hỏng thiết bị hoặc giường</h1>
            <p>Chọn tài sản và mô tả vấn đề. Thiết bị sẽ tạm ngưng sử dụng; giường được khóa khỏi phân bổ mới cho đến khi Manager xác nhận đã sửa.</p>
        </div>
        <a class="quiet-link" href="${pageContext.request.contextPath}/equipment">← Danh mục thiết bị</a>
    </div>
    <c:if test="${reportSubmitted}"><p class="workflow-status" role="status">Đã gửi báo cáo cho Manager. Tài sản sẽ được xử lý theo dõi đến khi sửa xong.</p></c:if>
    <c:if test="${not empty error}"><p class="error" role="alert"><c:out value="${error}"/></p></c:if>
    <c:choose>
        <c:when test="${empty items}">
            <section class="workflow-card"><h2>Không có tài sản để báo cáo</h2><p>Danh mục chưa có thiết bị hoặc giường, hoặc các tài sản hiện đã có báo cáo chờ xử lý.</p></section>
        </c:when>
        <c:otherwise>
            <form class="workflow-card workflow-action" method="post">
                <h2>Thông tin báo cáo</h2>
                <input type="hidden" name="csrf" value="${csrf}">
                <label>Thiết bị hoặc giường
                    <select name="asset" required>
                        <option value="">Chọn thiết bị hoặc giường</option>
                        <c:forEach items="${items}" var="item">
                            <c:set var="assetKey" value="${item.assetType}:${item.id}"/>
                            <option value="${assetKey}" ${selectedAsset == assetKey ? 'selected' : ''}>
                                <c:out value="${item.name}"/> · <c:out value="${item.category}"/> · <c:out value="${item.location}" default="Chưa phân bổ"/> · <c:out value="${item.statusLabel}"/>
                            </option>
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
