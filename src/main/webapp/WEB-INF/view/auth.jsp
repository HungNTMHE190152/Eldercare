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
        <section class="form-card" aria-labelledby="auth-title">
        <p class="eyebrow">${registering ? 'Đăng ký thành viên' : 'Tài khoản ElderCare'}</p>
        <h1 id="auth-title">${title}</h1>
        <p class="form-intro">${registering ? 'Chọn vai trò Người thân hoặc Người cao tuổi và điền thông tin để tạo tài khoản.' : 'Nhập email và mật khẩu để vào khu vực của bạn.'}</p>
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
                <label for="accountType">Loại tài khoản</label>
                <select id="accountType" name="accountType">
                    <option value="Family" ${accountType != 'Elderly' ? 'selected' : ''}>Người thân đại diện gia đình</option>
                    <option value="Elderly" ${accountType == 'Elderly' ? 'selected' : ''}>Người cao tuổi / Cư dân</option>
                </select>
                <label for="fullName">Họ và tên</label>
                <input id="fullName" name="fullName" autocomplete="name" minlength="2" maxlength="150" pattern="\p{L}[\p{L}\p{M} .'\-]+" value="<c:out value='${fullName}' />" required>
                <div id="cccd-group" style="${accountType == 'Elderly' ? '' : 'display:none;'}">
                    <label for="citizenId">Số CCCD <small>(12 chữ số — để liên kết hồ sơ cư dân)</small></label>
                    <input id="citizenId" name="citizenId" inputmode="numeric" pattern="[0-9]{12}" maxlength="12" placeholder="Ví dụ: 001046012345" value="<c:out value='${citizenId}' />" ${accountType == 'Elderly' ? 'required' : ''}>
                </div>
            </c:if>
            <label for="email">Email</label>
            <input id="email" name="email" type="email" autocomplete="${registering ? 'email' : 'username'}" maxlength="254" value="<c:out value='${email}' />" required>
            <c:if test="${registering}">
                <label for="phone">Số điện thoại <span>(không bắt buộc — bắt đầu bằng 0 hoặc +84)</span></label>
                <input id="phone" name="phone" type="tel" autocomplete="tel" maxlength="13" pattern="(0|\+84)[1-9][0-9]{8,9}" value="<c:out value='${phone}' />">
            </c:if>
            <label for="password">Mật khẩu</label>
            <c:choose>
                <c:when test="${registering}">
                    <input id="password" name="password" type="password" autocomplete="new-password" minlength="8" maxlength="128" aria-describedby="password-help" required>
                    <small id="password-help">Tối thiểu 8 ký tự, gồm ít nhất 1 chữ hoa và 1 ký tự đặc biệt.</small>
                    <label for="confirmPassword">Nhập lại mật khẩu</label>
                    <input id="confirmPassword" name="confirmPassword" type="password" autocomplete="new-password" minlength="8" maxlength="128" required>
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
                <p>Chưa có tài khoản? <a href="${pageContext.request.contextPath}/register">Đăng ký tài khoản</a></p>
            </c:otherwise>
        </c:choose></div>
        </section>
    </main>
    <c:if test="${registering}">
        <script>
            (function () {
                var typeSel = document.getElementById('accountType');
                var cccdGroup = document.getElementById('cccd-group');
                var cccdInput = document.getElementById('citizenId');
                if (!typeSel || !cccdGroup || !cccdInput) { return; }
                function sync() {
                    var isElderly = typeSel.value === 'Elderly';
                    cccdGroup.style.display = isElderly ? '' : 'none';
                    cccdInput.required = isElderly;
                    cccdInput.disabled = !isElderly;
                }
                cccdInput.addEventListener('input', function () {
                    cccdInput.value = cccdInput.value.replace(/\D+/g, '').slice(0, 12);
                });
                typeSel.addEventListener('change', sync);
                sync();
            })();
        </script>
    </c:if>
</body>
</html>
