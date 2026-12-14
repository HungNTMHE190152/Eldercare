<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" session="false" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%-- Shown instead of Tomcat's default error page (see web.xml). Never prints exception details. --%>
<c:set var="code" value="${requestScope['jakarta.servlet.error.status_code']}"/>
<c:set var="detail" value="${requestScope['jakarta.servlet.error.message']}"/>
<c:choose>
    <c:when test="${(code == 403 or code == 413) and not empty detail}"><c:set var="title" value="Chưa thực hiện được yêu cầu"/>
        <c:set var="hint" value="${detail}"/><c:set var="detail" value=""/></c:when>
    <c:when test="${code == 403}"><c:set var="title" value="Bạn không có quyền xem trang này"/>
        <c:set var="hint" value="Trang này dành cho vai trò khác. Nếu bạn nghĩ đây là nhầm lẫn, hãy liên hệ quản trị viên."/></c:when>
    <c:when test="${code == 404}"><c:set var="title" value="Không tìm thấy trang"/>
        <c:set var="hint" value="Đường dẫn có thể đã thay đổi hoặc nội dung không còn nữa."/></c:when>
    <c:otherwise><c:set var="title" value="Hệ thống đang gặp sự cố"/>
        <c:set var="hint" value="Vui lòng thử lại sau ít phút. Dữ liệu bạn đã lưu trước đó không bị ảnh hưởng."/></c:otherwise>
</c:choose>
<!doctype html>
<html lang="vi">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title><c:out value="${title}"/> | ElderCare</title>
    <%@ include file="stylesheet.jspf" %>
</head>
<body>
<header class="site-header">
    <div class="shell header-inner"><%@ include file="brand.jspf" %></div>
</header>
<main class="shell portal error-page">
    <p class="eyebrow">Lỗi <c:out value="${code}"/></p>
    <h1><c:out value="${title}"/></h1>
    <p><c:out value="${hint}"/></p>
    <c:if test="${code == 403 and not empty detail}"><p class="workflow-hint"><c:out value="${detail}"/></p></c:if>
    <div class="actions">
        <a class="button" href="${pageContext.request.contextPath}/portal">Về tổng quan</a>
        <a class="quiet-link" href="${pageContext.request.contextPath}/">Trang chủ</a>
    </div>
</main>
</body>
</html>
