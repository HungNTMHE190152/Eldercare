<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" session="false" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fmt" uri="jakarta.tags.fmt" %>
<fmt:setLocale value="vi_VN"/>
<!doctype html>
<html lang="vi">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>Hồ sơ lưu trú | ElderCare</title>
    <%@ include file="stylesheet.jspf" %>
</head>
<body>
    <%@ include file="admission-header.jspf" %>
    <main class="shell portal">
        <section class="portal-banner">
            <p class="eyebrow">Tiếp nhận cư dân</p>
            <h1>Hồ sơ lưu trú</h1>
            <p>${role == 'FAMILY' ? 'Gửi yêu cầu lưu trú và theo dõi từ lúc xác minh đến khi tiếp nhận.' : 'Xem hồ sơ và xử lý các bước tiếp nhận thuộc vai trò của bạn.'}</p>
        </section>
        <div class="workflow-toolbar">
            <h2>${role == 'FAMILY' ? 'Yêu cầu của gia đình' : 'Danh sách yêu cầu'}</h2>
            <c:if test="${role == 'FAMILY'}">
                <a class="button" href="${pageContext.request.contextPath}/admissions/new">Tạo yêu cầu lưu trú <span aria-hidden="true">+</span></a>
            </c:if>
            <c:if test="${role == 'MANAGER'}">
                <a class="button button-outline" href="${pageContext.request.contextPath}/admissions/inventory">Danh mục phòng và giường</a>
            </c:if>
        </div>
        <c:if test="${not empty queues}">
            <nav class="workflow-tabs" aria-label="Lọc hồ sơ theo công việc">
                <c:forEach items="${queues}" var="queue">
                    <a href="?queue=${queue.id}" ${selectedQueue == queue.id ? 'aria-current="page"' : ''}>
                        <c:out value="${queue.label}"/> <strong>${queue.count}</strong>
                    </a>
                </c:forEach>
            </nav>
        </c:if>
        <c:choose>
            <c:when test="${empty requests}"><p class="workflow-card">${role == 'FAMILY' or selectedQueue == 'all' ? 'Chưa có yêu cầu lưu trú.' : 'Chưa có hồ sơ cần xử lý trong nhóm này.'}</p></c:when>
            <c:otherwise>
                <div class="workflow-table-wrap">
                    <table class="workflow-table">
                        <thead><tr><th scope="col">Hồ sơ</th><th scope="col">Dự kiến lưu trú</th><th scope="col">Loại phòng</th><th scope="col">Trạng thái</th></tr></thead>
                        <tbody>
                            <c:forEach items="${requests}" var="entry">
                                <tr>
                                    <th scope="row"><a href="${pageContext.request.contextPath}/admissions/${entry.id}"><c:out value="${entry.elderly}"/><c:if test="${navUser.role != 'FAMILY'}"> · #${entry.id}</c:if></a><br><small><c:out value="${entry.family}"/></small></th>
                                    <td><c:if test="${not empty entry.starts}"><fmt:parseDate parseLocale="en" value="${entry.starts}" pattern="yyyy-MM-dd" var="admissionStartDate" type="date"/><fmt:formatDate value="${admissionStartDate}" pattern="dd/MM/yyyy"/></c:if> → <c:if test="${not empty entry.ends}"><fmt:parseDate parseLocale="en" value="${entry.ends}" pattern="yyyy-MM-dd" var="admissionEndDate" type="date"/><fmt:formatDate value="${admissionEndDate}" pattern="dd/MM/yyyy"/></c:if></td>
                                    <td><c:out value="${entry.roomType}"/></td>
                                    <td><span class="workflow-status"><c:out value="${statuses[entry.status]}" default="${entry.status}"/></span></td>
                                </tr>
                            </c:forEach>
                        </tbody>
                    </table>
                </div>
            </c:otherwise>
        </c:choose>
        <c:if test="${not empty notifications}">
            <section class="workflow-card workflow-notifications">
                <h2>Thông báo tiếp nhận</h2>
                <ul>
                    <c:forEach items="${notifications}" var="notification">
                        <li><strong><c:out value="${notification.title}"/></strong><p><c:out value="${notification.content}"/></p></li>
                    </c:forEach>
                </ul>
            </section>
        </c:if>
    </main>
</body>
</html>
