<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" session="false" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<c:set var="title" value="${registering ? 'Tạo tài khoản' : 'Đăng nhập'}" />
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
        <section class="form-card${registering ? ' form-card-register' : ''}" aria-labelledby="auth-title">
        <div class="auth-card-head">
            <p class="eyebrow">${registering ? 'Đăng ký thành viên' : 'Tài khoản ElderCare'}</p>
            <h1 id="auth-title">${title}</h1>
            <c:if test="${not registering}">
                <p class="form-intro">Nhập email và mật khẩu để vào khu vực của bạn.</p>
            </c:if>
        </div>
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
                <fieldset class="role-picker">
                    <legend>Loại tài khoản</legend>
                    <div class="role-options">
                        <label class="role-card">
                            <input type="radio" name="accountType" value="Family" ${accountType != 'Elderly' ? 'checked' : ''}>
                            <span class="role-card-icon" aria-hidden="true">
                                <svg viewBox="0 0 24 24"><path d="M16 21v-2a4 4 0 0 0-4-4H6a4 4 0 0 0-4 4v2"/><circle cx="9" cy="7" r="4"/><path d="M22 21v-2a4 4 0 0 0-3-3.87"/><path d="M16 3.13a4 4 0 0 1 0 7.75"/></svg>
                            </span>
                            <span class="role-card-body">
                                <strong>Người thân</strong>
                                <small>Đăng ký lưu trú &amp; theo dõi chăm sóc</small>
                            </span>
                            <span class="role-card-check" aria-hidden="true">✓</span>
                        </label>
                        <label class="role-card">
                            <input type="radio" name="accountType" value="Elderly" ${accountType == 'Elderly' ? 'checked' : ''}>
                            <span class="role-card-icon" aria-hidden="true">
                                <svg viewBox="0 0 24 24"><circle cx="12" cy="7" r="4"/><path d="M5.5 21a6.5 6.5 0 0 1 13 0"/></svg>
                            </span>
                            <span class="role-card-body">
                                <strong>Người cao tuổi</strong>
                                <small>Xem lịch sinh hoạt (cần số CCCD)</small>
                            </span>
                            <span class="role-card-check" aria-hidden="true">✓</span>
                        </label>
                    </div>
                </fieldset>
                <label for="fullName">Họ và tên</label>
                <input id="fullName" name="fullName" autocomplete="name" minlength="2" maxlength="150" pattern="\p{L}[\p{L}\p{M} .'\-]+" placeholder="Ví dụ: Nguyễn Văn An" value="<c:out value='${fullName}' />" required>
                <div id="cccd-group" style="${accountType == 'Elderly' ? '' : 'display:none;'}">
                    <label for="citizenId">Số CCCD <small>(12 chữ số — để liên kết hồ sơ cư dân)</small></label>
                    <input id="citizenId" name="citizenId" inputmode="numeric" pattern="[0-9]{12}" maxlength="12" placeholder="Ví dụ: 001046012345" value="<c:out value='${citizenId}' />" ${accountType == 'Elderly' ? 'required' : ''}>
                </div>
            </c:if>
            <label for="email">Email</label>
            <input id="email" name="email" type="email" autocomplete="${registering ? 'email' : 'username'}" maxlength="254" placeholder="Ví dụ: ten@gmail.com" value="<c:out value='${email}' />" required>
            <c:if test="${registering}">
                <label for="phone">Số điện thoại <span>(bắt đầu bằng 0 hoặc +84)</span></label>
                <input id="phone" name="phone" type="tel" autocomplete="tel" maxlength="13" pattern="(0|\+84)[1-9][0-9]{8,9}" placeholder="Ví dụ: 0912345678" value="<c:out value='${phone}' />" required>
            </c:if>
            <label for="password">Mật khẩu</label>
            <c:choose>
                <c:when test="${registering}">
                    <div class="password-field">
                        <input id="password" name="password" type="password" autocomplete="new-password" minlength="8" maxlength="128" aria-describedby="password-help" required>
                        <button type="button" class="password-toggle" aria-label="Hiện mật khẩu" aria-pressed="false">
                            <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M2 12s3.5-7 10-7 10 7 10 7-3.5 7-10 7-10-7-10-7Z"/><circle cx="12" cy="12" r="3"/></svg>
                        </button>
                    </div>
                    <ul class="password-rules" id="password-help" aria-live="polite">
                        <li data-rule="len">Ít nhất 8 ký tự</li>
                        <li data-rule="upper">1 chữ hoa</li>
                        <li data-rule="special">1 ký tự đặc biệt</li>
                    </ul>
                    <label for="confirmPassword">Nhập lại mật khẩu</label>
                    <div class="password-field">
                        <input id="confirmPassword" name="confirmPassword" type="password" autocomplete="new-password" minlength="8" maxlength="128" required>
                        <button type="button" class="password-toggle" aria-label="Hiện mật khẩu" aria-pressed="false">
                            <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M2 12s3.5-7 10-7 10 7 10 7-3.5 7-10 7-10-7-10-7Z"/><circle cx="12" cy="12" r="3"/></svg>
                        </button>
                    </div>
                </c:when>
                <c:otherwise>
                    <div class="password-field">
                        <input id="password" name="password" type="password" autocomplete="current-password" maxlength="128" required>
                        <button type="button" class="password-toggle" aria-label="Hiện mật khẩu" aria-pressed="false">
                            <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M2 12s3.5-7 10-7 10 7 10 7-3.5 7-10 7-10-7-10-7Z"/><circle cx="12" cy="12" r="3"/></svg>
                        </button>
                    </div>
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
                <p>Chưa có tài khoản? <a href="${pageContext.request.contextPath}/register">Đăng ký tài khoản</a></p>
            </c:otherwise>
        </c:choose></div>
        </section>
    </main>
    <script>
        (function () {
            document.querySelectorAll('.password-toggle').forEach(function (btn) {
                var input = btn.previousElementSibling;
                if (!input) { return; }
                btn.addEventListener('click', function () {
                    var show = input.type === 'password';
                    input.type = show ? 'text' : 'password';
                    btn.setAttribute('aria-pressed', show ? 'true' : 'false');
                    btn.setAttribute('aria-label', show ? 'Ẩn mật khẩu' : 'Hiện mật khẩu');
                });
            });

            var roleInputs = document.querySelectorAll('input[name="accountType"]');
            var cccdGroup = document.getElementById('cccd-group');
            var cccdInput = document.getElementById('citizenId');
            if (roleInputs.length && cccdGroup && cccdInput) {
                function syncRole() {
                    var checked = document.querySelector('input[name="accountType"]:checked');
                    var isElderly = checked && checked.value === 'Elderly';
                    cccdGroup.style.display = isElderly ? '' : 'none';
                    cccdInput.required = isElderly;
                    cccdInput.disabled = !isElderly;
                }
                cccdInput.addEventListener('input', function () {
                    cccdInput.value = cccdInput.value.replace(/\D+/g, '').slice(0, 12);
                });
                roleInputs.forEach(function (radio) { radio.addEventListener('change', syncRole); });
                syncRole();
            }

            var pw = document.getElementById('password');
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
