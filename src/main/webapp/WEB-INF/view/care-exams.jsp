<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" session="false" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fmt" uri="jakarta.tags.fmt" %>
<fmt:setLocale value="vi_VN"/>
<c:set var="root" value="${pageContext.request.contextPath}/care"/>
<!doctype html>
<html lang="vi">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>Lịch khám sức khỏe | ElderCare</title>
    <%@ include file="stylesheet.jspf" %>
</head>
<body>
<header class="site-header">
    <div class="shell header-inner">
        <%@ include file="brand.jspf" %>
        <nav aria-label="Chăm sóc">
            <a href="${pageContext.request.contextPath}/portal">Khu vực của tôi</a><a href="${root}">Chăm sóc</a>
        </nav>
        <%@ include file="notify-bell.jspf" %>
        <form method="post" action="${pageContext.request.contextPath}/logout">
            <input type="hidden" name="csrf" value="${csrf}">
            <button class="button button-outline" type="submit">Đăng xuất</button>
        </form>
    </div>
</header>
<main class="shell portal">
    <div class="workflow-toolbar workflow-toolbar-compact">
        <div>
            <p class="eyebrow">Quản lý</p>
            <h1>Lịch khám sức khỏe</h1>
        </div>
        <div class="toolbar-side">
            <p class="toolbar-summary" role="status">
                <c:if test="${counts.OVERDUE > 0}"><span class="workflow-status status-alert">${counts.OVERDUE} quá hạn</span></c:if>
                <c:if test="${counts.DUE_SOON > 0}"><span class="workflow-status status-warn">${counts.DUE_SOON} sắp đến hạn</span></c:if>
                <span class="workflow-status">${empty counts.SCHEDULED ? 0 : counts.SCHEDULED} đã có lịch</span>
            </p>
            <a class="quiet-link" href="${root}">← Quay lại chăm sóc</a>
        </div>
    </div>
    <c:if test="${not empty error}"><p class="error" role="alert"><c:out value="${error}"/></p></c:if>
    <c:if test="${empty error and not empty param.done}">
        <p class="notice" role="status">${param.done == 'create' ? 'Đã tạo lịch khám và thông báo cho bác sĩ, điều dưỡng.'
            : param.done == 'update' ? 'Đã lưu thay đổi lịch khám và thông báo cho bác sĩ, điều dưỡng.'
            : param.done == 'cancel' ? 'Đã hủy lịch khám và thông báo cho bác sĩ, điều dưỡng.'
            : param.done == 'unchanged' ? 'Lịch khám không có thay đổi nên không cần lưu. Hãy đổi ngày giờ hoặc bác sĩ rồi bấm Lưu thay đổi.' : ''}</p>
    </c:if>

    <section class="workflow-card workflow-action">
        <h2>Người cao tuổi cần lịch khám</h2>
        <p>Chu kỳ khám: ${cycle == 'WEEKLY' ? 'Hằng tuần' : 'Hằng tháng'}</p>
        <c:choose>
            <c:when test="${empty residents}"><p>Chưa có người cao tuổi đang lưu trú.</p></c:when>
            <c:otherwise>
                <div class="workflow-table-wrap"><table class="workflow-table">
                    <thead><tr><th>Người cao tuổi</th><th>Phòng</th><th>Loại cần khám</th><th>Ngày đến hạn</th><th>Trạng thái</th><th>Lịch hiện tại</th></tr></thead>
                    <tbody><c:forEach items="${residents}" var="item"><tr>
                        <td><c:out value="${item.name}"/></td><td><c:out value="${item.room}"/></td>
                        <td><c:out value="${item.dueType == 'INITIAL' ? 'Khám ban đầu' : 'Khám định kỳ'}"/></td>
                        <td><c:out value="${item.due}" default="—"/></td>
                        <td><c:choose>
                            <c:when test="${item.state == 'OVERDUE'}"><span class="workflow-status status-alert">Quá hạn, chưa có lịch</span></c:when>
                            <c:when test="${item.state == 'SCHEDULED'}"><span class="workflow-status">Đã có lịch</span></c:when>
                            <c:when test="${item.state == 'DUE_SOON'}"><span class="workflow-status status-warn">Sắp đến hạn</span></c:when>
                            <c:otherwise><span class="workflow-status status-muted">Chưa đến hạn</span></c:otherwise>
                        </c:choose></td>
                        <td><c:choose><c:when test="${not empty item.examAt}"><fmt:formatDate value="${item.examAt}" pattern="dd/MM/yyyy HH:mm"/> · <c:out value="${item.examDoctor}"/></c:when><c:otherwise>—</c:otherwise></c:choose></td>
                    </tr></c:forEach></tbody>
                </table></div>
            </c:otherwise>
        </c:choose>
    </section>

    <section class="workflow-card workflow-action">
        <h2>Tạo lịch khám</h2>
        <c:choose>
            <c:when test="${empty doctors}"><p class="notice">Chưa có bác sĩ đang hoạt động.</p></c:when>
            <c:otherwise>
                <form class="workflow-action-form" method="post" action="${root}/exams">
                    <input type="hidden" name="csrf" value="${csrf}">
                    <div class="workflow-fields">
                        <label>Người cao tuổi<select name="resident" required>
                            <option value="">Chọn người cao tuổi</option>
                            <c:forEach items="${residents}" var="item"><c:if test="${item.state != 'SCHEDULED'}"><option value="${item.id}" ${param.resident == item.id ? 'selected' : ''}><c:out value="${item.name}"/> · <c:out value="${item.dueType == 'INITIAL' ? 'Khám ban đầu' : 'Khám định kỳ'}"/><c:if test="${not empty item.due}"> · đến hạn <c:out value="${item.due}"/></c:if></option></c:if></c:forEach>
                        </select></label>
                        <label>Loại khám<select name="type">
                            <option value="INITIAL" ${param.type == 'INITIAL' ? 'selected' : ''}>Khám ban đầu</option>
                            <option value="PERIODIC" ${param.type == 'PERIODIC' ? 'selected' : ''}>Khám định kỳ</option>
                        </select></label>
                        <label>Ngày giờ khám (07:00–17:00)<input name="at" type="datetime-local" min="${now}" value="<c:out value='${param.at}'/>" required></label>
                        <label>Bác sĩ<select name="doctor" required>
                            <option value="">Chọn bác sĩ</option>
                            <c:forEach items="${doctors}" var="doctor"><option value="${doctor.id}" ${param.doctor == doctor.id ? 'selected' : ''}><c:out value="${doctor.name}"/><c:if test="${not empty doctor.specialization}"> · <c:out value="${doctor.specialization}"/></c:if></option></c:forEach>
                        </select></label>
                    </div>
                    <button class="button" name="action" value="create">Tạo lịch và thông báo</button>
                </form>
            </c:otherwise>
        </c:choose>
    </section>

    <section class="workflow-card workflow-action">
        <h2>Lịch khám sắp tới</h2>
        <c:choose>
            <c:when test="${empty exams}"><p>Chưa có lịch khám nào đang chờ.</p></c:when>
            <c:otherwise><div class="exam-list"><c:forEach items="${exams}" var="exam">
                <details class="exam-item" ${param.exam == exam.id ? 'open' : ''}>
                    <summary>
                        <span class="exam-when"><fmt:formatDate value="${exam.scheduled}" pattern="dd/MM/yyyy HH:mm"/></span>
                        <strong><c:out value="${exam.elderly}"/></strong>
                        <span><c:out value="${exam.type == 'INITIAL' ? 'Khám ban đầu' : exam.type == 'PERIODIC' ? 'Khám định kỳ' : 'Khám bổ sung'}"/></span>
                        <span class="exam-doctor"><c:out value="${exam.doctor}"/></span>
                        <span class="exam-edit">Sửa / Hủy</span>
                    </summary>
                    <fmt:formatDate var="scheduledValue" value="${exam.scheduled}" pattern="yyyy-MM-dd'T'HH:mm"/>
                    <form class="workflow-action-form" method="post" action="${root}/exams">
                        <input type="hidden" name="csrf" value="${csrf}">
                        <input type="hidden" name="exam" value="${exam.id}">
                        <div class="workflow-fields">
                            <label>Ngày giờ khám (07:00–17:00)<input name="at" type="datetime-local" value="${scheduledValue}" required></label>
                            <label>Bác sĩ<select name="doctor" required><c:forEach items="${doctors}" var="doctor"><option value="${doctor.id}" ${exam.doctorId == doctor.id ? 'selected' : ''}><c:out value="${doctor.name}"/><c:if test="${not empty doctor.specialization}"> · <c:out value="${doctor.specialization}"/></c:if></option></c:forEach></select></label>
                        </div>
                        <div class="actions">
                            <button class="button" name="action" value="update">Lưu thay đổi</button>
                            <button class="button button-outline" name="action" value="cancel" formnovalidate onclick="return confirm('Hủy lịch khám này?')">Hủy lịch</button>
                        </div>
                    </form>
                </details>
            </c:forEach></div></c:otherwise>
        </c:choose>
    </section>

    <section class="workflow-card workflow-action">
        <h2>Lịch khám gần đây</h2>
        <c:choose>
            <c:when test="${empty recent}"><p>Chưa có lịch khám nào đã kết thúc.</p></c:when>
            <c:otherwise><div class="workflow-table-wrap"><table class="workflow-table">
                <thead><tr><th>Người cao tuổi</th><th>Loại</th><th>Ngày hẹn</th><th>Bác sĩ</th><th>Trạng thái</th></tr></thead>
                <tbody><c:forEach items="${recent}" var="item"><tr>
                    <td><c:out value="${item.elderly}"/></td>
                    <td><c:out value="${item.type == 'INITIAL' ? 'Khám ban đầu' : item.type == 'PERIODIC' ? 'Khám định kỳ' : 'Khám bổ sung'}"/></td>
                    <td><fmt:formatDate value="${item.scheduled}" pattern="dd/MM/yyyy HH:mm"/></td>
                    <td><c:out value="${item.doctor}" default="—"/></td>
                    <td><span class="workflow-status${item.status == 'MISSED' ? ' status-alert' : item.status == 'COMPLETED' ? '' : ' status-muted'}"><c:out value="${item.status == 'COMPLETED' ? 'Đã khám' : item.status == 'MISSED' ? 'Bỏ lỡ' : 'Đã hủy'}"/></span></td>
                </tr></c:forEach></tbody>
            </table></div></c:otherwise>
        </c:choose>
    </section>
</main>
</body>
</html>
