<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" session="false" %>
<%@ page import="com.eldercare.service.ExamService" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fmt" uri="jakarta.tags.fmt" %>
<%@ taglib prefix="fn" uri="jakarta.tags.functions" %>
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
<%@ include file="app-header.jspf" %>
<main class="shell portal">
    <div class="workflow-toolbar workflow-toolbar-compact">
        <div>
            <h1>Lịch khám sức khỏe</h1>
            <p class="page-lead">${role == 'DOCTOR' ? 'Theo dõi hạn khám và đặt lịch khám của bạn cho người cao tuổi.'
                : 'Theo dõi hạn khám và lịch khám do bác sĩ đặt. Gọi bác sĩ khám ngay khi có dấu hiệu bất thường.'}</p>
        </div>
        <c:if test="${role == 'MANAGER' and not empty doctors}"><button class="button button-danger" type="button" onclick="document.getElementById('call-dialog').showModal()">Gọi bác sĩ khám ngay</button></c:if>
    </div>
    <div class="stat-tiles" role="status">
        <a class="stat-tile stat-alert" href="#can-lich" data-tab="can-lich"><strong>${empty counts.OVERDUE ? 0 : counts.OVERDUE}</strong>Quá hạn</a>
        <a class="stat-tile stat-warn" href="#can-lich" data-tab="can-lich"><strong>${empty counts.DUE_SOON ? 0 : counts.DUE_SOON}</strong>Sắp đến hạn</a>
        <a class="stat-tile" href="#sap-toi" data-tab="sap-toi"><strong>${empty counts.SCHEDULED ? 0 : counts.SCHEDULED}</strong>Đã có lịch</a>
    </div>
    <c:if test="${not empty error and param.action != 'create' and param.action != 'urgent'}"><p class="error" role="alert"><c:out value="${error}"/></p></c:if>
    <c:if test="${empty error and not empty param.done}">
        <p class="notice" role="status">${param.done == 'create' ? 'Đã tạo lịch khám và thông báo cho quản lý, điều dưỡng.'
            : param.done == 'update' ? 'Đã lưu thay đổi lịch khám và thông báo cho quản lý, điều dưỡng.'
            : param.done == 'cancel' ? 'Đã hủy lịch khám và thông báo cho quản lý, điều dưỡng.'
            : param.done == 'urgent' ? 'Đã gọi bác sĩ khám ngay. Bác sĩ, quản lý và điều dưỡng đã nhận thông báo khẩn.'
            : param.done == 'unchanged' ? 'Lịch khám không có thay đổi nên không cần lưu. Hãy đổi ngày giờ rồi bấm Lưu thay đổi.' : ''}</p>
    </c:if>

    <%-- The search sits on the tab row: it filters the list of whichever tab is open. --%>
    <div class="tabs-bar">
    <nav class="tabs" role="tablist" aria-label="Lịch khám">
        <a role="tab" id="tab-can-lich" href="#can-lich" data-tab="can-lich" aria-controls="can-lich">Lịch khám</a>
        <a role="tab" id="tab-sap-toi" href="#sap-toi" data-tab="sap-toi" aria-controls="sap-toi">Sắp tới <span class="tab-count">${fn:length(exams)}</span></a>
        <a role="tab" id="tab-tai-kham" href="#tai-kham" data-tab="tai-kham" aria-controls="tai-kham">Tái khám &amp; khám gấp <span class="tab-count">${requested}</span></a>
        <a role="tab" id="tab-gan-day" href="#gan-day" data-tab="gan-day" aria-controls="gan-day">Gần đây <span class="tab-count">${fn:length(recent)}</span></a>
    </nav>
    <%@ include file="name-search.jspf" %>
    </div>

    <section class="workflow-card workflow-action tab-panel" id="can-lich" role="tabpanel" aria-labelledby="tab-can-lich">
        <div class="care-card-head">
            <div>
                <h2>Người cao tuổi cần lịch khám</h2>
                <p>Chu kỳ khám: ${cycle == 'WEEKLY' ? 'Hằng tuần' : 'Hằng tháng'}</p>
            </div>
            <c:if test="${role == 'DOCTOR'}"><button class="button" type="button" onclick="openExam('')">+ Tạo lịch khám</button></c:if>
        </div>
        <c:choose>
            <c:when test="${empty residents}"><p>Chưa có người cao tuổi đang lưu trú.</p></c:when>
            <c:otherwise>
                <div class="workflow-table-wrap"><table class="workflow-table">
                    <thead><tr><th>Người cao tuổi</th><th>Phòng</th><th>Loại cần khám</th><th>Ngày đến hạn</th><th>Trạng thái</th><th>Bác sĩ lần trước</th><th>Lịch hiện tại</th>${role == 'DOCTOR' ? '<th>Thao tác</th>' : ''}</tr></thead>
                    <tbody><c:forEach items="${residents}" var="item"><tr data-name="<c:out value='${item.name}'/>">
                        <td><c:out value="${item.name}"/></td><td><c:out value="${item.room}"/></td>
                        <td><c:out value="${item.dueType == 'INITIAL' ? 'Khám ban đầu' : 'Khám định kỳ'}"/></td>
                        <td><c:out value="${item.due}" default="—"/></td>
                        <td><c:choose>
                            <c:when test="${item.state == 'OVERDUE'}"><span class="workflow-status status-alert">Quá hạn, chưa có lịch</span></c:when>
                            <c:when test="${item.state == 'SCHEDULED'}"><span class="workflow-status">Đã có lịch</span></c:when>
                            <c:when test="${item.state == 'DUE_SOON'}"><span class="workflow-status status-warn">Sắp đến hạn</span></c:when>
                            <c:otherwise><span class="workflow-status status-muted">Chưa đến hạn</span></c:otherwise>
                        </c:choose></td>
                        <td><c:out value="${item.lastDoctorName}" default="—"/></td>
                        <td><c:choose><c:when test="${not empty item.examAt}"><fmt:formatDate value="${item.examAt}" pattern="dd/MM/yyyy HH:mm"/> · <c:out value="${item.examDoctor}"/></c:when><c:otherwise>—</c:otherwise></c:choose></td>
                        <c:if test="${role == 'DOCTOR'}"><td><c:choose><c:when test="${item.state != 'SCHEDULED'}"><button class="button button-outline button-small" type="button" onclick="openExam('${item.id}')">Đặt lịch</button></c:when><c:otherwise>—</c:otherwise></c:choose></td></c:if>
                    </tr></c:forEach></tbody>
                </table></div>
            </c:otherwise>
        </c:choose>
    </section>

    <%-- Managers call a doctor now; doctors book their own exams in a popup, from the toolbar or a resident's row. --%>
    <c:if test="${role == 'MANAGER' and not empty doctors}">
        <c:set var="callAction" value="${root}/exams"/>
        <%@ include file="exam-call.jspf" %>
    </c:if>
    <c:if test="${role == 'DOCTOR'}">
        <dialog class="workflow-card workflow-action modal" id="exam-dialog" aria-labelledby="exam-dialog-title">
            <div class="modal-head">
                <h2 id="exam-dialog-title">Tạo lịch khám</h2>
                <button class="modal-close" type="button" aria-label="Đóng" onclick="this.closest('dialog').close()">×</button>
            </div>
            <c:if test="${not empty error and param.action == 'create'}"><p class="error" role="alert"><c:out value="${error}"/></p></c:if>
            <form class="workflow-action-form" method="post" action="${root}/exams">
                <input type="hidden" name="csrf" value="${csrf}">
                <div class="workflow-fields">
                    <label>Người cao tuổi<select name="resident" required onchange="pickType(this)">
                        <option value="">Chọn người cao tuổi</option>
                        <c:forEach items="${residents}" var="item"><c:if test="${item.state != 'SCHEDULED'}"><option value="${item.id}" data-type="${item.dueType}" ${param.resident == item.id.toString() ? 'selected' : ''}><c:out value="${item.name}"/> · <c:out value="${item.dueType == 'INITIAL' ? 'Khám ban đầu' : 'Khám định kỳ'}"/><c:if test="${not empty item.due}"> · đến hạn <c:out value="${item.due}"/></c:if></option></c:if></c:forEach>
                    </select></label>
                    <%-- Picking a resident selects the exam type they are due for. The exam is booked with the signed-in doctor. --%>
                    <label>Loại khám<select name="type" id="exam-type">
                        <option value="INITIAL" ${param.type == 'INITIAL' ? 'selected' : ''}>Khám ban đầu</option>
                        <option value="PERIODIC" ${param.type == 'PERIODIC' ? 'selected' : ''}>Khám định kỳ</option>
                    </select></label>
                    <c:set var="slotName" value="at"/><c:set var="slotWhat" value="khám"/><c:set var="slotRequired" value="${true}"/>
                    <c:set var="slotDate" value="${param.atDate}"/><c:set var="slotTime" value="${param.atTime}"/>
                    <%@ include file="exam-time.jspf" %>
                </div>
                <button class="button" name="action" value="create">Tạo lịch và thông báo</button>
            </form>
        </dialog>
        <script>
            function pickType(select) {
                var option = select.selectedOptions[0];
                if (option.dataset.type) select.form.querySelector('#exam-type').value = option.dataset.type;
            }
            function openExam(id) {
                var dialog = document.getElementById('exam-dialog'), resident = dialog.querySelector('[name=resident]');
                if (id) { resident.value = id; resident.dispatchEvent(new Event('change')); }
                dialog.showModal();
            }
            <c:if test="${param.action == 'create'}">document.getElementById('exam-dialog').showModal();</c:if>
        </script>
    </c:if>

    <section class="workflow-card workflow-action tab-panel" id="sap-toi" role="tabpanel" aria-labelledby="tab-sap-toi">
        <h2>Lịch khám sắp tới</h2>
        <c:choose>
            <c:when test="${empty exams}"><p>Chưa có lịch khám nào đang chờ.</p></c:when>
            <c:otherwise><div class="exam-list"><c:forEach items="${exams}" var="exam">
                <details class="exam-item" data-name="<c:out value='${exam.elderly}'/>" ${param.exam == exam.id.toString() ? 'open' : ''}>
                    <summary>
                        <span class="exam-when"><fmt:formatDate value="${exam.scheduled}" pattern="dd/MM/yyyy HH:mm"/></span>
                        <strong><c:out value="${exam.elderly}"/></strong>
                        <c:choose>
                            <c:when test="${not empty exam.started}"><span class="workflow-status status-warn">Đang khám</span></c:when>
                            <c:when test="${exam.late}"><span class="workflow-status status-warn">Quá giờ, chưa khám</span></c:when>
                        </c:choose>
                        <span class="${exam.type == 'ADDITIONAL' ? 'workflow-status status-alert' : ''}">${ExamService.TYPES[exam.type]}</span>
                        <span class="exam-doctor"><c:out value="${exam.doctor}"/></span>
                        <c:set var="mine" value="${role == 'DOCTOR' and exam.doctorId == account.id and empty exam.started}"/>
                        <c:if test="${mine}"><span class="exam-edit">Sửa / Hủy</span></c:if>
                    </summary>
                    <c:if test="${not empty exam.reason}"><p><strong>Lý do:</strong> <c:out value="${exam.reason}"/></p></c:if>
                    <c:if test="${mine}">
                    <fmt:formatDate var="scheduledValue" value="${exam.scheduled}" pattern="yyyy-MM-dd'T'HH:mm"/>
                    <form class="workflow-action-form" method="post" action="${root}/exams">
                        <input type="hidden" name="csrf" value="${csrf}">
                        <input type="hidden" name="exam" value="${exam.id}">
                        <div class="workflow-fields">
                            <c:set var="retry" value="${param.exam == exam.id.toString() and not empty param.atDate}"/>
                            <c:set var="slotDate" value="${retry ? param.atDate : fn:substring(scheduledValue, 0, 10)}"/>
                            <c:set var="slotTime" value="${retry ? param.atTime : fn:substring(scheduledValue, 11, 16)}"/>
                            <%@ include file="exam-time.jspf" %>
                        </div>
                        <div class="actions">
                            <button class="button" name="action" value="update">Lưu thay đổi</button>
                            <button class="button button-outline" name="action" value="cancel" formnovalidate onclick="return confirm('Hủy lịch khám này?')">Hủy lịch</button>
                        </div>
                    </form>
                    </c:if>
                </details>
            </c:forEach></div></c:otherwise>
        </c:choose>
    </section>

    <%-- Follow-ups booked by doctors and urgent calls, waiting to be examined. --%>
    <section class="workflow-card workflow-action tab-panel" id="tai-kham" role="tabpanel" aria-labelledby="tab-tai-kham">
        <h2>Yêu cầu tái khám và khám gấp</h2>
        <p>Tái khám do bác sĩ hẹn khi hoàn tất lần khám trước. Khám gấp do điều dưỡng hoặc quản lý gọi. Cả hai không làm thay đổi hạn khám định kỳ.</p>
        <c:choose>
            <c:when test="${requested == 0}"><p>Không có yêu cầu tái khám hay khám gấp nào đang chờ.</p></c:when>
            <c:otherwise><div class="workflow-table-wrap"><table class="workflow-table">
                <thead><tr><th>Ngày giờ</th><th>Người cao tuổi</th><th>Loại</th><th>Bác sĩ</th><th>Lý do</th></tr></thead>
                <tbody><c:forEach items="${exams}" var="item"><c:if test="${item.type == 'FOLLOW_UP' or item.type == 'ADDITIONAL'}"><tr data-name="<c:out value='${item.elderly}'/>">
                    <td><fmt:formatDate value="${item.scheduled}" pattern="dd/MM/yyyy HH:mm"/></td>
                    <td><c:out value="${item.elderly}"/></td>
                    <td><span class="workflow-status${item.type == 'ADDITIONAL' ? ' status-alert' : ''}">${ExamService.TYPES[item.type]}</span></td>
                    <td><c:out value="${item.doctor}" default="—"/></td>
                    <td><c:out value="${item.reason}" default="—"/></td>
                </tr></c:if></c:forEach></tbody>
            </table></div></c:otherwise>
        </c:choose>
    </section>

    <section class="workflow-card workflow-action tab-panel" id="gan-day" role="tabpanel" aria-labelledby="tab-gan-day">
        <h2>Lịch khám gần đây</h2>
        <c:choose>
            <c:when test="${empty recent}"><p>Chưa có lịch khám nào đã kết thúc.</p></c:when>
            <c:otherwise><div class="workflow-table-wrap"><table class="workflow-table">
                <thead><tr><th>Người cao tuổi</th><th>Loại</th><th>Ngày hẹn</th><th>Bác sĩ</th><th>Trạng thái</th></tr></thead>
                <tbody><c:forEach items="${recent}" var="item"><tr data-name="<c:out value='${item.elderly}'/>">
                    <td><c:out value="${item.elderly}"/></td>
                    <td>${ExamService.TYPES[item.type]}</td>
                    <td><fmt:formatDate value="${item.scheduled}" pattern="dd/MM/yyyy HH:mm"/></td>
                    <td><c:out value="${item.doctor}" default="—"/></td>
                    <td><span class="workflow-status${item.status == 'MISSED' ? ' status-alert' : item.status == 'COMPLETED' ? '' : ' status-muted'}"><c:out value="${item.status == 'COMPLETED' ? 'Đã khám' : item.status == 'MISSED' ? 'Bỏ lỡ' : 'Đã hủy'}"/></span></td>
                </tr></c:forEach></tbody>
            </table></div></c:otherwise>
        </c:choose>
    </section>
    <%-- One tab at a time. The tab is kept in the address (#sap-toi) so a reload stays on it;
         after editing an upcoming exam the page opens on "Sắp tới". --%>
    <script>
        (function () {
            var start = '${not empty param.exam or param.done == 'update' or param.done == 'cancel' or param.done == 'unchanged' ? 'sap-toi' : 'can-lich'}';
            var tabs = document.querySelectorAll('[role=tab]');
            function show(id) {
                tabs.forEach(function (tab) {
                    var on = tab.dataset.tab === id;
                    tab.setAttribute('aria-selected', on);
                    document.getElementById(tab.dataset.tab).hidden = !on;
                });
            }
            document.querySelectorAll('[data-tab]').forEach(function (link) {
                link.addEventListener('click', function (event) {
                    event.preventDefault();
                    history.replaceState(null, '', '#' + link.dataset.tab);
                    show(link.dataset.tab);
                });
            });
            var hash = location.hash.slice(1);
            show(document.querySelector('[role=tab][data-tab="' + hash + '"]') ? hash : start);
        })();
    </script>
</main>
</body>
</html>
