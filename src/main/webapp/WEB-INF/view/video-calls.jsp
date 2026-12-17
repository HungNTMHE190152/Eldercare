<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" session="false" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fmt" uri="jakarta.tags.fmt" %>
<fmt:setLocale value="vi_VN"/>
<c:set var="root" value="${pageContext.request.contextPath}/video-calls"/>
<c:set var="vcNav" value="list"/>
<!doctype html>
<html lang="vi">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>Lịch gọi video | ElderCare</title>
    <%@ include file="stylesheet.jspf" %>
</head>
<body>
<%@ include file="video-call-header.jspf" %>
<main class="shell portal">
    <section class="portal-banner">
        <p class="eyebrow">SW05 · Liên lạc gia đình · Giờ gọi trung tâm <c:out value="${videoCallHours}"/></p>
        <h1>Lịch gọi video sắp tới</h1>
        <p>
            <c:choose>
                <c:when test="${role == 'FAMILY'}">Chủ động chọn ngày giờ gọi video phù hợp lịch sinh hoạt cư dân. Hệ thống tự phân công nhân viên rảnh hỗ trợ và cho phép đổi người thay khi cần.</c:when>
                <c:when test="${role == 'ELDERLY'}">Theo dõi các lịch gọi video sắp tới với người thân, xác nhận tham gia khi thiết bị sẵn sàng và vào phòng gọi trực tuyến.</c:when>
                <c:otherwise>Theo dõi các lịch gọi gia đình đã đặt, nhận hỗ trợ gọi thay khi đồng nghiệp bận và chuẩn bị thiết bị cho cư dân đúng giờ.</c:otherwise>
            </c:choose>
        </p>
        <div class="actions">
            <c:if test="${role == 'FAMILY'}">
                <a class="button portal-cta" href="${root}/new">Đặt lịch gọi video mới <span aria-hidden="true">+</span></a>
            </c:if>
            <a class="portal-link" href="${root}/history">Xem lịch sử cuộc gọi (${historyCount}) →</a>
        </div>
    </section>

    <c:if test="${not empty notice}"><p class="notice" role="status"><c:out value="${notice}"/></p></c:if>
    <c:if test="${not empty error}"><p class="error" role="alert"><c:out value="${error}"/></p></c:if>

    <c:if test="${not empty reminders}">
        <section class="vc-reminder" aria-label="Nhắc nhở cuộc gọi sắp diễn ra">
            <h2>Cuộc gọi đang diễn ra / sắp đến giờ</h2>
            <ul class="vc-reminder-list">
                <c:forEach items="${reminders}" var="item">
                    <li>
                        <div>
                            <strong>#${item.id} · <c:out value="${item.elderly}"/> &amp; <c:out value="${item.family}"/></strong>
                            <small>
                                · <c:out value="${item.stageLabel}"/>
                                <c:if test="${not empty item.scheduledAt}"> · <fmt:formatDate value="${item.scheduledAt}" pattern="dd/MM/yyyy HH:mm"/></c:if>
                            </small>
                        </div>
                        <a class="button" href="${root}/${item.id}${item.status == 'IN_PROGRESS' ? '/room' : ''}">
                            ${item.status == 'IN_PROGRESS' ? 'Vào phòng gọi ngay' : 'Mở chi tiết'}
                        </a>
                    </li>
                </c:forEach>
            </ul>
        </section>
    </c:if>

    <div class="workflow-toolbar">
        <h2>${role == 'FAMILY' ? 'Lịch gọi đang mở của gia đình' : role == 'ELDERLY' ? 'Lịch gọi sắp tới của bạn' : 'Danh sách lịch gọi cần hỗ trợ'}</h2>
        <c:if test="${role == 'FAMILY'}">
            <a class="button" href="${root}/new">Đặt lịch gọi video +</a>
        </c:if>
    </div>

    <c:if test="${not empty queues}">
        <nav class="workflow-tabs" aria-label="Lọc lịch gọi video">
            <c:forEach items="${queues}" var="queue">
                <a href="?queue=${queue.id}" ${selectedQueue == queue.id ? 'aria-current="page"' : ''}>
                    <c:out value="${queue.label}"/> <strong>${queue.count}</strong>
                </a>
            </c:forEach>
        </nav>
    </c:if>

    <c:choose>
        <c:when test="${empty calls}">
            <div class="workflow-card">
                <p>Chưa có lịch gọi video nào đang mở trong mục này.</p>
                <div class="actions" style="margin-top:.85rem">
                    <c:if test="${role == 'FAMILY'}">
                        <a class="button" href="${root}/new">Đặt lịch gọi video đầu tiên</a>
                    </c:if>
                    <a class="button button-outline" href="${root}/history">Xem lịch sử cuộc gọi (${historyCount})</a>
                </div>
            </div>
        </c:when>
        <c:otherwise>
            <div class="workflow-table-wrap">
                <table class="workflow-table">
                    <thead>
                    <tr>
                        <th scope="col">Cuộc gọi</th>
                        <th scope="col">Thời gian hẹn</th>
                        <th scope="col">Nhân viên hỗ trợ</th>
                        <th scope="col">Giai đoạn</th>
                        <th scope="col">Thao tác</th>
                    </tr>
                    </thead>
                    <tbody>
                    <c:forEach items="${calls}" var="entry">
                        <tr>
                            <th scope="row">
                                <a href="${root}/${entry.id}">#<c:out value="${entry.id}"/> · <c:out value="${entry.elderly}"/></a>
                                <br><small>Người thân: <c:out value="${entry.family}"/> (<c:out value="${entry.relationship}"/>)</small>
                                <c:if test="${not empty entry.purpose}">
                                    <br><small>Mục đích: <c:out value="${entry.purpose}"/></small>
                                </c:if>
                            </th>
                            <td>
                                <c:choose>
                                    <c:when test="${not empty entry.scheduledAt}">
                                        <strong><fmt:formatDate value="${entry.scheduledAt}" pattern="dd/MM/yyyy HH:mm"/></strong>
                                        <br><small>Thời lượng ${empty entry.duration ? 30 : entry.duration} phút</small>
                                    </c:when>
                                    <c:otherwise>
                                        <span>Chưa chọn giờ</span>
                                    </c:otherwise>
                                </c:choose>
                            </td>
                            <td>
                                <c:choose>
                                    <c:when test="${not empty entry.staff}">
                                        <c:out value="${entry.staff}"/>
                                        <c:if test="${account.id == entry.staffId}"><br><small><strong>(Bạn phụ trách)</strong></small></c:if>
                                    </c:when>
                                    <c:otherwise>
                                        <span class="workflow-status vc-status-danger">Chưa có người nhận</span>
                                    </c:otherwise>
                                </c:choose>
                            </td>
                            <td>
                                <span class="workflow-status ${entry.status == 'IN_PROGRESS' ? 'vc-status-live' : entry.stage == 'NEEDS_STAFF' ? 'vc-status-danger' : ''}">
                                    <c:out value="${entry.stageLabel}"/>
                                </span>
                            </td>
                            <td>
                                <c:choose>
                                    <c:when test="${entry.status == 'IN_PROGRESS'}">
                                        <a class="button" href="${root}/${entry.id}/room">Vào phòng gọi →</a>
                                    </c:when>
                                    <c:otherwise>
                                        <a class="quiet-link" href="${root}/${entry.id}">Chi tiết &amp; điều phối →</a>
                                    </c:otherwise>
                                </c:choose>
                            </td>
                        </tr>
                    </c:forEach>
                    </tbody>
                </table>
            </div>
        </c:otherwise>
    </c:choose>

    <c:if test="${not empty notifications}">
        <section class="workflow-card workflow-notifications">
            <h2>Thông báo &amp; nhắc nhở gần đây</h2>
            <ul>
                <c:forEach items="${notifications}" var="item">
                    <li>
                        <strong><c:out value="${item.title}"/></strong>
                        <small> · <fmt:formatDate value="${item.created}" pattern="dd/MM/yyyy HH:mm"/></small>
                        <p><c:out value="${item.content}"/></p>
                    </li>
                </c:forEach>
            </ul>
        </section>
    </c:if>
</main>
</body>
</html>
