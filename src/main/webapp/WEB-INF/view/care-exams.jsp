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
    <%-- The exam type this role books: the manager initial exams, a doctor periodic ones. --%>
    <c:set var="bookKind" value="${role == 'MANAGER' ? 'INITIAL' : 'PERIODIC'}"/>
    <c:set var="bookTab" value="${role == 'MANAGER' ? 'ban-dau' : 'dinh-ky'}"/>
    <div class="workflow-toolbar workflow-toolbar-compact">
        <div>
            <h1>Lịch khám sức khỏe</h1>
            <p class="page-lead">${role == 'DOCTOR' ? 'Đặt lịch khám định kỳ cho người cao tuổi; khám ban đầu do quản lý đặt.'
                : 'Đặt lịch khám ban đầu cho người mới vào ở; khám định kỳ và tái khám do bác sĩ đặt. Gọi bác sĩ khám ngay khi có dấu hiệu bất thường.'}</p>
        </div>
        <c:if test="${role == 'MANAGER' and not empty doctors}"><button class="button button-danger" type="button" onclick="document.getElementById('call-dialog').showModal()">Gọi bác sĩ khám ngay</button></c:if>
    </div>
    <div class="stat-tiles" role="status">
        <a class="stat-tile stat-alert" href="#${bookTab}" data-tab="${bookTab}"><strong>${empty counts.OVERDUE ? 0 : counts.OVERDUE}</strong>Quá hạn</a>
        <a class="stat-tile stat-warn" href="#${bookTab}" data-tab="${bookTab}"><strong>${empty counts.DUE_SOON ? 0 : counts.DUE_SOON}</strong>Sắp đến hạn</a>
        <a class="stat-tile" href="#sap-toi" data-tab="sap-toi"><strong>${empty counts.SCHEDULED ? 0 : counts.SCHEDULED}</strong>Đã có lịch</a>
    </div>
    <c:if test="${not empty error and param.action != 'create' and param.action != 'urgent'}"><p class="error" role="alert"><c:out value="${error}"/></p></c:if>
    <c:if test="${empty error and not empty param.done}">
        <%-- A doctor's own booking is not sent back to them. --%>
        <c:set var="told" value="${role == 'DOCTOR' ? 'quản lý, điều dưỡng' : 'bác sĩ, quản lý, điều dưỡng'}"/>
        <p class="notice" role="status">${param.done == 'create' ? 'Đã tạo lịch khám và thông báo cho '.concat(told).concat('.')
            : param.done == 'update' ? 'Đã lưu thay đổi lịch khám và thông báo cho '.concat(told).concat('.')
            : param.done == 'cancel' ? 'Đã hủy lịch khám và thông báo cho '.concat(told).concat('.')
            : param.done == 'urgent' ? 'Đã gọi bác sĩ khám ngay. Bác sĩ, quản lý và điều dưỡng đã nhận thông báo khẩn.'
            : param.done == 'unchanged' ? 'Lịch khám không có thay đổi nên không cần lưu. Hãy đổi ngày giờ hoặc bác sĩ rồi bấm Lưu thay đổi.' : ''}</p>
    </c:if>

    <%-- The search sits on the tab row: it filters the list of whichever tab is open. --%>
    <div class="tabs-bar">
    <nav class="tabs" role="tablist" aria-label="Lịch khám">
        <c:forTokens items="${role == 'MANAGER' ? 'ban-dau,dinh-ky' : 'dinh-ky,ban-dau'}" delims="," var="tab">
            <c:set var="toBook" value="${counts['TO_BOOK_'.concat(tab == 'ban-dau' ? 'INITIAL' : 'PERIODIC')]}"/>
            <a role="tab" id="tab-${tab}" href="#${tab}" data-tab="${tab}" aria-controls="${tab}">${tab == 'ban-dau' ? 'Khám ban đầu' : 'Khám định kỳ'} <span class="tab-count">${empty toBook ? 0 : toBook}</span></a>
        </c:forTokens>
        <a role="tab" id="tab-sap-toi" href="#sap-toi" data-tab="sap-toi" aria-controls="sap-toi">Sắp tới <span class="tab-count">${fn:length(exams)}</span></a>
        <a role="tab" id="tab-tai-kham" href="#tai-kham" data-tab="tai-kham" aria-controls="tai-kham">Tái khám &amp; khám gấp <span class="tab-count">${requested}</span></a>
        <a role="tab" id="tab-gan-day" href="#gan-day" data-tab="gan-day" aria-controls="gan-day">Gần đây <span class="tab-count">${fn:length(recent)}</span></a>
    </nav>
    <%@ include file="name-search.jspf" %>
    </div>

    <%-- One panel per exam type, the type this role books first. --%>
    <c:forTokens items="${role == 'MANAGER' ? 'INITIAL,PERIODIC' : 'PERIODIC,INITIAL'}" delims="," var="kind">
    <section class="workflow-card workflow-action tab-panel" id="${kind == 'INITIAL' ? 'ban-dau' : 'dinh-ky'}" role="tabpanel" aria-labelledby="tab-${kind == 'INITIAL' ? 'ban-dau' : 'dinh-ky'}">
        <div class="care-card-head">
            <div>
                <h2>${kind == 'INITIAL' ? 'Khám ban đầu cho người mới vào ở' : 'Khám định kỳ'}</h2>
                <p><c:choose>
                    <c:when test="${kind == 'INITIAL'}">Đặt khám trong vòng ${ExamService.INITIAL_EXAM_DAYS} ngày sau tiếp nhận. Nếu đã quá hạn, hãy chọn lịch khám bù sớm nhất còn trống trong kỳ lưu trú.</c:when>
                    <c:otherwise>Bác sĩ tự đặt lịch cho mình. Chu kỳ khám: ${cycle == 'WEEKLY' ? 'hằng tuần' : 'hằng tháng'}.</c:otherwise>
                </c:choose></p>
            </div>
            <c:if test="${kind == bookKind}"><button class="button" type="button" onclick="openExam('')">+ Tạo lịch khám</button></c:if>
        </div>
        <c:set var="rows" value="${0}"/>
        <c:forEach items="${residents}" var="item"><c:if test="${item.dueType == kind}"><c:set var="rows" value="${rows + 1}"/></c:if></c:forEach>
        <c:choose>
            <c:when test="${rows == 0}"><p>${kind == 'INITIAL' ? 'Không có người mới vào ở cần khám ban đầu.' : 'Chưa có người cao tuổi cần khám định kỳ.'}</p></c:when>
            <c:otherwise>
                <div class="workflow-table-wrap"><table class="workflow-table">
                    <thead><tr><th>Người cao tuổi</th><th>Phòng</th><th>Ngày đến hạn</th><th>Trạng thái</th>${kind == 'PERIODIC' ? '<th>Bác sĩ lần trước</th>' : ''}<th>Lịch hiện tại</th>${kind == bookKind ? '<th>Thao tác</th>' : ''}</tr></thead>
                    <tbody><c:forEach items="${residents}" var="item"><c:if test="${item.dueType == kind}"><tr data-name="<c:out value='${item.name}'/>">
                        <td><c:out value="${item.name}"/></td><td><c:out value="${item.room}"/></td>
                        <td><c:out value="${item.due}" default="—"/></td>
                        <td><c:choose>
                            <c:when test="${item.state == 'OVERDUE'}"><span class="workflow-status status-alert">Quá hạn, chưa có lịch</span></c:when>
                            <c:when test="${item.state == 'SCHEDULED'}"><span class="workflow-status">Đã có lịch</span></c:when>
                            <c:when test="${item.state == 'DUE_SOON'}"><span class="workflow-status status-warn">Sắp đến hạn</span></c:when>
                            <c:otherwise><span class="workflow-status status-muted">Chưa đến hạn</span></c:otherwise>
                        </c:choose></td>
                        <c:if test="${kind == 'PERIODIC'}"><td><c:out value="${item.lastDoctorName}" default="—"/></td></c:if>
                        <td><c:choose><c:when test="${not empty item.examAt}"><fmt:formatDate value="${item.examAt}" pattern="dd/MM/yyyy HH:mm"/> · <c:out value="${item.examDoctor}"/></c:when><c:otherwise>—</c:otherwise></c:choose></td>
                        <c:if test="${kind == bookKind}"><td><c:choose><c:when test="${item.state != 'SCHEDULED'}"><button class="button button-outline button-small" type="button" onclick="openExam('${item.id}')">Đặt lịch</button></c:when><c:otherwise>—</c:otherwise></c:choose></td></c:if>
                    </tr></c:if></c:forEach></tbody>
                </table></div>
            </c:otherwise>
        </c:choose>
    </section>
    </c:forTokens>

    <%-- The manager calls a doctor now and books initial exams with a doctor; a doctor books periodic exams with
         themself. The booking form opens as a popup, from the panel head or a resident's row. --%>
    <c:if test="${role == 'MANAGER' and not empty doctors}">
        <c:set var="callAction" value="${root}/exams"/>
        <%@ include file="exam-call.jspf" %>
    </c:if>
    <dialog class="workflow-card workflow-action modal" id="exam-dialog" aria-labelledby="exam-dialog-title">
        <div class="modal-head">
            <h2 id="exam-dialog-title">Đặt lịch ${role == 'MANAGER' ? 'khám ban đầu' : 'khám định kỳ'}</h2>
            <button class="modal-close" type="button" aria-label="Đóng" onclick="this.closest('dialog').close()">×</button>
        </div>
        <c:if test="${not empty error and param.action == 'create'}"><p class="error" role="alert"><c:out value="${error}"/></p></c:if>
        <form class="workflow-action-form" method="post" action="${root}/exams">
            <input type="hidden" name="csrf" value="${csrf}">
            <input type="hidden" name="type" value="${bookKind}">
            <div class="workflow-fields">
                <label>Người cao tuổi<select name="resident" required>
                    <option value="">Chọn người cao tuổi</option>
                    <c:forEach items="${residents}" var="item"><c:if test="${item.dueType == bookKind and item.state != 'SCHEDULED'}"><option value="${item.id}" ${param.resident == item.id.toString() ? 'selected' : ''}><c:out value="${item.name}"/><c:if test="${not empty item.due}"> · đến hạn <c:out value="${item.due}"/></c:if></option></c:if></c:forEach>
                </select></label>
                <c:if test="${role == 'MANAGER'}">
                    <c:set var="doctorPick" value="${param.doctor}"/>
                    <%@ include file="exam-doctor.jspf" %>
                </c:if>
                <c:set var="slotName" value="at"/><c:set var="slotWhat" value="khám"/><c:set var="slotRequired" value="${true}"/>
                <c:set var="slotDate" value="${param.atDate}"/><c:set var="slotTime" value="${param.atTime}"/>
                <%@ include file="exam-time.jspf" %>
            </div>
            <c:if test="${role == 'DOCTOR'}"><p class="med-intro">Lịch được đặt với chính bạn.</p></c:if>
            <button class="button" name="action" value="create">Tạo lịch và thông báo</button>
        </form>
    </dialog>
    <script>
        function openExam(id) {
            var dialog = document.getElementById('exam-dialog');
            if (id) dialog.querySelector('[name=resident]').value = id;
            dialog.showModal();
        }
        <c:if test="${param.action == 'create'}">document.getElementById('exam-dialog').showModal();</c:if>
    </script>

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
                        <%-- The manager changes initial exams, a doctor their own other exams; never once started. --%>
                        <c:set var="mine" value="${empty exam.started and (exam.type == 'INITIAL' ? role == 'MANAGER' : role == 'DOCTOR' and exam.doctorId == account.id)}"/>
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
                            <c:if test="${exam.type == 'INITIAL'}">
                                <c:set var="doctorPick" value="${retry and not empty param.doctor ? param.doctor : exam.doctorId.toString()}"/>
                                <%@ include file="exam-doctor.jspf" %>
                            </c:if>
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
            var start = '${not empty param.exam or param.done == 'update' or param.done == 'cancel' or param.done == 'unchanged' ? 'sap-toi' : bookTab}';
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
