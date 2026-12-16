<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" session="false" %>
<%@ page import="com.eldercare.constants.Message" %>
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
<%@ include file="app-header.jspf" %>
<main class="shell portal">
    <section class="portal-banner" aria-labelledby="profile-title">
        <p class="eyebrow"><c:out value="${account.role.label}"/></p>
        <h1 id="profile-title">Hồ sơ của tôi</h1>
        <p><c:out value="${profile.name}"/> · <c:out value="${profile.email}"/><c:if test="${not empty profile.citizenId}"> · CCCD: <c:out value="${profile.citizenId}"/></c:if></p>
        <c:if test="${not empty profile.position}"><p>Chức vụ <c:out value="${positionLabels[profile.position]}" default="${profile.position}"/></p></c:if>
        <c:if test="${not empty profile.specialization}"><p>Chuyên khoa <c:out value="${profile.specialization}"/></p></c:if>
    </section>
    <c:if test="${not empty notice}"><p class="notice" role="status"><c:out value="${notice}"/></p></c:if>
    <div class="workflow-columns">
        <section class="workflow-card" aria-labelledby="contact-title">
            <h2 id="contact-title">Thông tin cá nhân</h2>
            <c:if test="${failedAction == 'profile'}"><p class="error" role="alert"><c:out value="${error}"/></p></c:if>
            <form class="workflow-action" method="post">
                <input type="hidden" name="csrf" value="${csrf}">
                <label>Họ và tên<input name="name" autocomplete="name" minlength="2" maxlength="150" pattern="\p{L}[\p{L}\p{M} .'\-]+" title="${Message.NAME_INVALID}" value="<c:out value='${failedAction == "profile" ? param.name : profile.name}'/>" required></label>
                <label>Email đăng nhập<input type="email" name="email" autocomplete="email" maxlength="254" pattern="[^\s@]+@[^\s@]+\.[^\s@]+" title="${Message.EMAIL_INVALID}" value="<c:out value='${failedAction == "profile" ? param.email : profile.email}'/>" required></label>
                <label>Số điện thoại <small>Bắt đầu bằng 0 hoặc +84, ví dụ 0912345678.</small><input type="tel" name="phone" autocomplete="tel" maxlength="13" pattern="(0|\+84)[1-9][0-9]{8,9}" title="${Message.PHONE_INVALID}" value="<c:out value='${failedAction == "profile" ? param.phone : profile.phone}'/>"></label>
                <label>Số CCCD <small>12 chữ số.</small><input name="citizenId" inputmode="numeric" pattern="[0-9]{12}" maxlength="12" placeholder="Nhập đủ 12 chữ số" title="${Message.CCCD_INVALID}" value="<c:out value='${failedAction == "profile" ? param.citizenId : profile.citizenId}'/>"></label>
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
                <label>Mật khẩu mới <small>Tối thiểu 8 ký tự, có ít nhất 1 chữ hoa và 1 ký tự đặc biệt.</small><input type="password" name="newPassword" autocomplete="new-password" minlength="8" maxlength="128" required></label>
                <label>Xác nhận mật khẩu mới<input type="password" name="confirmPassword" autocomplete="new-password" minlength="8" maxlength="128" required></label>
                <button class="button" name="action" value="password">Đổi mật khẩu</button>
            </form>
        </section>
    </div>
</main>
</body>
</html>
