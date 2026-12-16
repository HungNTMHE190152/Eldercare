<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" session="false" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<c:set var="title" value="${reset ? 'Đặt lại mật khẩu' : 'Quên mật khẩu'}"/>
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
    <a class="quiet-link" href="${pageContext.request.contextPath}/login">← Về trang đăng nhập</a>
</header>
<main class="shell auth-layout">
    <div class="auth-visual"><img src="${pageContext.request.contextPath}/assets/images/care-garden.jpg" alt=""></div>
    <section class="form-card" aria-labelledby="reset-title">
        <h1 id="reset-title">${title}</h1>
        <c:if test="${not empty error}"><p class="error" role="alert"><c:out value="${error}"/></p></c:if>
        <c:choose>
            <c:when test="${not reset}">
                <p class="form-intro">Nhập email đăng nhập để yêu cầu mã OTP đặt lại mật khẩu.</p>
                <form method="post" action="${pageContext.request.contextPath}/forgot-password">
                    <input type="hidden" name="csrf" value="${csrf}">
                    <label for="reset-email">Email đăng nhập</label>
                    <input id="reset-email" name="email" type="email" autocomplete="username" maxlength="254" required>
                    <button class="button" type="submit">Gửi mã OTP</button>
                </form>
            </c:when>
            <c:when test="${hasChallenge}">
                <p class="form-intro">Nếu email thuộc một tài khoản đang hoạt động, bạn sẽ nhận được mã OTP. Mã dùng một lần và có hiệu lực 10 phút.</p>
                <form method="post" action="${pageContext.request.contextPath}/reset-password">
                    <input type="hidden" name="csrf" value="${csrf}">
                    <label for="otp">Mã OTP</label>
                    <input id="otp" name="code" inputmode="numeric" autocomplete="one-time-code" pattern="[0-9]{6}" maxlength="6" required>
                    <label for="new-password">Mật khẩu mới</label>
                    <input id="new-password" name="password" type="password" autocomplete="new-password" minlength="8" maxlength="128" aria-describedby="reset-password-help" required>
                    <small id="reset-password-help">Tối thiểu 8 ký tự, gồm ít nhất 1 chữ hoa và 1 ký tự đặc biệt.</small>
                    <label for="confirm-password">Xác nhận mật khẩu mới</label>
                    <input id="confirm-password" name="confirmPassword" type="password" autocomplete="new-password" minlength="8" maxlength="128" required>
                    <button class="button" type="submit">Lưu mật khẩu mới</button>
                </form>
                <p class="form-switch"><a href="${pageContext.request.contextPath}/forgot-password">Yêu cầu mã mới</a></p>
            </c:when>
            <c:otherwise>
                <p class="error" role="alert">Bạn cần yêu cầu mã OTP trước.</p>
                <div class="actions"><a class="button" href="${pageContext.request.contextPath}/forgot-password">Yêu cầu mã OTP</a></div>
            </c:otherwise>
        </c:choose>
    </section>
</main>
</body>
</html>
