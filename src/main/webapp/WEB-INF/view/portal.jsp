<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" session="false" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<!doctype html>
<html lang="vi">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title><c:out value="${account.role.label}" /> | ElderCare</title>
    <%@ include file="stylesheet.jspf" %>
</head>
<body>
    <header class="site-header">
        <div class="shell header-inner">
        <%@ include file="brand.jspf" %>
        <nav aria-label="Tài khoản"><a href="${pageContext.request.contextPath}/profile">Hồ sơ của tôi</a><c:if test="${account.nurse}"><a href="${pageContext.request.contextPath}/care/health">Chỉ số sức khỏe</a></c:if><c:if test="${account.role == 'FAMILY' or account.role == 'DOCTOR' or account.careWorker}"><a href="${pageContext.request.contextPath}/medications">Thuốc</a></c:if></nav>
        <%@ include file="notify-bell.jspf" %>
        <form method="post" action="${pageContext.request.contextPath}/logout">
            <input type="hidden" name="csrf" value="${csrf}">
            <button type="submit" class="button button-outline">Đăng xuất <span aria-hidden="true">↗</span></button>
        </form>
        </div>
    </header>
    <main class="shell portal">
        <c:choose>
        <c:when test="${account.role == 'DOCTOR'}">
        <section class="portal-banner portal-banner-compact" aria-labelledby="portal-title">
            <div>
                <p class="eyebrow"><c:out value="${today}" /></p>
                <h1 id="portal-title">Xin chào, <c:out value="${account.fullName}" />.</h1>
            </div>
            <div class="actions"><a class="button portal-cta" href="${pageContext.request.contextPath}/care">Lịch khám và khuyến nghị <span aria-hidden="true">↗</span></a></div>
        </section>
        </c:when>
        <c:otherwise>
        <section class="portal-banner" aria-labelledby="portal-title">
            <div>
                <p class="eyebrow">Khu vực <c:out value="${account.role.label}" /></p>
                <h1 id="portal-title">Xin chào, <c:out value="${account.fullName}" />.</h1>
                <p><c:out value="${account.role.description}" /></p>
                <c:if test="${account.admissionsOperator}">
                    <div class="actions">
                        <a class="button portal-cta" href="${pageContext.request.contextPath}/admissions">Hồ sơ lưu trú <span aria-hidden="true">↗</span></a>
                        <c:if test="${account.role == 'FAMILY'}">
                            <a class="portal-link" href="${pageContext.request.contextPath}/admissions/new">Đăng ký lưu trú</a>
                        </c:if>
                        <c:if test="${account.role == 'MANAGER'}">
                            <a class="portal-link" href="${pageContext.request.contextPath}/admissions/inventory">Phòng và giường</a>
                        </c:if>
                    </div>
                </c:if>
                <c:if test="${account.role == 'ADMINISTRATOR'}">
                    <div class="actions"><a class="button portal-cta" href="${pageContext.request.contextPath}/admin/users">Quản lý tài khoản <span aria-hidden="true">↗</span></a></div>
                </c:if>
                <c:if test="${account.cashier}">
                    <div class="actions"><a class="button portal-cta" href="${pageContext.request.contextPath}/admissions/payments">Đối soát tiền trước check-in <span aria-hidden="true">↗</span></a></div>
                </c:if>
                <c:if test="${account.role == 'MANAGER' or account.role == 'FAMILY' or account.role == 'DOCTOR' or account.careWorker}">
                    <div class="actions"><a class="button portal-cta" href="${pageContext.request.contextPath}/care">${account.role == 'DOCTOR' ? 'Lịch khám và khuyến nghị' : account.careWorker ? 'Công việc chăm sóc được giao' : 'Kế hoạch chăm sóc'} <span aria-hidden="true">↗</span></a></div>
                </c:if>
            </div>
            <span class="portal-decoration" aria-hidden="true">✣</span>
        </section>
        </c:otherwise>
        </c:choose>
        <section class="portal-details" aria-labelledby="responsibilities-title">
            <div class="section-heading">
                <p class="eyebrow">Tổng quan tài khoản</p>
                <h2 id="responsibilities-title">Phạm vi vai trò</h2>
                <p>Các nhóm nghiệp vụ dành cho vai trò <c:out value="${account.role.label}" /> trong hệ thống ElderCare.</p>
            </div>
            <ul class="responsibilities">
                <c:forEach items="${account.role.responsibilities}" var="responsibility">
                    <li><span aria-hidden="true">↳</span><c:out value="${responsibility}" /></li>
                </c:forEach>
            </ul>
        </section>
    </main>
</body>
</html>
