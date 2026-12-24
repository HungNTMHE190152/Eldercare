<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" session="false" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fmt" uri="jakarta.tags.fmt" %>
<fmt:setLocale value="vi_VN"/>
<!doctype html>
<html lang="vi">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>Thông báo | ElderCare</title>
    <%@ include file="stylesheet.jspf" %>
</head>
<body>
<%@ include file="app-header.jspf" %>
<main class="shell portal">
    <div class="workflow-toolbar workflow-toolbar-compact">
        <div>
            <p class="eyebrow">Hộp thư</p>
            <h1>Thông báo</h1>
        </div>
    </div>
    <c:choose>
        <c:when test="${empty notifications}"><p>Chưa có thông báo nào.</p></c:when>
        <c:otherwise>
            <ul class="notice-list">
                <c:forEach items="${notifications}" var="notification">
                    <li class="notice-item${notification.read ? '' : ' unread'}">
                        <strong><c:out value="${notification.title}"/></strong>
                        <p class="notice-meta"><fmt:formatDate value="${notification.created}" pattern="dd/MM/yyyy HH:mm"/> · <c:out value="${notification.type == 'ADMISSION' ? 'Hồ sơ lưu trú' : notification.type == 'EXAMINATION' ? 'Lịch khám' : notification.type == 'CARE_PLAN' ? 'Kế hoạch chăm sóc' : notification.type == 'CARE_TASK' ? 'Công việc' : notification.type == 'MEDICATION' ? 'Thuốc' : notification.type == 'PRESCRIPTION' ? 'Đơn thuốc' : notification.type == 'HEALTH' ? 'Chỉ số sức khỏe' : notification.type == 'EQUIPMENT_ISSUE' ? 'Thiết bị' : notification.type}"/></p>
                        <c:choose>
                            <c:when test="${notification.type == 'EQUIPMENT_ISSUE'}">
                                <p>Nhân viên đã gửi báo cáo hỏng thiết bị hoặc giường. Manager có thể theo dõi và xử lý trong mục Thiết bị.</p>
                                <c:if test="${navUser.role == 'MANAGER'}"><a class="button button-outline button-compact" href="${pageContext.request.contextPath}/equipment/issues">Mở hàng đợi báo cáo</a></c:if>
                            </c:when>
                            <c:when test="${notification.type == 'PRESCRIPTION'}">
                                <p><c:out value="${notification.content}"/></p>
                                <a class="button button-outline button-compact" href="${pageContext.request.contextPath}/medications">Xem và in đơn thuốc</a>
                            </c:when>
                            <c:otherwise><p><c:out value="${notification.content}"/></p></c:otherwise>
                        </c:choose>
                    </li>
                </c:forEach>
            </ul>
        </c:otherwise>
    </c:choose>
</main>
</body>
</html>
