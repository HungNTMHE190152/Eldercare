<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" session="false" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<!doctype html>
<html lang="vi">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>Hồ sơ của tôi | ElderCare</title>
    <%@ include file="stylesheet.jspf" %>
</head>
<body>
<%@ include file="app-sidebar.jspf" %>
<header class="site-header">
    <div class="shell header-inner">
        <%@ include file="brand.jspf" %>
        <nav aria-label="Tài khoản">
            <a href="${pageContext.request.contextPath}/portal">Khu vực của tôi</a>
            <a href="${pageContext.request.contextPath}/profile" aria-current="page">Hồ sơ của tôi</a>
        </nav>
        <form method="post" action="${pageContext.request.contextPath}/logout">
            <input type="hidden" name="csrf" value="${csrf}">
            <button type="submit" class="button button-outline">Đăng xuất</button>
        </form>
    </div>
</header>
<main class="shell portal">
    <section class="portal-banner" aria-labelledby="profile-title">
        <p class="eyebrow"><c:out value="${account.role.label}"/></p>
        <h1 id="profile-title">Hồ sơ của tôi</h1>
        <p><c:out value="${profile.name}"/> · <c:out value="${profile.email}"/></p>
        <c:if test="${not empty profile.position}"><p>Chức vụ <c:out value="${profile.position}"/></p></c:if>
        <c:if test="${not empty profile.specialization}"><p>Chuyên khoa <c:out value="${profile.specialization}"/></p></c:if>
    </section>
    <c:if test="${not empty notice}"><p class="notice" role="status"><c:out value="${notice}"/></p></c:if>
    <div class="workflow-columns">
        <section class="workflow-card" aria-labelledby="contact-title">
            <h2 id="contact-title">Thông tin cá nhân</h2>
            <c:if test="${failedAction == 'profile'}"><p class="error" role="alert"><c:out value="${error}"/></p></c:if>
            <form class="workflow-action" method="post">
                <input type="hidden" name="csrf" value="${csrf}">
                <label>Họ và tên<input name="name" autocomplete="name" maxlength="150" value="<c:out value='${failedAction == "profile" ? param.name : profile.name}'/>" required></label>
                <label>Email đăng nhập<input type="email" name="email" autocomplete="email" maxlength="254" value="<c:out value='${failedAction == "profile" ? param.email : profile.email}'/>" required></label>
                <label>Số điện thoại<input type="tel" name="phone" autocomplete="tel" maxlength="20" value="<c:out value='${failedAction == "profile" ? param.phone : profile.phone}'/>"></label>
                <label>Mật khẩu hiện tại <small>Chỉ cần điền khi đổi email đăng nhập.</small><input type="password" name="emailPassword" autocomplete="current-password" maxlength="128"></label>
                <button class="button" name="action" value="profile">Lưu thông tin</button>
            </form>
        </section>
        <section class="workflow-card" aria-labelledby="password-title">
            <h2 id="password-title">Đổi mật khẩu</h2>
            <c:if test="${failedAction == 'password'}"><p class="error" role="alert"><c:out value="${error}"/></p></c:if>
            <form class="workflow-action" method="post">
                <input type="hidden" name="csrf" value="${csrf}">
                <label>Mật khẩu hiện tại<input type="password" name="currentPassword" autocomplete="current-password" maxlength="128" required></label>
                <label>Mật khẩu mới <small>15 đến 128 ký tự.</small><input type="password" name="newPassword" autocomplete="new-password" minlength="15" maxlength="128" required></label>
                <label>Xác nhận mật khẩu mới<input type="password" name="confirmPassword" autocomplete="new-password" minlength="15" maxlength="128" required></label>
                <button class="button" name="action" value="password">Đổi mật khẩu</button>
            </form>
        </section>
    </div>
</main>
</body>
</html>
