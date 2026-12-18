<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" session="false" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fmt" uri="jakarta.tags.fmt" %>
<%@ taglib prefix="fn" uri="jakarta.tags.functions" %>
<fmt:setLocale value="vi_VN"/>
<fmt:setTimeZone value="Asia/Ho_Chi_Minh"/>
<c:set var="root" value="${pageContext.request.contextPath}/care"/>
<c:set var="states" value="${{'Morning':'Ca sáng', 'Afternoon':'Ca chiều', 'Night':'Ca tối'}}"/>
<c:set var="taskStates" value="${{'PENDING':'Chờ thực hiện','IN_PROGRESS':'Đang thực hiện','COMPLETED':'Đã hoàn thành','NOT_COMPLETED':'Chưa hoàn thành','DEFERRED':'Đề nghị chuyển ca','CANCELLED':'Người già từ chối / hủy'}}"/>
<c:url value="/care" var="scheduleUrl">
    <c:param name="view" value="tasks"/>
    <c:param name="week" value="${taskReturnWeek}"/>
    <c:param name="layout" value="${param.layout == 'list' ? 'list' : 'grid'}"/>
    <c:param name="category" value="${param.category}"/>
    <c:if test="${not empty taskFilterSearch}"><c:param name="q" value="${taskFilterSearch}"/></c:if>
    <c:if test="${taskReturnStatus != 'ALL'}"><c:param name="status" value="${taskReturnStatus}"/></c:if>
</c:url>
<!doctype html>
<html lang="vi">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>Xử lý công việc chăm sóc | ElderCare</title>
    <%@ include file="stylesheet.jspf" %>
