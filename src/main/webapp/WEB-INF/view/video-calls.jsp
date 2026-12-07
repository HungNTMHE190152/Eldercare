<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" session="false" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fmt" uri="jakarta.tags.fmt" %>
<fmt:setLocale value="vi_VN"/>
<c:set var="root" value="${pageContext.request.contextPath}/video-calls"/>
<!doctype html>
<html lang="vi">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>Lịch gọi video | ElderCare</title>
    <%@ include file="stylesheet.jspf" %>
</head>
<body>
<header class="site-header">
    <div class="shell header-inner">
        <%@ include file="brand.jspf" %>
        <nav aria-label="Gọi video">
            <a href="${pageContext.request.contextPath}/portal">Khu vực của tôi</a>
            <a href="${root}" aria-current="page">Lịch gọi video</a>
        </nav>
        <form method="post" action="${pageContext.request.contextPath}/logout">
            <input type="hidden" name="csrf" value="${csrf}">
            <button class="button button-outline" type="submit">Đăng xuất</button>
        </form>
    </div>
</header>
<main class="shell portal">
    <section class="portal-banner">
        <p class="eyebrow">Liên lạc gia đình · Giờ gọi video trung tâm <c:out value="${videoCallHours}"/></p>
        <h1>Lịch gọi video</h1>
        <p>
            <c:choose>
                <c:when test="${role == 'FAMILY'}">Gửi yêu cầu gọi video, xác nhận khung giờ nhân viên đề xuất và tham gia trò chuyện cùng người thân theo lịch.</c:when>
                <c:when test="${role == 'ELDERLY'}">Xem lịch gọi video sắp tới, xác nhận tham gia khi nhân viên đã chuẩn bị thiết bị và xem lại lịch sử cuộc gọi.</c:when>
                <c:otherwise>Kiểm tra lịch sinh hoạt và chăm sóc của cư dân, đề xuất thời gian phù hợp, chuẩn bị thiết bị và hỗ trợ người cao tuổi tham gia cuộc gọi.</c:otherwise>
            </c:choose>
        </p>
    </section>

    <c:if test="${not empty notice}"><p class="notice" role="status"><c:out value="${notice}"/></p></c:if>
    <c:if test="${not empty error}"><p class="error" role="alert"><c:out value="${error}"/></p></c:if>

    <c:if test="${not empty reminders}">
        <section class="vc-reminder" aria-label="Nhắc nhở cuộc gọi sắp diễn ra">
            <h2>Nhắc nhở cuộc gọi đang diễn ra / sắp đến giờ</h2>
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
                        <a class="button" href="${root}/${item.id}">${item.status == 'IN_PROGRESS' ? 'Vào phòng gọi ngay' : 'Mở lịch gọi'}</a>
                    </li>
                </c:forEach>
            </ul>
        </section>
    </c:if>

    <c:if test="${role == 'FAMILY'}">
        <section class="workflow-card workflow-action">
            <h2>Gửi yêu cầu gọi video mới</h2>
            <p class="workflow-hint">Để không ảnh hưởng đến lịch sinh hoạt và chăm sóc của cư dân, nhân viên trung tâm sẽ kiểm tra tính khả dụng và đề xuất khung giờ phù hợp trong khung <strong><c:out value="${videoCallHours}"/></strong>.</p>
            <c:choose>
                <c:when test="${empty residents}">
                    <p class="notice">Hiện chưa có cư dân nào đang lưu trú và đã xác minh mối quan hệ gia đình để đặt lịch gọi video.</p>
                </c:when>
                <c:otherwise>
                    <form method="post" action="${root}" class="workflow-action-form">
                        <input type="hidden" name="csrf" value="${csrf}">
                        <div class="workflow-fields">
                            <label>Người cao tuổi
                                <select name="elderlyId" required>
                                    <option value="">Chọn cư dân</option>
                                    <c:forEach items="${residents}" var="resident">
                                        <option value="${resident.id}" ${param.elderlyId == resident.id ? 'selected' : ''}>
                                            <c:out value="${resident.name}"/> (<c:out value="${resident.relationship}"/>)
                                        </option>
                                    </c:forEach>
                                </select>
                            </label>
                            <label>Thời lượng dự kiến
                                <select name="duration" required>
                                    <option value="15" ${param.duration == '15' ? 'selected' : ''}>15 phút</option>
                                    <option value="30" ${empty param.duration or param.duration == '30' ? 'selected' : ''}>30 phút</option>
                                    <option value="45" ${param.duration == '45' ? 'selected' : ''}>45 phút</option>
                                    <option value="60" ${param.duration == '60' ? 'selected' : ''}>60 phút</option>
                                </select>
                            </label>
                            <label class="workflow-wide">Nội dung / mục đích cuộc gọi
                                <input name="purpose" maxlength="255" placeholder="Ví dụ: Hỏi thăm sức khỏe và trò chuyện cuối tuần" value="<c:out value='${param.purpose}'/>" required>
                            </label>
                            <label class="workflow-wide">Khung giờ mong muốn (tùy chọn)
                                <textarea name="preferredNote" maxlength="500" placeholder="Ví dụ: Gia đình thuận tiện gọi vào sáng thứ 7 từ 09:00 đến 11:00"><c:out value="${param.preferredNote}"/></textarea>
                            </label>
                        </div>
                        <button class="button" type="submit">Gửi yêu cầu gọi video</button>
                    </form>
                </c:otherwise>
            </c:choose>
        </section>
    </c:if>

    <div class="workflow-toolbar">
        <h2>${role == 'FAMILY' ? 'Lịch gọi video của gia đình' : role == 'ELDERLY' ? 'Lịch gọi video của bạn' : 'Danh sách yêu cầu & lịch gọi video'}</h2>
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
            <p class="workflow-card">Chưa có lịch gọi video nào trong mục này.</p>
        </c:when>
        <c:otherwise>
            <div class="workflow-table-wrap">
                <table class="workflow-table">
                    <thead>
                    <tr>
                        <th scope="col">Cuộc gọi</th>
                        <th scope="col">Khung giờ &amp; thời lượng</th>
                        <th scope="col">Giai đoạn xử lý</th>
                        <th scope="col">Thao tác</th>
                    </tr>
                    </thead>
                    <tbody>
                    <c:forEach items="${calls}" var="entry">
                        <tr>
                            <th scope="row">
                                <a href="${root}/${entry.id}">#<c:out value="${entry.id}"/> · <c:out value="${entry.elderly}"/></a>
                                <br>
                                <small>Người thân: <c:out value="${entry.family}"/> (<c:out value="${entry.relationship}"/>)</small>
                                <c:if test="${not empty entry.purpose}">
                                    <br><small>Mục đích: <c:out value="${entry.purpose}"/></small>
                                </c:if>
                            </th>
                            <td>
                                <c:choose>
                                    <c:when test="${not empty entry.scheduledAt}">
                                        <fmt:formatDate value="${entry.scheduledAt}" pattern="dd/MM/yyyy HH:mm"/>
                                        <br><small>Dự kiến ${empty entry.duration ? 30 : entry.duration} phút</small>
                                        <c:if test="${not empty entry.actualDurationText}">
                                            <br><small>Thực tế: <c:out value="${entry.actualDurationText}"/></small>
                                        </c:if>
                                    </c:when>
                                    <c:otherwise>
                                        <span>Chưa chốt giờ</span>
                                        <br><small>Gửi lúc <fmt:formatDate value="${entry.requestedAt}" pattern="dd/MM/yyyy HH:mm"/></small>
                                    </c:otherwise>
                                </c:choose>
                            </td>
                            <td>
                                <span class="workflow-status ${entry.status == 'IN_PROGRESS' ? 'vc-status-live' : (entry.status == 'CANCELLED' or entry.status == 'MISSED') ? 'vc-status-danger' : ''}">
                                    <c:out value="${entry.stageLabel}"/>
                                </span>
                                <br><small>Trạng thái: <c:out value="${entry.status}"/></small>
                            </td>
                            <td>
                                <a class="quiet-link" href="${root}/${entry.id}">
                                    ${entry.status == 'IN_PROGRESS' ? 'Vào phòng gọi →' : 'Chi tiết →'}
                                </a>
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
            <h2>Thông báo &amp; nhắc nhở gọi video</h2>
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

