<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" session="false" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fmt" uri="jakarta.tags.fmt" %>
<c:set var="careRoot" value="${pageContext.request.contextPath}/care"/>
<c:set var="shifts" value="${{'Morning':'Ca sáng (06:00–14:00)','Afternoon':'Ca chiều (14:00–22:00)','Night':'Ca đêm (22:00–06:00)'}}"/>
<c:set var="taskLabels" value="${{'PENDING':'Chờ thực hiện','IN_PROGRESS':'Đang thực hiện','CANCELLED':'Đã hủy','COMPLETED':'Đã hoàn thành','NOT_COMPLETED':'Chưa hoàn thành','DEFERRED':'Đề nghị chuyển ca'}}"/>
<!doctype html>
<html lang="vi">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>Điều phối phân công theo ca | ElderCare</title>
    <%@ include file="stylesheet.jspf" %>
</head>
<body>
<%@ include file="app-header.jspf" %>
<main class="shell portal">
    <div class="workflow-toolbar">
        <div><p class="eyebrow">Chăm sóc</p><h1>Điều phối phân công theo ca</h1></div>
        <a class="button button-outline" href="${careRoot}">Kế hoạch chăm sóc</a>
    </div>
    <c:if test="${not empty error}"><p class="error" role="alert"><c:out value="${error}"/></p></c:if>
    <c:if test="${not empty param.saved and empty error}"><p class="notice" role="status">Đã cập nhật phân công.</p></c:if>
    <c:if test="${not empty param.cancelled and empty error}"><p class="notice" role="status">Đã hủy công việc và thông báo cho nhân viên được giao.</p></c:if>
    <section class="workflow-card workflow-action" aria-labelledby="board-title">
        <h2 id="board-title">Công việc theo ngày bắt đầu ca</h2>
        <p>Bảng hiển thị công việc theo ngày bắt đầu ca đã lưu.</p>
        <form class="workflow-action-form" method="get">
            <div class="workflow-fields">
                <label>Ngày bắt đầu ca<input name="day" type="date" value="${boardDay}" required></label>
                <label>Ca làm<select name="shiftFilter">
                    <option value="">Tất cả ca</option>
                    <c:forEach items="${shifts}" var="shift">
                        <option value="${shift.key}" ${param.shiftFilter == shift.key ? 'selected' : ''}><c:out value="${shift.value}"/></option>
                    </c:forEach>
                </select></label>
                <label>Nhân viên<select name="staffFilter">
                    <option value="">Tất cả nhân viên</option>
                    <c:forEach items="${employees}" var="employee">
                        <option value="${employee.id}" ${param.staffFilter == employee.id.toString() ? 'selected' : ''}><c:out value="${employee.name}"/></option>
                    </c:forEach>
                </select></label>
            </div>
            <button type="submit" class="button button-outline">Lọc phân công</button>
        </form>
        <c:set var="visibleCount" value="${0}"/>
        <c:forEach items="${tasks}" var="task">
            <c:if test="${(empty param.shiftFilter or param.shiftFilter == task.shift)
                       and (empty param.staffFilter or param.staffFilter == task.employee.toString())}">
                <c:set var="visibleCount" value="${visibleCount + 1}"/>
                <article class="workflow-card workflow-action" id="task-${task.id}">
                    <h3><c:out value="${task.title}"/> · <c:out value="${task.elderly}"/></h3>
                    <p><span class="workflow-status"><c:choose><c:when test="${task.status == 'CANCELLED' and not empty task.reportedAt}">Người già từ chối / hủy</c:when><c:otherwise><c:out value="${taskLabels[task.status]}" default="${task.status}"/></c:otherwise></c:choose></span></p>
                    <dl class="workflow-facts">
                        <dt>Kế hoạch</dt><dd><a href="${careRoot}/plan/${task.planId}"><c:out value="${task.planTitle}"/></a>
                            · <a href="${careRoot}/plan/${task.planId}/tasks#task-${task.id}">Phân công của kế hoạch</a></dd>
                        <dt>Ngày giờ thực hiện</dt><dd><fmt:formatDate value="${task.scheduled}" pattern="dd/MM/yyyy HH:mm"/></dd>
                        <dt>Ca làm</dt><dd><c:out value="${shifts[task.shift]}" default="${task.shift}"/> · ${task.shiftStart}–${task.shiftEnd}</dd>
                        <dt>Người được giao</dt><dd><c:out value="${task.staff}"/></dd>
                        <dt>Khu vực</dt><dd><c:out value="${task.location}" default="—"/></dd>
                    </dl>
                    <c:if test="${task.status == 'PENDING' and task.planStatus == 'ACTIVE'}">
                        <c:set var="editing" value="${not empty error and param.task == task.id.toString()}"/>
                        <details ${editing and param.action != 'cancelTask' ? 'open' : ''}>
                            <summary>Đổi nhân viên, giờ hoặc ca</summary>
                            <form class="workflow-action-form" method="post">
                                <input type="hidden" name="csrf" value="${csrf}">
                                <input type="hidden" name="day" value="${boardDay}">
                                <input type="hidden" name="plan" value="${task.planId}">
                                <input type="hidden" name="task" value="${task.id}">
                                <div class="workflow-fields">
                                    <label>Nhân viên<select name="employee" required>
                                        <option value="">Chọn nhân viên</option>
                                        <c:forEach items="${employees}" var="employee">
                                            <c:if test="${employee.position == (task.type == 'NURSING' ? 'Nurse' : 'Caregiver')}">
                                                <option value="${employee.id}" ${(editing ? param.employee : task.employee.toString()) == employee.id.toString() ? 'selected' : ''}><c:out value="${employee.name}"/></option>
                                            </c:if>
                                        </c:forEach>
                                    </select></label>
                                    <label>Ngày giờ thực hiện<input type="datetime-local" name="at" required
                                         value="<c:out value='${editing ? param.at : task.localTime}'/>"></label>
                                    <label>Ca làm<select name="shift" required>
                                        <c:forEach items="${shifts}" var="shift">
                                            <option value="${shift.key}" ${(editing ? param.shift : task.shift) == shift.key ? 'selected' : ''}><c:out value="${shift.value}"/></option>
                                        </c:forEach>
                                    </select></label>
                                </div>
                                <button class="button" type="submit">Lưu điều phối</button>
                            </form>
                        </details>
                        <details ${editing and param.action == 'cancelTask' ? 'open' : ''}>
                            <summary>Hủy công việc</summary>
                            <form class="workflow-action-form" method="post">
                                <input type="hidden" name="csrf" value="${csrf}">
                                <input type="hidden" name="day" value="${boardDay}">
                                <input type="hidden" name="plan" value="${task.planId}">
                                <input type="hidden" name="task" value="${task.id}">
                                <label><input type="checkbox" name="agreed" value="yes" required> Xác nhận hủy công việc này</label>
                                <button class="button button-outline" name="action" value="cancelTask">Hủy công việc</button>
                            </form>
                        </details>
                    </c:if>
                </article>
            </c:if>
        </c:forEach>
        <c:if test="${visibleCount == 0}"><p>Không có công việc phù hợp cho ngày và bộ lọc đã chọn.</p></c:if>
    </section>
</main>
</body>
</html>