</head>
<body>
<%@ include file="app-header.jspf" %>
<main class="shell portal">
    <div class="workflow-toolbar">
        <div>
            <p class="eyebrow"><c:out value="${nurse ? 'Điều dưỡng' : 'Nhân viên chăm sóc'}"/></p>
            <h1>Xử lý công việc</h1>
        </div>
        <a class="button button-outline" href="<c:out value='${scheduleUrl}'/>">← Thời khóa biểu được giao</a>
    </div>
    <c:if test="${not empty error}"><p class="error" role="alert"><c:out value="${error}"/></p></c:if>
    <c:if test="${param.updated == 'started'}"><p class="notice" role="status">Đã bắt đầu công việc. Hãy ghi nhận kết quả sau khi thực hiện.</p></c:if>
    <c:if test="${param.updated == 'reported'}"><p class="notice" role="status">Đã gửi báo cáo công việc cho Quản lý.</p></c:if>
    <c:if test="${param.updated == 'cancelled'}"><p class="notice" role="status">Đã ghi nhận việc người già từ chối hoặc hủy công việc và báo Quản lý.</p></c:if>
    <c:if test="${param.updated == 'deferred'}"><p class="notice" role="status">Đã báo Quản lý cần sắp xếp công việc sang ca sau.</p></c:if>

    <section class="workflow-card workflow-action task-processing-card" id="task-report">
        <header class="assignment-task-heading">
            <div>
                <p class="eyebrow"><c:out value="${categoryLabels[task.category]}" default="Công việc chăm sóc"/></p>
                <h2><c:out value="${task.title}"/></h2>
                <p><strong>Người già:</strong> <c:out value="${task.elderly}"/></p>
            </div>
            <span class="workflow-status" data-task-status="<c:out value='${task.status}'/>"><c:out value="${taskStates[task.status]}" default="${task.status}"/></span>
        </header>

        <fmt:formatDate value="${empty task.startedAt ? task.scheduled : task.startedAt}" pattern="yyyy-MM-dd'T'HH:mm" var="reportStart"/>
        <dl class="workflow-facts">
            <dt>Thời gian dự kiến</dt><dd><fmt:formatDate value="${task.scheduled}" pattern="dd/MM/yyyy HH:mm"/></dd>
            <dt>Ca làm</dt><dd><c:out value="${states[task.shift]}" default="${task.shift}"/> · ${task.shiftStart}–${task.shiftEnd}</dd>
            <dt>Khu vực</dt><dd><c:out value="${task.location}" default="Chưa xác định khu vực"/></dd>
            <dt>Nhân viên phụ trách</dt><dd><c:out value="${task.staff}"/></dd>
        </dl>

        <section class="assignment-task-instructions">
            <h3>Hướng dẫn thực hiện</h3>
            <p><c:out value="${task.description}" default="Thực hiện theo kế hoạch chăm sóc đã được duyệt."/></p>
            <c:if test="${not empty task.needs}"><p><strong>Yêu cầu chăm sóc:</strong> <c:out value="${task.needs}"/></p></c:if>
        </section>
        <c:if test="${not empty task.history or not empty task.allergies}">
            <p class="notice"><strong>Lưu ý sức khỏe:</strong>
                <c:out value="${task.history}" default="Không có tiền sử ghi nhận"/> ·
                Dị ứng: <c:out value="${task.allergies}" default="Không có ghi nhận"/>
            </p>
        </c:if>
        <c:if test="${task.category == 'MEDICATION'}">
            <p class="notice">Chỉ Điều dưỡng thực hiện theo chỉ định của Bác sĩ. Nếu người già từ chối hoặc bỏ lỡ thuốc, hãy ghi nhận và báo theo hướng dẫn chuyên môn; không tự ý cho uống bù hoặc tiêm bù.</p>
        </c:if>

        <c:if test="${task.status == 'PENDING' and not task.startable}">
            <p class="notice">Chưa đến giờ dự kiến. Nút bắt đầu sẽ khả dụng khi đến lịch công việc.</p>
        </c:if>
        <c:if test="${role == 'STAFF' and task.startable and (task.category != 'MEDICATION' or nurse)}">
            <form method="post" action="${root}/task/${task.id}?week=${taskReturnWeek}&amp;status=${taskReturnStatus}">
                <input type="hidden" name="csrf" value="${csrf}">
                <input type="hidden" name="listSearch" value="${fn:escapeXml(taskFilterSearch)}">
                <input type="hidden" name="listStatus" value="${taskReturnStatus}">
                <input type="hidden" name="layout" value="${param.layout == 'list' ? 'list' : 'grid'}">
                <input type="hidden" name="category" value="${fn:escapeXml(param.category)}">
                <button class="button" name="action" value="start">Bắt đầu công việc</button>
            </form>
        </c:if>

        <c:if test="${role == 'STAFF' and task.reportable and (task.category != 'MEDICATION' or nurse)}">
            <form class="workflow-action-form task-report-form" method="post" action="${root}/task/${task.id}?week=${taskReturnWeek}&amp;status=${taskReturnStatus}">
                <input type="hidden" name="csrf" value="${csrf}">

                <input type="hidden" name="listSearch" value="${fn:escapeXml(taskFilterSearch)}">
                <input type="hidden" name="listStatus" value="${taskReturnStatus}">
                <input type="hidden" name="layout" value="${param.layout == 'list' ? 'list' : 'grid'}">
                <input type="hidden" name="category" value="${fn:escapeXml(param.category)}">
                <input type="hidden" name="action" value="report">
                <h3>Báo cáo kết quả</h3>
                <label>Kết quả công việc
                    <select name="outcome" required>
                        <option value="" ${empty param.outcome ? 'selected' : ''} disabled>Chọn kết quả thực hiện</option>
                        <option value="COMPLETED" ${param.outcome == 'COMPLETED' ? 'selected' : ''}>Đã hoàn thành</option>
                        <option value="NOT_COMPLETED" ${param.outcome == 'NOT_COMPLETED' ? 'selected' : ''}>Chưa hoàn thành</option>
                        <option value="CANCELLED" ${param.outcome == 'CANCELLED' ? 'selected' : ''}>Người già từ chối hoặc không thể thực hiện</option>
                        <option value="DEFERRED" ${param.outcome == 'DEFERRED' ? 'selected' : ''}>Đề nghị chuyển sang ca sau</option>
                    </select>
                </label>
                <label>Thời gian thực hiện thực tế
                    <input type="datetime-local" name="actualTime" min="${reportStart}" max="${now}"
                           value="${fn:escapeXml(not empty param.actualTime ? param.actualTime : now)}" required>
                    <small>Thời gian phải từ lúc bắt đầu công việc đến hiện tại.</small>
                </label>
                <label>Kết quả thực hiện hoặc lý do chưa hoàn thành
                    <textarea name="result" maxlength="4000" rows="4" required placeholder="Nếu chưa hoàn thành, hãy ghi rõ lý do và tình trạng thực tế."><c:out value="${pageContext.request.method == 'POST' ? param.result : task.result}"/></textarea>
                </label>
                <label>Ghi chú bàn giao (không bắt buộc)
                    <textarea name="notes" maxlength="1000" rows="3"><c:out value="${pageContext.request.method == 'POST' ? param.notes : task.notes}"/></textarea>
                </label>
                <p>Ghi kết quả nếu hoàn thành; nếu chưa hoàn thành, người già từ chối hoặc đề nghị chuyển ca, hãy ghi rõ lý do trong cùng ô này. Nếu người già mệt hoặc từ chối, không ép thực hiện. Báo cáo được tổng hợp vào nhật ký theo kế hoạch chăm sóc.</p>
                <div class="task-report-actions">
                    <label class="task-incident-field">
                        <input type="checkbox" name="incident" value="true" ${param.incident == 'true' or (empty param.taskId and task.incident) ? 'checked' : ''}>
                        <span>Có sự cố cần lưu ý</span>
                    </label>
                    <button class="button" type="submit">Gửi báo cáo công việc</button>
                </div>
            </form>
        </c:if>

        <c:if test="${not empty task.reportedAt}">
            <section class="assignment-task-instructions task-saved-report">
                <h3>Báo cáo đã gửi</h3>
                <p>Gửi lúc <fmt:formatDate value="${task.reportedAt}" pattern="dd/MM/yyyy HH:mm"/></p>
                <c:if test="${not empty task.performedAt}"><p>Thời gian thực hiện: <fmt:formatDate value="${task.performedAt}" pattern="dd/MM/yyyy HH:mm"/></p></c:if>
                <c:if test="${not empty task.result}"><p><strong>${task.status == 'COMPLETED' ? 'Kết quả' : 'Lý do / tình trạng'}:</strong> <c:out value="${task.result}"/></p></c:if>
                <c:if test="${not empty task.notes}"><p><strong>Ghi chú:</strong> <c:out value="${task.notes}"/></p></c:if>
                <c:if test="${task.incident}"><p class="error">Báo cáo có đánh dấu sự cố.</p></c:if>
            </section>
        </c:if>
        <c:if test="${task.diaryStatus == 'REVISION_REQUIRED' and not empty task.reportedAt and not empty taskReturnDiary}">
            <section class="workflow-card workflow-action">
                <h3>Chỉnh sửa báo cáo theo góp ý của quản lý</h3>
                <p class="notice"><c:out value="${task.diaryReviewNotes}"/></p>
                <p>Chỉ sửa báo cáo công việc được giao cho bạn. Nhật ký sẽ được tạo lại từ các báo cáo sau khi bạn gửi lại.</p>
                <form class="workflow-action-form task-report-form" method="post" action="${root}/task/${task.id}">
                    <input type="hidden" name="csrf" value="${csrf}">
                    <input type="hidden" name="action" value="editReport">
                    <input type="hidden" name="revisionDiary" value="${taskReturnDiary}">
                    <fmt:formatDate value="${task.performedAt}" pattern="yyyy-MM-dd'T'HH:mm" var="performedTimeValue"/>
                    <c:set var="reportOutcome" value="${pageContext.request.method == 'POST' ? param.outcome : task.status}"/>
                    <label>Trạng thái báo cáo
                        <select name="outcome" required>
                            <option value="COMPLETED" ${reportOutcome == 'COMPLETED' ? 'selected' : ''}>Đã hoàn thành</option>
                            <option value="NOT_COMPLETED" ${reportOutcome == 'NOT_COMPLETED' ? 'selected' : ''}>Chưa hoàn thành</option>
                            <option value="CANCELLED" ${reportOutcome == 'CANCELLED' ? 'selected' : ''}>Người già từ chối hoặc không thể thực hiện</option>
                            <option value="DEFERRED" ${reportOutcome == 'DEFERRED' ? 'selected' : ''}>Đề nghị chuyển sang ca sau</option>
                        </select>
                    </label>
                    <label>Thời gian thực hiện
                        <input type="datetime-local" name="actualTime" min="${reportStart}" max="${now}" value="${not empty param.actualTime ? fn:escapeXml(param.actualTime) : performedTimeValue}" required>
                    </label>
                    <label>Kết quả hoặc lý do / tình trạng
                        <textarea name="result" maxlength="4000" rows="4" required><c:out value="${pageContext.request.method == 'POST' ? param.result : task.result}"/></textarea>
                    </label>
                    <label>Ghi chú bàn giao (không bắt buộc)
                        <textarea name="notes" maxlength="1000" rows="3"><c:out value="${pageContext.request.method == 'POST' ? param.notes : task.notes}"/></textarea>
                    </label>
                    <div class="task-report-actions">
                        <label class="task-incident-field"><input type="checkbox" name="incident" value="true" ${param.incident == 'true' or (empty param.incident and task.incident) ? 'checked' : ''}><span>Có sự cố cần lưu ý</span></label>
                        <button class="button" type="submit">Lưu sửa báo cáo</button>
                    </div>
                </form>
            </section>
        </c:if>
    </section>
</main>
</body>
</html>
