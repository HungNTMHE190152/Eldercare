<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" session="false" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fmt" uri="jakarta.tags.fmt" %>
<fmt:setLocale value="vi_VN"/>
<c:set var="root" value="${pageContext.request.contextPath}/video-calls"/>
<c:set var="vcNav" value="new"/>
<!doctype html>
<html lang="vi">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>Đặt lịch gọi video | ElderCare</title>
    <%@ include file="stylesheet.jspf" %>
</head>
<body>
<%@ include file="video-call-header.jspf" %>
<main class="shell portal">
    <div class="workflow-toolbar">
        <div>
            <p class="eyebrow">Màn hình đặt lịch · Giờ gọi video trung tâm <c:out value="${videoCallHours}"/></p>
            <h1>Đặt lịch gọi video mới</h1>
        </div>
        <a class="quiet-link" href="${root}">← Quay lại danh sách</a>
    </div>

    <c:if test="${not empty error}"><p class="error" role="alert"><c:out value="${error}"/></p></c:if>

    <c:choose>
        <c:when test="${empty residents}">
            <section class="workflow-card workflow-action">
                <h2>Chưa có cư dân đủ điều kiện đặt lịch</h2>
                <p>Chỉ có thể đặt lịch gọi video cho cư dân đang lưu trú (<code>ACTIVE</code>) và đã được xác minh mối quan hệ gia đình (<code>VERIFIED</code>).</p>
                <a class="button button-outline" href="${pageContext.request.contextPath}/admissions">Xem hồ sơ lưu trú</a>
            </section>
        </c:when>
        <c:otherwise>
            <c:if test="${residents.size() > 1}">
                <section class="workflow-card workflow-action">
                    <form method="get" action="${root}/new" class="workflow-inline">
                        <label for="preview-resident"><strong>Xem lịch bận của cư dân:</strong></label>
                        <select id="preview-resident" name="elderlyId">
                            <c:forEach items="${residents}" var="resident">
                                <option value="${resident.id}" ${selectedResident.id == resident.id ? 'selected' : ''}>
                                    <c:out value="${resident.name}"/> (<c:out value="${resident.relationship}"/>)
                                </option>
                            </c:forEach>
                        </select>
                        <button class="button button-outline" type="submit">Xem lịch</button>
                    </form>
                </section>
            </c:if>

            <section class="workflow-card workflow-action">
                <h2>1. Chọn ngày giờ &amp; nội dung cuộc gọi</h2>
                <p class="workflow-hint">
                    Người thân chọn trực tiếp thời điểm mong muốn trong khung <strong><c:out value="${videoCallHours}"/></strong> (không cần chờ nhân viên đề xuất giờ).
                    Hệ thống tự động kiểm tra lịch chăm sóc của cư dân (BR55) và phân công <strong>1 nhân viên đang rảnh</strong> (hiện có ${staffCount} nhân viên hỗ trợ). Nếu nhân viên đó bận đột xuất, đồng nghiệp khác sẽ nhận gọi thay mà không làm thay đổi lịch hẹn của gia đình.
                </p>
                <form method="post" action="${root}/new" class="workflow-action-form">
                    <input type="hidden" name="csrf" value="${csrf}">
                    <div class="workflow-fields">
                        <label>Người cao tuổi
                            <select name="elderlyId" required>
                                <c:forEach items="${residents}" var="resident">
                                    <option value="${resident.id}" ${(empty param.elderlyId ? selectedResident.id : param.elderlyId) == resident.id ? 'selected' : ''}>
                                        <c:out value="${resident.name}"/> (<c:out value="${resident.relationship}"/>)
                                    </option>
                                </c:forEach>
                            </select>
                        </label>
                        <label>Thời lượng cuộc gọi
                            <select name="duration" required>
                                <option value="15" ${param.duration == '15' ? 'selected' : ''}>15 phút</option>
                                <option value="30" ${empty param.duration or param.duration == '30' ? 'selected' : ''}>30 phút</option>
                                <option value="45" ${param.duration == '45' ? 'selected' : ''}>45 phút</option>
                                <option value="60" ${param.duration == '60' ? 'selected' : ''}>60 phút</option>
                            </select>
                        </label>
                        <label>Ngày và giờ gọi video
                            <input name="scheduledAt" type="datetime-local" min="${nowInput}" value="<c:out value='${param.scheduledAt}'/>" required>
                            <small>Trong khung <c:out value="${videoCallHours}"/> và không trùng các lịch bận bên dưới.</small>
                        </label>
                        <label>Nội dung / mục đích cuộc gọi
                            <input name="purpose" maxlength="255" placeholder="Ví dụ: Hỏi thăm sức khỏe và trò chuyện cuối tuần" value="<c:out value='${param.purpose}'/>" required>
                        </label>
                        <label class="workflow-wide">Ghi chú thêm cho nhân viên hỗ trợ (tùy chọn)
                            <textarea name="note" maxlength="500" placeholder="Ví dụ: Nhờ nhân viên chỉnh âm lượng loa lớn hơn một chút giúp ông/bà."><c:out value="${param.note}"/></textarea>
                        </label>
                    </div>
                    <div class="actions">
                        <button class="button" type="submit">Xác nhận đặt lịch gọi video</button>
                        <a class="button button-outline" href="${root}">Hủy</a>
                    </div>
                </form>
            </section>

            <section class="workflow-card workflow-action">
                <h2>2. Lịch bận 14 ngày tới của cư dân <c:out value="${selectedResident.name}"/></h2>
                <p class="workflow-hint">
                    <c:if test="${not empty selectedResident.location}">Phòng hiện tại: <strong><c:out value="${selectedResident.location}"/></strong>. </c:if>
                    <c:if test="${not empty selectedResident.stayEnds}">Kỳ lưu trú đến ngày <strong>${selectedResident.stayEnds}</strong>. </c:if>
                    Vui lòng chọn khung giờ tránh các mốc bên dưới để không ảnh hưởng sinh hoạt của cư dân.
                </p>
                <div class="vc-availability-grid">
                    <div class="vc-availability-box">
                        <h3>Công việc chăm sóc dự kiến</h3>
                        <c:choose>
                            <c:when test="${empty careTasks}"><p class="workflow-hint" style="margin:0">Chưa có công việc chăm sóc dự kiến.</p></c:when>
                            <c:otherwise>
                                <ul>
                                    <c:forEach items="${careTasks}" var="task">
                                        <li><strong><fmt:formatDate value="${task.scheduled}" pattern="dd/MM HH:mm"/></strong> · <c:out value="${task.title}"/></li>
                                    </c:forEach>
                                </ul>
                            </c:otherwise>
                        </c:choose>
                    </div>
                    <div class="vc-availability-box">
                        <h3>Lịch khám &amp; uống thuốc</h3>
                        <c:choose>
                            <c:when test="${empty exams and empty medications}"><p class="workflow-hint" style="margin:0">Không có lịch khám hoặc uống thuốc dự kiến.</p></c:when>
                            <c:otherwise>
                                <ul>
                                    <c:forEach items="${exams}" var="exam">
                                        <li><strong><fmt:formatDate value="${exam.scheduled}" pattern="dd/MM HH:mm"/></strong> · Khám sức khỏe (<c:out value="${exam.type}"/>)</li>
                                    </c:forEach>
                                    <c:forEach items="${medications}" var="med">
                                        <li><strong><fmt:formatDate value="${med.scheduled}" pattern="dd/MM HH:mm"/></strong> · Thuốc: <c:out value="${med.medicine}"/></li>
                                    </c:forEach>
                                </ul>
                            </c:otherwise>
                        </c:choose>
                    </div>
                    <div class="vc-availability-box workflow-wide">
                        <h3>Lịch thăm nom / gọi video đã đặt</h3>
                        <c:choose>
                            <c:when test="${empty otherAppointments}"><p class="workflow-hint" style="margin:0">Chưa có lịch hẹn nào khác trong 14 ngày tới.</p></c:when>
                            <c:otherwise>
                                <ul>
                                    <c:forEach items="${otherAppointments}" var="appt">
                                        <li>
                                            <strong><fmt:formatDate value="${appt.scheduled}" pattern="dd/MM/yyyy HH:mm"/></strong>
                                            (${appt.duration} phút) · ${appt.type == 'VISIT' ? 'Thăm nom' : 'Gọi video'} #${appt.id}
                                        </li>
                                    </c:forEach>
                                </ul>
                            </c:otherwise>
                        </c:choose>
                    </div>
                </div>
            </section>
        </c:otherwise>
    </c:choose>
</main>
</body>
</html>
