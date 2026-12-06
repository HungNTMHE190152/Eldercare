<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" session="false" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<c:set var="title" value="${registering ? 'Tạo tài khoản người thân' : 'Đăng nhập'}" />
<!doctype html>
<html lang="vi">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>${title} | ElderCare</title>
    <%@ include file="stylesheet.jspf" %>
</head>
<body class="auth-page">
    <header class="shell header-inner">
        <%@ include file="brand.jspf" %>
        <a class="quiet-link" href="${pageContext.request.contextPath}/"><span aria-hidden="true">←</span> Về trang chủ</a>
    </header>
    <main class="shell auth-layout">
        <div class="auth-visual">
            <img src="${pageContext.request.contextPath}/assets/images/care-garden.jpg" alt="">
        </div>
        <section class="form-card" aria-labelledby="auth-title">
        <p class="eyebrow">${registering ? 'Dành cho người thân' : 'Tài khoản ElderCare'}</p>
        <h1 id="auth-title">${title}</h1>
        <p class="form-intro">${registering ? 'Điền thông tin liên hệ để tạo tài khoản gia đình.' : 'Nhập email và mật khẩu để vào khu vực của bạn.'}</p>
        <c:if test="${registered}">
            <p class="notice" role="status">Đã tạo tài khoản. Hãy đăng nhập để tiếp tục.</p>
        </c:if>
        <c:if test="${passwordResetDone}">
            <p class="notice" role="status">Mật khẩu đã được cập nhật. Hãy đăng nhập bằng mật khẩu mới.</p>
        </c:if>
        <c:if test="${not empty error}">
            <p class="error" role="alert"><c:out value="${error}" /></p>
        </c:if>
        <form method="post" action="${pageContext.request.contextPath}${registering ? '/register' : '/login'}">
            <input type="hidden" name="csrf" value="${csrf}">
            <c:if test="${registering}">
                <label for="fullName">Họ và tên</label>
                <input id="fullName" name="fullName" autocomplete="name" maxlength="150" value="<c:out value='${fullName}' />" required>
            </c:if>
            <label for="email">Email</label>
            <input id="email" name="email" type="email" autocomplete="${registering ? 'email' : 'username'}" maxlength="254" value="<c:out value='${email}' />" required>
            <c:if test="${registering}">
                <label for="phone">Số điện thoại <span>(không bắt buộc)</span></label>
                <input id="phone" name="phone" type="tel" autocomplete="tel" maxlength="20" value="<c:out value='${phone}' />">
            </c:if>
            <label for="password">Mật khẩu</label>
            <c:choose>
                <c:when test="${registering}">
                    <input id="password" name="password" type="password" autocomplete="new-password" minlength="15" maxlength="128" aria-describedby="password-help" required>
                    <small id="password-help">Dùng từ 15 đến 128 ký tự.</small>
                    <label for="confirmPassword">Nhập lại mật khẩu</label>
                    <input id="confirmPassword" name="confirmPassword" type="password" autocomplete="new-password" minlength="15" maxlength="128" required>
                </c:when>
                <c:otherwise>
                    <input id="password" name="password" type="password" autocomplete="current-password" maxlength="128" required>
                </c:otherwise>
            </c:choose>
            <c:if test="${not registering}">
                <a class="quiet-link auth-recovery-link" href="${pageContext.request.contextPath}/forgot-password">Quên mật khẩu?</a>
            </c:if>
            <button class="button" type="submit">${registering ? 'Tạo tài khoản' : 'Đăng nhập'}</button>
        </form>
        <div class="form-switch"><c:choose>
            <c:when test="${registering}">
                <p>Đã có tài khoản? <a href="${pageContext.request.contextPath}/login">Đăng nhập</a></p>
            </c:when>
            <c:otherwise>
                <p>Chưa có tài khoản? <a href="${pageContext.request.contextPath}/register">Đăng ký người thân</a></p>
            </c:otherwise>
        </c:choose></div>
        </section>
    </main>
</body>
</html>
