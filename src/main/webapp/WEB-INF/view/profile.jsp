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
    <div class="workflow-toolbar workflow-toolbar-compact">
        <h1 id="profile-title">Hồ sơ của tôi</h1>
        <c:if test="${not empty profile.position or not empty profile.specialization}">
            <p class="toolbar-summary">
                <c:if test="${not empty profile.position}"><span class="workflow-status"><c:out value="${positionLabels[profile.position]}" default="${profile.position}"/></span></c:if>
                <c:if test="${not empty profile.specialization}"><span class="workflow-status"><c:out value="${profile.specialization}"/></span></c:if>
            </p>
        </c:if>
    </div>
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
                <button class="button" name="action" value="profile">Lưu thông tin</button>
            </form>
        </section>
        <section class="workflow-card" aria-labelledby="password-title">
            <h2 id="password-title">Đổi mật khẩu</h2>
            <c:if test="${failedAction == 'password'}"><p class="error" role="alert"><c:out value="${error}"/></p></c:if>
            <form class="workflow-action" method="post">
                <input type="hidden" name="csrf" value="${csrf}">
                <label>Mật khẩu hiện tại
                    <span class="password-field">
                        <input type="password" name="currentPassword" autocomplete="current-password" maxlength="128" required>
                        <button type="button" class="password-toggle" aria-label="Hiện mật khẩu" aria-pressed="false">
                            <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M2 12s3.5-7 10-7 10 7 10 7-3.5 7-10 7-10-7-10-7Z"/><circle cx="12" cy="12" r="3"/></svg>
                        </button>
                    </span>
                </label>
                <label>Mật khẩu mới
                    <span class="password-field">
                        <input type="password" name="newPassword" autocomplete="new-password" minlength="8" maxlength="128" aria-describedby="profile-password-help" required>
                        <button type="button" class="password-toggle" aria-label="Hiện mật khẩu" aria-pressed="false">
                            <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M2 12s3.5-7 10-7 10 7 10 7-3.5 7-10 7-10-7-10-7Z"/><circle cx="12" cy="12" r="3"/></svg>
                        </button>
                    </span>
                </label>
                <ul class="password-rules" id="profile-password-help" aria-live="polite">
                    <li data-rule="len">Ít nhất 8 ký tự</li>
                    <li data-rule="upper">1 chữ hoa</li>
                    <li data-rule="special">1 ký tự đặc biệt</li>
                </ul>
                <label>Xác nhận mật khẩu mới
                    <span class="password-field">
                        <input type="password" name="confirmPassword" autocomplete="new-password" minlength="8" maxlength="128" required>
                        <button type="button" class="password-toggle" aria-label="Hiện mật khẩu" aria-pressed="false">
                            <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M2 12s3.5-7 10-7 10 7 10 7-3.5 7-10 7-10-7-10-7Z"/><circle cx="12" cy="12" r="3"/></svg>
                        </button>
                    </span>
                </label>
                <button class="button" name="action" value="password">Đổi mật khẩu</button>
            </form>
        </section>
    </div>
</main>
<script>
    (function () {
        document.querySelectorAll('.password-toggle').forEach(function (btn) {
            var input = btn.previousElementSibling;
            if (!input) { return; }
            btn.addEventListener('click', function (event) {
                event.preventDefault();
                var show = input.type === 'password';
                input.type = show ? 'text' : 'password';
                btn.setAttribute('aria-pressed', show ? 'true' : 'false');
                btn.setAttribute('aria-label', show ? 'Ẩn mật khẩu' : 'Hiện mật khẩu');
            });
        });

        var pw = document.querySelector('input[name="newPassword"]');
        var rules = document.querySelector('.password-rules');
        if (pw && rules) {
            function syncRules() {
                var val = pw.value;
                var checks = {
                    len: val.length >= 8 && val.length <= 128 && !/[\x00-\x1F\x7F]/.test(val),
                    upper: /\p{Lu}/u.test(val),
                    special: /[^\p{L}\p{N}\s]/u.test(val)
                };
                rules.querySelectorAll('[data-rule]').forEach(function (el) {
                    el.classList.toggle('met', !!checks[el.dataset.rule]);
                });
            }
            pw.addEventListener('input', syncRules);
            syncRules();
        }
    })();
</script>
</body>
</html>
