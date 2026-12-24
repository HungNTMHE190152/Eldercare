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
    <%@ include file="app-header.jspf" %>
    <main class="shell portal">
        <c:choose>
        <c:when test="${account.role == 'DOCTOR'}">
        <section class="portal-banner portal-banner-compact" aria-labelledby="portal-title">
            <div>
                <p class="eyebrow"><c:out value="${today}" /></p>
                <h1 id="portal-title">Xin chào, <c:out value="${account.fullName}" />.</h1>
            </div>
            <div class="actions"><a class="button portal-cta" href="${pageContext.request.contextPath}/care">Lịch khám và khuyến nghị</a></div>
        </section>
        </c:when>
        <c:otherwise>
        <section class="portal-banner" aria-labelledby="portal-title">
            <div>
                <p class="eyebrow">Khu vực <c:out value="${account.areaLabel}" /></p>
                <h1 id="portal-title">Xin chào, <c:out value="${account.fullName}" />.</h1>
                <p><c:out value="${account.description}" /></p>
                <c:if test="${account.admissionsOperator or account.role == 'ADMINISTRATOR' or account.cashier or account.role == 'MANAGER' or account.role == 'FAMILY' or account.role == 'ELDERLY' or account.role == 'DOCTOR' or account.careWorker or account.videoCallParticipant}">
                    <div class="actions">
                        <c:if test="${account.admissionsViewer}">
                            <a class="button portal-cta" href="${pageContext.request.contextPath}/admissions">${account.role == 'ELDERLY' ? 'Lưu trú của tôi' : 'Hồ sơ lưu trú'}</a>
                        </c:if>
                        <c:if test="${account.role == 'MANAGER' or account.role == 'FAMILY' or account.role == 'ELDERLY' or account.role == 'DOCTOR' or account.careWorker}">
                            <a class="button portal-cta" href="${pageContext.request.contextPath}/care">${account.role == 'DOCTOR' ? 'Lịch khám và khuyến nghị' : account.careWorker ? 'Công việc chăm sóc được giao' : account.role == 'ELDERLY' ? 'Nhật ký của tôi' : 'Kế hoạch chăm sóc'}</a>
                        </c:if>
                        <c:if test="${account.role == 'ADMINISTRATOR'}">
                            <a class="button portal-cta" href="${pageContext.request.contextPath}/admin/users">Quản lý tài khoản</a>
                        </c:if>
                        <c:if test="${account.cashier}">
                            <a class="button portal-cta" href="${pageContext.request.contextPath}/admissions/payments">Đối soát tiền trước check-in</a>
                        </c:if>
                        <c:if test="${account.videoCallParticipant}">
                            <a class="button portal-cta" href="${pageContext.request.contextPath}/video-calls">Lịch gọi video</a>
                        </c:if>
                        <c:if test="${account.role == 'FAMILY' or account.role == 'ELDERLY'}">
                            <a class="portal-link" href="${pageContext.request.contextPath}/admissions/new">${account.role == 'ELDERLY' ? 'Tự đăng ký lưu trú' : 'Đăng ký lưu trú'}</a>
                        </c:if>
                        <c:if test="${account.admissionsOperator and account.role == 'MANAGER'}">
                            <a class="portal-link" href="${pageContext.request.contextPath}/admissions/inventory">Phòng và giường</a>
                        </c:if>
                        <c:if test="${account.videoCallParticipant and account.role == 'FAMILY'}">
                            <a class="portal-link" href="${pageContext.request.contextPath}/video-calls/new">Đặt lịch gọi mới</a>
                        </c:if>
                        <c:if test="${account.videoCallParticipant}">
                            <a class="portal-link" href="${pageContext.request.contextPath}/video-calls/history">Lịch sử cuộc gọi</a>
                        </c:if>
                    </div>
                </c:if>
            </div>
            <span class="portal-decoration" aria-hidden="true">✣</span>
        </section>
        </c:otherwise>
        </c:choose>
        <section class="portal-tasks" aria-labelledby="tasks-title">
            <div class="section-heading">
                <p class="eyebrow">Việc hôm nay</p>
                <h2 id="tasks-title">Việc cần làm</h2>
                <p>Bấm vào từng mục để mở đúng trang cần xử lý.</p>
            </div>
            <c:choose>
                <c:when test="${cardsUnavailable}">
                    <p class="notice" role="status">Tạm thời chưa đếm được việc cần làm. Bạn vẫn dùng menu phía trên như bình thường.</p>
                </c:when>
                <c:otherwise>
                    <ul class="task-cards">
                        <c:forEach items="${cards}" var="card">
                            <li><a class="task-card ${card.count == 0 ? 'task-card-done' : card.alert ? 'task-card-alert' : ''}" href="${pageContext.request.contextPath}${card.path}">
                                <span class="task-count">${card.count} <small><c:out value="${card.unit}"/></small></span>
                                <strong><c:out value="${card.title}"/></strong>
                                <span class="task-hint"><c:out value="${card.count == 0 ? card.idle : card.hint}"/></span>
                            </a></li>
                        </c:forEach>
                        <c:set var="unread" value="${empty unreadCount ? 0 : unreadCount}"/>
                        <li><a class="task-card ${unread == 0 ? 'task-card-done' : ''}" href="${pageContext.request.contextPath}/notifications">
                            <span class="task-count">${unread} <small>tin</small></span>
                            <strong>Thông báo chưa đọc</strong>
                            <span class="task-hint">${unread == 0 ? 'Bạn đã đọc hết thông báo.' : 'Kết quả khám, đơn thuốc và các nhắc việc mới.'}</span>
                        </a></li>
                    </ul>
                </c:otherwise>
            </c:choose>
        </section>
    </main>
</body>
</html>
