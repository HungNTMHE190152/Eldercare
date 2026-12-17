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
    <section class="form-card form-card-reset" aria-labelledby="reset-title">
        <div class="auth-card-head">
            <c:if test="${reset and hasChallenge}">
                <a class="reset-nav-link" href="${pageContext.request.contextPath}/forgot-password"><span aria-hidden="true">←</span> Quay lại nhập email</a>
            </c:if>
            <p class="eyebrow">Khôi phục tài khoản</p>
            <h1 id="reset-title">${title}</h1>
            <c:choose>
                <c:when test="${not reset}">
                    <p class="form-intro">Nhập email đăng nhập của bạn để nhận mã OTP gồm 6 chữ số.</p>
                </c:when>
                <c:when test="${hasChallenge}">
                    <p class="form-intro">Nếu email thuộc một tài khoản đang hoạt động, bạn sẽ nhận được mã OTP. Mã dùng một lần và có hiệu lực 10 phút.</p>
                </c:when>
            </c:choose>
        </div>
        <c:if test="${not empty error}"><p class="error" role="alert"><c:out value="${error}"/></p></c:if>
        <c:choose>
            <c:when test="${not reset}">
                <form method="post" action="${pageContext.request.contextPath}/forgot-password">
                    <input type="hidden" name="csrf" value="${csrf}">
                    <label for="reset-email">Email đăng nhập</label>
                    <input id="reset-email" name="email" type="email" autocomplete="username" maxlength="254" placeholder="Ví dụ: ten@gmail.com" value="<c:out value='${param.email}'/>" required>
                    <button class="button" type="submit">Gửi mã OTP</button>
                </form>
                <div class="form-switch form-switch-split">
                    <p>Đã nhớ mật khẩu? <a href="${pageContext.request.contextPath}/login">Đăng nhập</a></p>
                    <c:if test="${hasChallenge}">
                        <a class="reset-nav-link" href="${pageContext.request.contextPath}/reset-password">Nhập mã OTP <span aria-hidden="true">→</span></a>
                    </c:if>
                </div>
            </c:when>
            <c:when test="${hasChallenge}">
                <form method="post" action="${pageContext.request.contextPath}/reset-password">
                    <input type="hidden" name="csrf" value="${csrf}">
                    <label for="otp">Mã OTP</label>
                    <input id="otp" class="otp-input" name="code" inputmode="numeric" autocomplete="one-time-code" pattern="[0-9]{6}" maxlength="6" placeholder="Nhập 6 chữ số" required>
                    <label for="new-password">Mật khẩu mới</label>
                    <div class="password-field">
                        <input id="new-password" name="password" type="password" autocomplete="new-password" minlength="8" maxlength="128" aria-describedby="reset-password-help" required>
                        <button type="button" class="password-toggle" aria-label="Hiện mật khẩu" aria-pressed="false">
                            <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M2 12s3.5-7 10-7 10 7 10 7-3.5 7-10 7-10-7-10-7Z"/><circle cx="12" cy="12" r="3"/></svg>
                        </button>
                    </div>
                    <ul class="password-rules" id="reset-password-help" aria-live="polite">
                        <li data-rule="len">Ít nhất 8 ký tự</li>
                        <li data-rule="upper">1 chữ hoa</li>
                        <li data-rule="special">1 ký tự đặc biệt</li>
                    </ul>
                    <label for="confirm-password">Xác nhận mật khẩu mới</label>
                    <div class="password-field">
                        <input id="confirm-password" name="confirmPassword" type="password" autocomplete="new-password" minlength="8" maxlength="128" required>
                        <button type="button" class="password-toggle" aria-label="Hiện mật khẩu" aria-pressed="false">
                            <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M2 12s3.5-7 10-7 10 7 10 7-3.5 7-10 7-10-7-10-7Z"/><circle cx="12" cy="12" r="3"/></svg>
                        </button>
                    </div>
                    <button class="button" type="submit">Lưu mật khẩu mới</button>
                </form>
                <div class="form-switch"><p>Chưa nhận được mã? <a href="${pageContext.request.contextPath}/forgot-password">Yêu cầu mã mới</a></p></div>
            </c:when>
            <c:otherwise>
                <p class="error" role="alert">Bạn cần yêu cầu mã OTP trước.</p>
                <div class="actions"><a class="button" href="${pageContext.request.contextPath}/forgot-password">Yêu cầu mã OTP</a></div>
            </c:otherwise>
        </c:choose>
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

        var pw = document.getElementById('new-password');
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
