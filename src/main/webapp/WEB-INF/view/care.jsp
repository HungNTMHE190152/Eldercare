<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" session="false" %>
<%@ page import="com.eldercare.service.CareService, com.eldercare.service.MedicationService" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fmt" uri="jakarta.tags.fmt" %>
<%@ taglib prefix="fn" uri="jakarta.tags.functions" %>
<fmt:setLocale value="vi_VN"/>
<fmt:setTimeZone value="Asia/Ho_Chi_Minh"/>
<c:set var="root" value="${pageContext.request.contextPath}/care"/>
<c:set var="states" value="${{'Morning':'Ca sáng', 'Afternoon':'Ca chiều', 'Night':'Ca tối', 'FULL_DAY':'Cả ngày'}}"/>
<c:choose>
    <c:when test="${not empty dailyDiary}"><c:set var="pageTitle" value="Nhật ký cư dân"/></c:when>
    <c:when test="${not empty exam}"><c:set var="pageTitle" value="Lịch khám và khuyến nghị"/></c:when>
    <c:when test="${taskPage}"><c:set var="pageTitle" value="Phân công theo kế hoạch"/></c:when>
    <c:when test="${not empty plan}"><c:set var="pageTitle" value="Kế hoạch chăm sóc"/></c:when>
    <c:when test="${not empty resident}"><c:set var="pageTitle" value="Hồ sơ người già và lập kế hoạch"/></c:when>
    <c:when test="${role == 'MANAGER' and careView == 'overview'}"><c:set var="pageTitle" value="Tổng quan chăm sóc"/></c:when>
    <c:when test="${role == 'MANAGER' and careView == 'residents'}"><c:set var="pageTitle" value="Người già đang lưu trú"/></c:when>
    <c:when test="${careView == 'plans'}"><c:set var="pageTitle" value="Kế hoạch chăm sóc"/></c:when>
    <c:when test="${role == 'MANAGER' and careView == 'task-dashboard'}"><c:set var="pageTitle" value="Dashboard theo dõi công việc"/></c:when>
    <c:when test="${role == 'MANAGER' and careView == 'tasks'}"><c:set var="pageTitle" value="Theo dõi công việc đã giao"/></c:when>
    <c:when test="${role == 'STAFF' and careView == 'tasks'}"><c:set var="pageTitle" value="Công việc được giao"/></c:when>
    <c:when test="${role == 'STAFF' and careView == 'diaries'}"><c:set var="pageTitle" value="Nhật ký hằng ngày"/></c:when>
    <c:when test="${role == 'MANAGER' and careView == 'diaries'}"><c:set var="pageTitle" value="Nhật ký cư dân theo ngày"/></c:when>
    <c:when test="${role == 'DOCTOR'}"><c:set var="pageTitle" value="Lịch khám"/></c:when>
    <c:otherwise><c:set var="pageTitle" value="Nhật ký chăm sóc cư dân"/></c:otherwise>
</c:choose>
<!doctype html>
<html lang="vi">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title><c:out value="${pageTitle}"/> | ElderCare</title>
    <%@ include file="stylesheet.jspf" %>
</head>
<body>
<%@ include file="app-header.jspf" %>
<main class="shell portal ${role == 'STAFF' and careView == 'tasks' ? 'staff-week-page' : ''}">
    <div class="workflow-toolbar workflow-toolbar-compact">
        <div>
            <p class="eyebrow">${role == 'DOCTOR' ? 'Bác sĩ' : role == 'STAFF' ? 'Nhân viên chăm sóc' : role == 'MANAGER' ? 'Quản lý' : role == 'ELDERLY' ? 'Cư dân' : 'Người thân'}</p>
            <h1><c:out value="${pageTitle}"/></h1>
        </div>
        <c:choose>
            <c:when test="${taskPage}"><a class="quiet-link" href="${root}/plan/${plan.id}">← Chi tiết kế hoạch</a></c:when>
            <c:when test="${not empty plan or not empty resident or not empty exam or not empty dailyDiary}">
                <a class="quiet-link" href="${root}?view=${careView}">← Quay lại danh sách</a>
            </c:when>
        </c:choose>
        <c:if test="${role == 'MANAGER' and empty plan and empty resident and empty exam}">
            <div class="toolbar-side">
                <p class="toolbar-summary" role="status">
                    <span class="workflow-status">${residents.size()} người già đang lưu trú</span>
                    <span class="workflow-status status-muted">${plans.size()} kế hoạch</span>
                </p>
                <a class="button button-outline" href="${root}/assignments">Điều phối theo ca</a>
                <a class="button" href="${root}/exams">Lịch khám sức khỏe</a>
            </div>
        </c:if>
        <c:if test="${role == 'DOCTOR' and empty exam}">
            <p class="toolbar-summary" role="status">
                <span class="workflow-status">${pending.size()} lịch chờ khám</span>
                <c:choose>
                    <c:when test="${alerts > 0}"><span class="workflow-status status-alert">${alerts} người có chỉ số bất thường</span></c:when>
                    <c:otherwise><span class="workflow-status">Không có chỉ số bất thường</span></c:otherwise>
                </c:choose>
            </p>
        </c:if>
    </div>
    <c:if test="${not empty error}"><p class="error" role="alert"><c:out value="${error}"/></p></c:if>
                <c:if test="${param.updated == 'taskRevised'}"><p class="notice" role="status">Đã cập nhật báo cáo hoạt động. Nội dung nhật ký sẽ lấy kết quả mới nhất khi bạn gửi Manager.</p></c:if>
                <c:if test="${param.updated == 'notesSaved'}"><p class="notice" role="status">Đã lưu ghi chú cho nhật ký ngày.</p></c:if>
                <c:if test="${param.updated == 'submitted' and dailyDiary.status == 'PENDING_REVIEW'}"><p class="notice" role="status">Đã gửi nhật ký ngày cho Manager. Nhật ký đang chờ duyệt; bạn có thể xem lại nội dung bên dưới.</p></c:if>
    <c:choose>
        <c:when test="${not empty dailyDiary}">
            <section class="workflow-card workflow-action">
                <h2><c:out value="${dailyDiary.elderly}"/> · <fmt:formatDate value="${dailyDiary.diaryDate}" pattern="EEEE, dd/MM/yyyy"/></h2>
                <p><span class="workflow-status"><c:out value="${diaryLabels[dailyDiary.status]}" default="${dailyDiary.status}"/></span></p>
                <c:if test="${not empty dailyDiary.reviewNotes}"><p class="notice"><strong>Ghi chú của quản lý:</strong> <c:out value="${dailyDiary.reviewNotes}"/></p></c:if>
                <section class="workflow-card diary-task-report">
                    <h3>Hoạt động trong ngày <span class="workflow-status">${fn:length(taskReports)} hoạt động</span></h3>
                    <p>Danh sách hoạt động và thời gian lấy từ kế hoạch; kết quả, tình trạng không hoàn thành và lý do lấy từ báo cáo của Staff.</p>
                    <c:choose>
                        <c:when test="${empty taskReports}"><p class="notice">Chưa có hoạt động nào được lên kế hoạch cho ngày này.</p></c:when>
                        <c:otherwise><div class="workflow-table-wrap"><table class="workflow-table">
                            <thead><tr><th scope="col">Giờ dự kiến / thực hiện</th><th scope="col">Kế hoạch và hoạt động</th><th scope="col">Người thực hiện</th><th scope="col">Trạng thái, kết quả / lý do</th></tr></thead>
                            <tbody><c:forEach items="${taskReports}" var="taskReport"><tr>
                                <td><fmt:formatDate value="${taskReport.scheduled}" pattern="HH:mm"/><c:if test="${not empty taskReport.performedAt}"><br>Thực hiện <fmt:formatDate value="${taskReport.performedAt}" pattern="HH:mm"/></c:if></td>
                                <td><c:if test="${not empty taskReport.planName}"><small>Kế hoạch: <c:out value="${taskReport.planName}"/></small><br></c:if><strong><c:out value="${taskReport.title}"/></strong><br><c:out value="${taskReport.categoryLabel}"/><c:if test="${not empty taskReport.description}"><br><small>Hướng dẫn: <c:out value="${taskReport.description}"/></small></c:if><c:if test="${taskReport.medicationPriority}"><br><span class="workflow-status status-alert">Ưu tiên thuốc</span></c:if></td>
                                <td><c:out value="${taskReport.staff}" default="Chưa phân công"/></td>
                                <td><c:choose>
                                    <c:when test="${empty taskReport.reportedAt}"><span class="workflow-status status-alert">Chưa gửi báo cáo</span></c:when>
                                    <c:otherwise><span class="workflow-status"><c:choose><c:when test="${taskReport.status == 'CANCELLED'}">Cư dân từ chối / hủy</c:when><c:otherwise><c:out value="${taskReport.statusLabel}"/></c:otherwise></c:choose></span></c:otherwise>
                                </c:choose>
                                <c:if test="${not empty taskReport.result}"><br><strong><c:out value="${taskReport.status == 'COMPLETED' ? 'Kết quả' : 'Lý do / tình trạng'}"/>:</strong> <c:out value="${taskReport.result}"/></c:if>
                                <c:if test="${not empty taskReport.notes}"><br><small>Ghi chú: <c:out value="${taskReport.notes}"/></small></c:if>
                                <c:if test="${taskReport.incident}"><br><strong>Có sự cố cần lưu ý</strong></c:if>
                                <c:if test="${taskReport.canEditReport}"><br><a href="${root}/task/${taskReport.id}?revisionDiary=${dailyDiary.id}">Chỉnh sửa báo cáo task theo góp ý</a></c:if></td>
                            </tr></c:forEach></tbody>
                        </table></div></c:otherwise>
                    </c:choose>
                    <c:if test="${role == 'MANAGER' and not empty dailyDiary.taskSummary}"><details><summary>Tổng hợp tất cả hoạt động trong ngày</summary><pre class="diary-task-snapshot"><c:out value="${dailyDiary.taskSummary}"/></pre></details></c:if>
                </section>
                <c:if test="${role == 'STAFF' and (dailyDiary.status == 'DRAFT' or dailyDiary.status == 'REVISION_REQUIRED')}">
                    <section class="workflow-card workflow-action">
                        <h3>Ghi chú của nhân viên</h3>
                        <p>Danh sách hoạt động, giờ thực hiện và kết quả ở trên được lấy từ kế hoạch và báo cáo công việc. Bạn chỉ cần bổ sung ghi chú nếu có.</p>
                        <c:if test="${diaryLate}"><p class="notice">Đã quá hạn nộp trong ngày. Bạn vẫn có thể gửi nhật ký để Manager tiếp nhận.</p></c:if>
                        <form class="workflow-action-form" method="post" action="${root}/diary/${dailyDiary.id}">
                            <input type="hidden" name="csrf" value="${csrf}">
                            <label>Ghi chú bổ sung<textarea name="staffNotes" rows="4" maxlength="4000" placeholder="Ghi nhận thêm tình trạng hoặc thông tin cần Manager biết"><c:out value="${pageContext.request.method == 'POST' ? param.staffNotes : dailyDiary.staffNotes}"/></textarea></label>
                            <c:choose>
                                <c:when test="${allTasksReported}"><p>Tất cả hoạt động trong ngày đã có kết quả. Bạn có thể gửi nhật ký cho Manager duyệt.</p></c:when>
                                <c:otherwise><p class="notice">Chưa thể gửi: các hoạt động sau chưa có báo cáo:</p>
                                    <ul><c:forEach items="${pendingDiaryTasks}" var="pendingTask"><li><c:out value="${pendingTask.title}"/> · <fmt:formatDate value="${pendingTask.scheduled}" pattern="HH:mm"/> · <c:out value="${pendingTask.staff}" default="Chưa phân công"/></li></c:forEach></ul>
                                    <p><a href="${root}?view=tasks">Mở danh sách công việc</a> để hoàn tất các báo cáo.</p>
                                </c:otherwise>
                            </c:choose>
                            <div class="actions">
                                <button class="button button-outline" name="action" value="saveNotes">Lưu ghi chú</button>
                                <button class="button" name="action" value="submit" ${not allTasksReported ? 'disabled' : ''}>Gửi nhật ký ngày cho Manager duyệt</button>
                            </div>
                        </form>
                    </section>
                </c:if>
                <c:if test="${dailyDiary.status != 'DRAFT'}"><dl class="workflow-facts">
                            <dt>Ăn uống</dt><dd><c:out value="${dailyDiary.meals}" default="Chưa có ghi nhận"/></dd>
                            <dt>Vệ sinh cá nhân</dt><dd><c:out value="${dailyDiary.personalCare}" default="Chưa có ghi nhận"/></dd>
                            <dt>Di chuyển</dt><dd><c:out value="${dailyDiary.mobility}" default="Chưa có ghi nhận"/></dd>
                            <dt>Tập thể dục</dt><dd><c:out value="${dailyDiary.exercise}" default="Chưa có ghi nhận"/></dd>
                            <dt>Sinh hoạt, giải trí</dt><dd><c:out value="${dailyDiary.recreation}" default="Chưa có ghi nhận"/></dd>
                            <dt>Nghỉ ngơi</dt><dd><c:out value="${dailyDiary.rest}" default="Chưa có ghi nhận"/></dd>
                            <dt>Sử dụng thuốc</dt><dd><c:out value="${dailyDiary.medication}" default="Chưa có ghi nhận"/></dd>
                            <dt>Sức khỏe</dt><dd><c:out value="${dailyDiary.health}" default="Chưa có ghi nhận"/></dd>
                            <dt>Tinh thần</dt><dd><c:out value="${dailyDiary.mental}" default="Chưa có ghi nhận"/></dd>
                            <dt>Hoạt động khác</dt><dd><c:out value="${dailyDiary.other}" default="Chưa có ghi nhận"/></dd>
                            <dt>Sự cố</dt><dd><c:out value="${dailyDiary.incidents}" default="Không ghi nhận sự cố"/></dd>
                            <dt>Ghi chú nhân viên</dt><dd><c:out value="${dailyDiary.staffNotes}" default="Không có ghi chú"/></dd>
                </dl></c:if>
                <c:if test="${role == 'MANAGER'}">
                    <c:choose>
                        <c:when test="${dailyDiary.status == 'DRAFT'}"><p class="notice">Nhật ký ngày đang chờ Staff ghi chú nếu cần và gửi duyệt sau khi tất cả hoạt động có báo cáo.</p></c:when>
                        <c:when test="${dailyDiary.status == 'PENDING_REVIEW'}">
                            <form class="workflow-action-form" method="post" action="${root}/diary/${dailyDiary.id}">
                                <input type="hidden" name="csrf" value="${csrf}">
                                <label>Ghi chú cho Staff nếu cần bổ sung<textarea name="reviewNotes" maxlength="1000"><c:out value="${param.reviewNotes}"/></textarea></label>
                                <p>Trả lại cần ghi rõ nội dung cần sửa. Phê duyệt và công bố là hai bước riêng.</p>
                                <div class="actions">
                                    <button class="button" name="action" value="approve">Phê duyệt nhật ký</button>
                                    <button class="button button-outline" name="action" value="return">Yêu cầu Staff bổ sung</button>
                                </div>
                            </form>
                        </c:when>
                        <c:when test="${dailyDiary.status == 'APPROVED'}">
                            <form method="post" action="${root}/diary/${dailyDiary.id}">
                                <input type="hidden" name="csrf" value="${csrf}">
                                <button class="button" name="action" value="publish">Gửi nhật ký cho người nhà</button>
                            </form>
                        </c:when>
                    </c:choose>
                </c:if>
                <c:if test="${role == 'MANAGER' and not empty familyDiaryFeedbacks}">
                    <section class="workflow-card workflow-action">
                        <h2>Góp ý từ người thân</h2>
                        <c:forEach items="${familyDiaryFeedbacks}" var="familyNote">
                            <article class="workflow-card">
                                <h3><c:out value="${familyNote.familyName}"/> · Ý kiến</h3>
                                <p class="workflow-terms"><c:out value="${familyNote.feedback}"/></p>
                                <p>Gửi <fmt:formatDate value="${familyNote.submittedAt}" pattern="dd/MM/yyyy HH:mm"/></p>
                                <c:choose>
                                    <c:when test="${empty familyNote.acknowledgedAt}"><form method="post" action="${root}/diary/${dailyDiary.id}"><input type="hidden" name="csrf" value="${csrf}"><input type="hidden" name="familyId" value="${familyNote.familyId}"><input type="hidden" name="feedbackId" value="${familyNote.feedbackId}"><button class="button button-outline button-compact" name="action" value="acknowledgeFeedback">Tiếp nhận ý kiến này</button></form></c:when>
                                    <c:otherwise><p><span class="workflow-status">Đã tiếp nhận</span> · <fmt:formatDate value="${familyNote.acknowledgedAt}" pattern="dd/MM/yyyy HH:mm"/></p></c:otherwise>
                                </c:choose>
                            </article>
                        </c:forEach>
                    </section>
                </c:if>
                <c:if test="${role == 'FAMILY'}">
                    <section class="workflow-card workflow-action">
                        <h2>Góp ý về nhật ký</h2>
                        <form class="workflow-action-form" method="post" action="${root}/diary/${dailyDiary.id}">
                            <input type="hidden" name="csrf" value="${csrf}">
                            <label>Gửi ý kiến mới<textarea name="feedback" rows="4" maxlength="4000" required><c:out value="${param.feedback}"/></textarea></label>
                            <button class="button" name="action" value="feedback">Gửi góp ý cho Manager</button>
                        </form>
                        <h3>Ý kiến đã gửi</h3>
                        <c:if test="${empty familyDiaryFeedbacks}"><p>Bạn chưa gửi ý kiến nào cho nhật ký này.</p></c:if>
                        <c:forEach items="${familyDiaryFeedbacks}" var="familyFeedback">
                            <article class="workflow-card">
                                <h3>Ý kiến · <fmt:formatDate value="${familyFeedback.submittedAt}" pattern="dd/MM/yyyy HH:mm"/></h3>
                                <p class="workflow-terms"><c:out value="${familyFeedback.feedback}"/></p>
                                <c:choose>
                                    <c:when test="${empty familyFeedback.acknowledgedAt}"><span class="workflow-status">Đang chờ Manager tiếp nhận</span></c:when>
                                    <c:otherwise><span class="workflow-status">Manager đã tiếp nhận</span> · <fmt:formatDate value="${familyFeedback.acknowledgedAt}" pattern="dd/MM/yyyy HH:mm"/></c:otherwise>
                                </c:choose>
                            </article>
                        </c:forEach>
                    </section>
                </c:if>
            </section>
        </c:when>
        <c:when test="${not empty exam}">
            <c:set var="typeLabels" value="${{'INITIAL':'Khám ban đầu', 'PERIODIC':'Khám định kỳ', 'ADDITIONAL':'Khám bổ sung'}}"/>
            <section class="workflow-card workflow-action">
                <h2><c:out value="${exam.elderly}"/></h2>
                <p>${typeLabels[exam.type]} · Lịch hẹn <fmt:formatDate value="${exam.scheduled}" pattern="dd/MM/yyyy HH:mm"/>
                    <c:if test="${exam.status == 'COMPLETED'}"> · <span class="workflow-status">Đã khám</span></c:if></p>
                <dl class="workflow-facts">
                    <dt>Tuổi</dt><dd>${exam.age} tuổi · <c:out value="${exam.gender}"/></dd>
                    <dt>Tiền sử bệnh</dt><dd><c:out value="${exam.history}" default="—"/></dd>
                    <dt>Dị ứng</dt><dd><c:out value="${exam.allergies}" default="—"/></dd>
                </dl>
            </section>
            <section class="workflow-card workflow-action">
                <h2>Chỉ số sức khỏe ${CareService.READINGS_BEFORE_EXAM_HOURS} giờ trước giờ khám</h2>
                <c:choose>
                    <c:when test="${empty readings}"><p class="notice">Chưa có chỉ số nào trong ${CareService.READINGS_BEFORE_EXAM_HOURS} giờ trước giờ khám.</p></c:when>
                    <c:otherwise>
                        <c:choose>
                            <c:when test="${abnormalCount > 0}"><p class="error" role="status">Có ${abnormalCount} chỉ số vượt ngưỡng cảnh báo.</p></c:when>
                            <c:otherwise><p class="notice">Các chỉ số trong ngưỡng bình thường.</p></c:otherwise>
                        </c:choose>
                        <div class="workflow-table-wrap"><table class="workflow-table">
                            <thead><tr><th scope="col">Thời điểm</th><th scope="col">Nhịp tim (lần/phút)</th><th scope="col">Huyết áp (mmHg)</th><th scope="col">SpO2 (%)</th><th scope="col">Nhiệt độ (°C)</th><th scope="col">Đường huyết (mg/dL)</th></tr></thead>
                            <tbody><c:forEach items="${readings}" var="reading"><tr>
                                <th scope="row"><fmt:formatDate value="${reading.measured}" pattern="dd/MM/yyyy HH:mm"/></th>
                                <td class="${reading.flags.heart ? 'reading-alert' : ''}"><c:out value="${reading.heart}" default="-"/></td>
                                <td class="${reading.flags.systolic or reading.flags.diastolic ? 'reading-alert' : ''}"><c:out value="${reading.systolic}" default="-"/> / <c:out value="${reading.diastolic}" default="-"/></td>
                                <td class="${reading.flags.spo ? 'reading-alert' : ''}"><c:out value="${reading.spo}" default="-"/></td>
                                <td class="${reading.flags.temperature ? 'reading-alert' : ''}"><c:out value="${reading.temperature}" default="-"/></td>
                                <td class="${reading.flags.glucose ? 'reading-alert' : ''}"><c:out value="${reading.glucose}" default="-"/></td>
                            </tr></c:forEach></tbody>
                        </table></div>
                        <p>Ngưỡng cảnh báo: nhịp tim &lt;50 hoặc &gt;120; huyết áp tâm thu &lt;90 hoặc ≥180; tâm trương ≥110; SpO2 &lt;92; nhiệt độ &lt;35.5 hoặc ≥38.0; đường huyết &lt;70 hoặc &gt;250.</p>
                    </c:otherwise>
                </c:choose>
            </section>
            <c:if test="${not empty previous}">
                <section class="workflow-card workflow-action">
                    <h2>Lần khám trước</h2>
                    <dl class="workflow-facts">
                        <dt>Ngày khám</dt><dd><fmt:formatDate value="${previous.examined}" pattern="dd/MM/yyyy HH:mm"/> · ${typeLabels[previous.type]} · <c:out value="${previous.doctor}" default="—"/></dd>
                        <dt>Chẩn đoán</dt><dd><c:out value="${previous.findings}" default="—"/></dd>
                        <dt>Khuyến nghị</dt><dd><c:out value="${previous.recommendation}" default="—"/></dd>
                    </dl>
                </section>
            </c:if>
            <c:choose>
                <c:when test="${exam.status == 'SCHEDULED'}">
                    <form method="post" class="workflow-card workflow-action workflow-action-form">
                        <h2>Kết quả khám</h2>
                        <input type="hidden" name="csrf" value="${csrf}">
                        <div class="workflow-fields">
                            <label>Triệu chứng<textarea name="symptoms" maxlength="4000"><c:out value="${param.symptoms}"/></textarea></label>
                            <label>Chẩn đoán<textarea name="findings" maxlength="4000" required><c:out value="${param.findings}"/></textarea></label>
                            <label class="workflow-wide">Hướng điều trị<textarea name="treatment" maxlength="4000"><c:out value="${param.treatment}"/></textarea></label>
                            <label class="workflow-wide">Khuyến nghị chăm sóc<textarea name="recommendation" rows="6" maxlength="6000" required><c:out value="${param.recommendation}"/></textarea></label>
                        </div>
                        <%@ include file="care-prescription.jspf" %>
                        <button class="button" type="submit">Hoàn tất khám và gửi kết quả</button>
                    </form>
                </c:when>
                <c:otherwise>
                    <section class="workflow-card workflow-action">
                        <h2>Kết quả khám</h2>
                        <dl class="workflow-facts">
                            <dt>Ngày khám</dt><dd><fmt:formatDate value="${exam.examined}" pattern="dd/MM/yyyy HH:mm"/></dd>
                            <dt>Triệu chứng</dt><dd><c:out value="${exam.symptoms}" default="—"/></dd>
                            <dt>Chẩn đoán</dt><dd><c:out value="${exam.findings}" default="—"/></dd>
                            <dt>Hướng điều trị</dt><dd><c:out value="${exam.treatment}" default="—"/></dd>
                            <dt>Khuyến nghị chăm sóc</dt><dd><c:out value="${exam.recommendation}" default="—"/></dd>
                        </dl>
                    </section>
                    <section class="workflow-card workflow-action">
                        <h2>Đơn thuốc</h2>
                        <c:choose>
                            <c:when test="${empty examMeds}"><p>Không kê thuốc.</p></c:when>
                            <c:otherwise><div class="workflow-table-wrap"><table class="workflow-table">
                                <thead><tr><th scope="col">Thuốc</th><th scope="col">Cách dùng</th><th scope="col">Hướng dẫn</th><th scope="col">Trạng thái</th></tr></thead>
                                <tbody><c:forEach items="${examMeds}" var="med"><tr>
                                    <th scope="row"><c:out value="${med.name}"/> <c:out value="${med.strength}"/></th>
                                    <td><c:out value="${med.line}"/></td>
                                    <td><c:out value="${med.instructions}" default="—"/></td>
                                    <td><span class="workflow-status"><c:out value="${medStatuses[med.status]}"/></span></td>
                                </tr></c:forEach></tbody>
                            </table></div></c:otherwise>
                        </c:choose>
                    </section>
                </c:otherwise>
            </c:choose>
        </c:when>
        <c:when test="${taskPage}">
            <%@ include file="care-plan-assignment.jspf" %>
        </c:when>
        <c:when test="${role == 'MANAGER' and not empty resident and empty plan}">
            <c:if test="${param.updated == 'deleteDraft'}"><p class="notice" role="status">Đã xóa bản nháp.</p></c:if>
            <%@ include file="care-draft.jspf" %>
        </c:when>
        <c:when test="${not empty plan}">
            <c:if test="${param.updated == 'editDraft'}"><p class="notice" role="status">Đã cập nhật bản nháp.</p></c:if>
            <c:if test="${param.updated == 'copyDraft'}"><p class="notice" role="status">Đã sao chép nội dung sang bản nháp mới.</p></c:if>
            <%@ include file="care-plan-summary.jspf" %>
            <div class="plan-detail-layout plan-detail-with-reference">
                <div class="plan-detail-main">
                    <section class="workflow-card workflow-action">
                        <div class="draft-reference-heading">
                            <h2>Thông tin kế hoạch</h2>
                            <a class="quiet-link" href="${root}/plan/${plan.id}/history">Lịch sử phiên bản →</a>
                        </div>
                        <dl class="draft-fact-grid">
                            <div><dt>Bắt đầu áp dụng</dt><dd><fmt:parseDate parseLocale="en" value="${plan.starts}" pattern="yyyy-MM-dd" var="planStartDate" type="date"/><fmt:formatDate value="${planStartDate}" pattern="dd/MM/yyyy"/></dd></div>
                            <div><dt>Kết thúc dự kiến</dt><dd><c:choose><c:when test="${empty plan.ends}">Chưa xác định</c:when><c:otherwise><fmt:parseDate parseLocale="en" value="${plan.ends}" pattern="yyyy-MM-dd" var="planEndDate" type="date"/><fmt:formatDate value="${planEndDate}" pattern="dd/MM/yyyy"/></c:otherwise></c:choose></dd></div>
                            <div><dt>Người lập</dt><dd><c:out value="${plan.author}" default="—"/></dd></div>
                            <c:if test="${not empty plan.confirmer}">
                                <div><dt>Người xác nhận</dt><dd><c:out value="${plan.confirmer}"/><br><fmt:formatDate value="${plan.confirmedAt}" pattern="dd/MM/yyyy HH:mm"/></dd></div>
                            </c:if>
                        </dl>
                        <c:if test="${role == 'MANAGER' and plan.status == 'DRAFT'}">
                            <div class="actions">
                                <a class="button button-outline button-compact" href="#edit-plan-draft">Chỉnh sửa bản nháp</a>
                                <a class="quiet-link" href="#plan-next-step">Đến bước gửi duyệt</a>
                            </div>
                        </c:if>
                        <c:if test="${not empty plan.previousId}"><a class="quiet-link" href="${root}/plan/${plan.previousId}">← Xem phiên bản trước</a></c:if>
                    </section>
                    <section class="workflow-card workflow-action">
                        <h2>Hoạt động chăm sóc</h2>
                        <c:set var="activityText" value="${plan.description}"/>
                        <%@ include file="care-plan-activities.jspf" %>
                    </section>
                    <c:if test="${not empty plan.feedback or not empty plan.feedbackAt}">
                        <section class="workflow-card workflow-action">
                            <h2>Phản hồi của người thân</h2>
                            <c:if test="${not empty plan.feedbackAt}"><small>Phản hồi gần nhất · <fmt:formatDate value="${plan.feedbackAt}" pattern="dd/MM/yyyy HH:mm"/></small></c:if>
                            <c:set var="feedbackText" value="${plan.feedback}"/>
                            <c:set var="feedbackTime" value="${plan.feedbackAt}"/>
                            <%@ include file="care-feedback-entries.jspf" %>
                        </section>
                    </c:if>
                    <c:if test="${role == 'MANAGER' and plan.status == 'DRAFT'}">
                        <details class="workflow-card workflow-action plan-editor" id="edit-plan-draft" open>
                            <summary>Chỉnh sửa bản nháp</summary>
                            <c:set var="draftError" value="${param.action == 'editDraft' and not empty error}"/>
                            <form class="workflow-action-form" method="post">
                                <input type="hidden" name="csrf" value="${csrf}">
                                <label>Tên kế hoạch<input name="title" maxlength="150" required
                                     value="<c:out value='${param.action == "editDraft" and not empty error ? param.title : plan.title}'/>"></label>
                                <div class="workflow-fields">
                                    <label>Bắt đầu<input type="date" name="starts" max="${resident.stayEnds}" required
                                        value="<c:out value='${draftError ? param.starts : plan.starts}'/>"></label>
                                    <label>Kết thúc<input type="date" name="ends" max="${resident.stayEnds}" required
                                        value="<c:out value='${draftError ? param.ends : plan.ends}'/>"></label>
                                </div>
                                <%@ include file="care-draft-timetable.jspf" %>
                                <label>Hoạt động chăm sóc<textarea name="description" maxlength="6000" rows="6" required><c:out value="${param.action == 'editDraft' and not empty error ? param.description : plan.description}"/></textarea></label>
                                <button class="button" name="action" value="editDraft">Lưu thay đổi</button>
                            </form>
                        </details>
                        <details class="workflow-card workflow-action">
                            <summary>Xóa bản nháp</summary>
                            <form class="workflow-action-form" method="post">
                                <input type="hidden" name="csrf" value="${csrf}">
                                <label><input type="checkbox" name="agreed" value="yes" required> Xác nhận xóa bản nháp này</label>
                                <button class="button button-outline" name="action" value="deleteDraft">Xóa bản nháp</button>
                            </form>
                        </details>
                    </c:if>
                    <c:choose>
                        <c:when test="${role == 'MANAGER' and (plan.status == 'DRAFT' or plan.status == 'FAMILY_ACCEPTED')}">
                            <form class="workflow-card workflow-action plan-next-action" id="plan-next-step" method="post">
                                <h2>Bước tiếp theo</h2>
                                <p>${plan.status == 'DRAFT' ? 'Rà soát nội dung đã lưu trước khi gửi cho người thân.' : 'Người thân đã phản hồi. Xác nhận để chuyển sang phân công chăm sóc.'}</p>
                                <input type="hidden" name="csrf" value="${csrf}">
                                <button class="button" name="action" value="${plan.status == 'DRAFT' ? 'send' : 'confirm'}">${plan.status == 'DRAFT' ? 'Gửi kế hoạch cho người thân' : 'Xác nhận kế hoạch cuối cùng'}</button>
                            </form>
                        </c:when>
                        <c:when test="${role == 'MANAGER' and plan.status == 'REVISION_REQUIRED'}">
                            <form class="workflow-card workflow-action" method="post">
                                <h2>Chỉnh sửa theo phản hồi</h2><input type="hidden" name="csrf" value="${csrf}">
                                <label>Tên kế hoạch<input name="title" maxlength="150" value="<c:out value='${empty param.title ? plan.title : param.title}'/>" required></label>
                                <input type="hidden" name="starts" value="${plan.starts}">
                                <input type="hidden" name="ends" value="${plan.ends}">
                                <%@ include file="care-draft-timetable.jspf" %>
                                <label>Nội dung bản sửa<textarea name="description" rows="6" maxlength="6000" required><c:out value="${empty param.description ? plan.description : param.description}"/></textarea></label>
                                <button class="button" name="action" value="revise">Lưu phiên bản mới và gửi lại</button>
                            </form>
                        </c:when>
                        <c:when test="${role == 'MANAGER' and (plan.status == 'CONFIRMED' or plan.status == 'ACTIVE' or not empty tasks)}">
                            <p><a class="button" href="${root}/plan/${plan.id}/tasks">Mở phân công kế hoạch</a></p>
                        </c:when>
                    </c:choose>
                </div>
                <c:if test="${role == 'MANAGER'}">
                    <aside aria-label="Hồ sơ và khuyến nghị">
                        <%@ include file="care-reference.jspf" %>
                        <details class="workflow-card workflow-action plan-health">
                            <summary>Chỉ số sức khỏe gần đây</summary>
                            <%@ include file="care-health.jspf" %>
                        </details>
                    </aside>
                </c:if>
                <c:if test="${role == 'FAMILY'}">
                    <%@ include file="care-family-response.jspf" %>
                </c:if>
            </div>
        </c:when>
        <c:when test="${role == 'DOCTOR'}">
            <section class="workflow-card workflow-action">
                <h2>Chờ khám (${pending.size()})</h2>
                <c:choose>
                    <c:when test="${empty pending}"><p>Không có lịch khám nào đang chờ bạn.</p></c:when>
                    <c:otherwise>
                        <div class="workflow-table-wrap"><table class="workflow-table">
                            <thead><tr><th scope="col">Giờ hẹn</th><th scope="col">Người cao tuổi</th><th scope="col">Phòng</th>
                                <th scope="col">Loại khám</th><th scope="col">Chỉ số ${CareService.READINGS_BEFORE_EXAM_HOURS} giờ</th><th scope="col">Thao tác</th></tr></thead>
                            <tbody><c:forEach items="${pending}" var="item"><tr>
                                <th scope="row"><fmt:formatDate value="${item.scheduled}" pattern="dd/MM HH:mm"/>
                                    <c:if test="${item.today}"> <span class="workflow-status">Hôm nay</span></c:if></th>
                                <td><c:out value="${item.elderly}"/></td>
                                <td><c:out value="${item.room}" default="—"/></td>
                                <td>${item.type == 'INITIAL' ? 'Khám ban đầu' : item.type == 'PERIODIC' ? 'Khám định kỳ' : 'Khám bổ sung'}</td>
                                <td><c:choose>
                                    <c:when test="${item.abnormal > 0}"><span class="workflow-status status-alert">${item.abnormal} chỉ số bất thường</span></c:when>
                                    <c:when test="${item.readings == 0}">Chưa có chỉ số</c:when>
                                    <c:otherwise>Bình thường</c:otherwise>
                                </c:choose></td>
                                <td><a class="button" href="${root}/exam/${item.id}">Khám</a></td>
                            </tr></c:forEach></tbody>
                        </table></div>
                    </c:otherwise>
                </c:choose>
            </section>
            <section class="workflow-card workflow-action">
                <h2>Đã khám gần đây</h2>
                <c:choose>
                    <c:when test="${empty done}"><p>Chưa có lần khám nào được ghi kết quả.</p></c:when>
                    <c:otherwise>
                        <div class="workflow-table-wrap"><table class="workflow-table">
                            <thead><tr><th scope="col">Ngày khám</th><th scope="col">Người cao tuổi</th><th scope="col">Loại khám</th>
                                <th scope="col">Chẩn đoán</th><th scope="col">Thao tác</th></tr></thead>
                            <tbody><c:forEach items="${done}" var="item"><tr>
                                <th scope="row"><fmt:formatDate value="${empty item.examined ? item.scheduled : item.examined}" pattern="dd/MM/yyyy"/></th>
                                <td><c:out value="${item.elderly}"/></td>
                                <td>${item.type == 'INITIAL' ? 'Khám ban đầu' : item.type == 'PERIODIC' ? 'Khám định kỳ' : 'Khám bổ sung'}</td>
                                <td><c:out value="${item.findings}" default="—"/></td>
                                <td><a href="${root}/exam/${item.id}">Xem</a></td>
                            </tr></c:forEach></tbody>
                        </table></div>
                    </c:otherwise>
                </c:choose>
            </section>
        </c:when>
        <c:when test="${role != 'STAFF'}">
            <c:if test="${role == 'MANAGER' and careView == 'overview'}">
                <section class="care-dashboard" aria-label="Các khu vực chăm sóc">
                    <a class="care-dashboard-card" href="${root}?view=residents"><span>Người già đang lưu trú</span><strong>${fn:length(residents)}</strong><small>Xem hồ sơ và lập kế hoạch</small></a>
                    <a class="care-dashboard-card" href="${root}?view=plans"><span>Kế hoạch chăm sóc</span><strong>${fn:length(plans)}</strong><small>Theo dõi kế hoạch và phân công</small></a>
                    <a class="care-dashboard-card" href="${root}?view=tasks"><span>Công việc đã phân công</span><strong>${fn:length(managerTasks)}</strong><small>Xem người phụ trách và mọi trạng thái</small></a>
                    <a class="care-dashboard-card" href="${root}?view=task-dashboard"><span>Dashboard công việc</span><strong>${fn:length(managerTasks)}</strong><small>Theo dõi quá hạn, chuyển ca và thuốc</small></a>
                    <a class="care-dashboard-card" href="${root}?view=diaries"><span>Nhật ký cư dân</span><strong>${fn:length(dailyDiaries)}</strong><small>Kiểm tra, phê duyệt và công bố</small></a>
                </section>
            </c:if>
            <c:if test="${role == 'MANAGER' and careView == 'residents'}">
                <section class="workflow-card workflow-action">
                    <div class="care-card-head">
                        <h2>Người già đang lưu trú</h2>
                        <c:if test="${not empty residents}">
                            <input type="search" class="care-filter" placeholder="Tìm theo tên hoặc phòng..." aria-label="Tìm người già">
                        </c:if>
                    </div>
                    <c:choose>
                        <c:when test="${empty residents}">
                            <div class="care-empty">
                                <p>Chưa có người già đang lưu trú.</p>
                            </div>
                        </c:when>
                        <c:otherwise>
                            <div class="care-resident-grid">
                                <c:forEach items="${residents}" var="item">
                                    <c:set var="resStatusClass" value="${item.planStatus == 'REVISION_REQUIRED' ? ' status-alert' : (item.planStatus == 'DRAFT' or item.planStatus == 'WAITING_FEEDBACK' or item.planStatus == 'FAMILY_ACCEPTED') ? ' status-warn' : ''}"/>
                                    <article class="care-resident-card" data-search="<c:out value='${item.name} ${item.room}'/>">
                                        <div class="care-resident-info">
                                            <strong><c:out value="${item.name}"/></strong>
                                            <c:if test="${not empty item.room}"><small><c:out value="${item.room}"/></small></c:if>
                                            <c:choose>
                                                <c:when test="${not empty item.planStatus}">
                                                    <span class="workflow-status${resStatusClass}"><c:out value="${labels[item.planStatus]}" default="${item.planStatus}"/></span>
                                                </c:when>
                                                <c:when test="${item.hasRecommendation == 1}">
                                                    <span class="workflow-status">Sẵn sàng lập kế hoạch</span>
                                                </c:when>
                                                <c:otherwise>
                                                    <span class="workflow-status status-muted">Chờ khuyến nghị bác sĩ</span>
                                                </c:otherwise>
                                            </c:choose>
                                        </div>
                                        <div class="care-resident-actions">
                                            <c:choose>
                                                <c:when test="${not empty item.planId}">
                                                    <a class="button button-outline care-btn-sm" href="${root}/plan/${item.planId}">Xem kế hoạch</a>
                                                    <a class="quiet-link" href="${root}/resident/${item.id}">Hồ sơ</a>
                                                </c:when>
                                                <c:when test="${item.hasRecommendation == 1}">
                                                    <a class="button care-btn-sm" href="${root}/resident/${item.id}">Lập kế hoạch</a>
                                                </c:when>
                                                <c:otherwise>
                                                    <a class="button button-outline care-btn-sm" href="${root}/resident/${item.id}">Xem hồ sơ</a>
                                                </c:otherwise>
                                            </c:choose>
                                        </div>
                                    </article>
                                </c:forEach>
                            </div>
                            <p class="care-empty-filter" hidden>Không tìm thấy cư dân phù hợp.</p>
                            <script>
                            (function () {
                                var input = document.querySelector('.care-filter');
                                if (!input) return;
                                var cards = Array.from(document.querySelectorAll('.care-resident-card'));
                                var empty = document.querySelector('.care-empty-filter');
                                var plain = function (s) {
                                    return (s || '').toLowerCase().normalize('NFD').replace(/\p{M}/gu, '').replace(/đ/g, 'd').trim();
                                };
                                input.addEventListener('input', function () {
                                    var q = plain(input.value);
                                    var shown = 0;
                                    cards.forEach(function (card) {
                                        var match = !q || plain(card.dataset.search).indexOf(q) >= 0;
                                        card.hidden = !match;
                                        if (match) shown++;
                                    });
                                    if (empty) empty.hidden = shown > 0;
                                });
                            })();
                            </script>
                        </c:otherwise>
                    </c:choose>
                </section>
            </c:if>
            <c:if test="${role == 'FAMILY' and careView == 'plans'}">
                <%@ include file="care-family-plans.jspf" %>
            </c:if>
            <c:if test="${role == 'MANAGER' and careView == 'plans'}">
            <section class="workflow-card workflow-action" id="care-plans">
                <h2>Danh sách kế hoạch</h2>
                <c:choose>
                    <c:when test="${empty plans}">
                        <div class="care-empty">
                            <p>Chưa có kế hoạch chăm sóc nào.</p>
                            <c:if test="${role == 'MANAGER'}">
                                <small>Chọn cư dân đã có khuyến nghị bác sĩ ở mục trên để tạo bản nháp kế hoạch mới.</small>
                            </c:if>
                        </div>
                    </c:when>
                    <c:otherwise>
                        <c:set var="planStatus" value="${not empty labels[param.planStatus] ? param.planStatus : ''}"/>
                        <c:set var="planCount" value="${0}"/>
                        <form class="workflow-fields" method="get" action="#care-plans">
                            <label>Trạng thái kế hoạch<select name="planStatus">
                                <option value="">Tất cả</option>
                                <c:forEach items="${['DRAFT','WAITING_FEEDBACK','REVISION_REQUIRED','FAMILY_ACCEPTED','CONFIRMED','ACTIVE','SUPERSEDED','COMPLETED','CANCELLED']}" var="state">
                                    <c:if test="${state != 'DRAFT' or role == 'MANAGER'}">
                                        <option value="${state}" ${planStatus == state ? 'selected' : ''}><c:out value="${labels[state]}"/></option>
                                    </c:if>
                                </c:forEach>
                            </select></label>
                            <div><button class="button button-outline" type="submit">Lọc kế hoạch</button></div>
                        </form>
                        <div class="workflow-table-wrap"><table class="workflow-table">
                            <thead><tr><th scope="col">Kế hoạch</th><th scope="col">Cư dân</th><th scope="col">Thời gian</th><th scope="col">Trạng thái</th><th scope="col">Thao tác</th></tr></thead>
                            <tbody><c:forEach items="${plans}" var="item">
                                <c:if test="${empty planStatus or item.status == planStatus}">
                                <c:set var="planCount" value="${planCount + 1}"/>
                                <c:set var="planStatusClass" value="${item.status == 'REVISION_REQUIRED' ? ' status-alert' : (item.status == 'DRAFT' or item.status == 'WAITING_FEEDBACK' or item.status == 'FAMILY_ACCEPTED') ? ' status-warn' : ''}"/>
                                <tr>
                                    <th scope="row"><c:out value="${item.title}"/></th>
                                    <td><c:out value="${item.elderly}"/></td>
                                    <td>
                                        <c:if test="${not empty item.starts}"><fmt:parseDate parseLocale="en" value="${item.starts}" pattern="yyyy-MM-dd" var="itemStartDate" type="date"/><fmt:formatDate value="${itemStartDate}" pattern="dd/MM/yyyy"/></c:if>
                                        →
                                        <c:if test="${not empty item.ends}"><fmt:parseDate parseLocale="en" value="${item.ends}" pattern="yyyy-MM-dd" var="itemEndDate" type="date"/><fmt:formatDate value="${itemEndDate}" pattern="dd/MM/yyyy"/></c:if>
                                    </td>
                                    <td><span class="workflow-status${planStatusClass}"><c:out value="${labels[item.status]}" default="${item.status}"/></span></td>
                                    <td><a class="button button-outline care-btn-sm" href="${root}/plan/${item.id}">Mở</a></td>
                                </tr>
                                </c:if>
                            </c:forEach></tbody>
                        </table></div>
                        <p>${planCount}/${plans.size()} kế hoạch</p>
                    </c:otherwise>
                </c:choose>
            </section>
            </c:if>
            <c:if test="${role == 'MANAGER' and careView == 'task-dashboard'}">
                <section class="workflow-card workflow-action">
                    <div class="workflow-section-heading">
                        <div><h2>Tình hình thực hiện công việc</h2><p>${taskTotal} task · Số liệu tổng hợp từ các kế hoạch đang áp dụng.</p></div>
                        <a class="button button-outline button-compact" href="${root}?view=tasks">Mở danh sách và bộ lọc</a>
                    </div>
                    <div class="care-dashboard">
                        <a class="care-dashboard-card" href="${root}?view=tasks&status=PENDING"><span>Chưa thực hiện</span><strong>${taskPending}</strong><small>Đang chờ Staff bắt đầu</small></a>
                        <a class="care-dashboard-card" href="${root}?view=tasks&status=IN_PROGRESS"><span>Đang thực hiện</span><strong>${taskInProgress}</strong><small>Chưa có báo cáo kết quả</small></a>
                        <a class="care-dashboard-card" href="${root}?view=tasks&status=COMPLETED"><span>Đã hoàn thành</span><strong>${taskCompleted}</strong><small>Đã có báo cáo</small></a>
                        <a class="care-dashboard-card" href="${root}?view=tasks&status=NOT_COMPLETED"><span>Chưa hoàn thành</span><strong>${taskNotCompleted}</strong><small>Cần xem kết quả Staff báo cáo</small></a>
                        <a class="care-dashboard-card" href="${root}?view=tasks&status=DEFERRED"><span>Đề nghị chuyển ca</span><strong>${taskDeferred}</strong><small>Cần theo dõi xử lý ở ca tiếp theo</small></a>
                        <a class="care-dashboard-card" href="${root}?view=tasks&status=CANCELLED"><span>Cư dân từ chối / hủy</span><strong>${taskCancelled}</strong><small>Đã ghi nhận lựa chọn của cư dân</small></a>
                        <a class="care-dashboard-card" href="${root}?view=tasks&overdue=1"><span>Quá hạn chưa báo cáo</span><strong>${taskOverdue}</strong><small>Có thể gửi nhắc Staff</small></a>
                        <a class="care-dashboard-card" href="${root}?view=tasks&category=MEDICATION&status=OPEN"><span>Thuốc chưa báo cáo</span><strong>${medicationPending}</strong><small>Ưu tiên theo dõi đúng giờ</small></a>
                        <a class="care-dashboard-card" href="${root}?view=tasks&category=MEDICATION&overdue=1"><span>Thuốc quá giờ</span><strong>${medicationOverdue}</strong><small>Cần nhắc Staff xử lý ngay theo chỉ định</small></a>
                    </div>
                    <p class="notice">Việc dùng thuốc cần được xử lý đúng giờ bởi điều dưỡng. Nếu cư dân từ chối hoặc chưa thể dùng, Staff báo cáo tình trạng thực tế để Manager xử lý theo chuyên môn.</p>
                </section>
                <section class="workflow-card workflow-action">
                    <h2>Công việc cần Manager theo dõi</h2>
                    <c:choose>
                        <c:when test="${empty taskFollowUp}"><p>Không có việc quá hạn hoặc cần xem xét.</p></c:when>
                        <c:otherwise><ul class="care-task-list">
                            <c:forEach items="${taskFollowUp}" var="task" begin="0" end="9">
                                <li><article class="workflow-card">
                                    <strong><c:out value="${task.elderly}"/> · <c:out value="${task.title}"/></strong>
                                    <p>Staff: <c:out value="${task.staff}" default="Chưa phân công"/> · <fmt:formatDate value="${task.scheduled}" pattern="dd/MM/yyyy HH:mm"/></p>
                                    <p><span class="workflow-status"><c:choose><c:when test="${task.status == 'CANCELLED' and not empty task.reportedAt}">Cư dân từ chối / hủy</c:when><c:otherwise><c:out value="${taskLabels[task.status]}" default="${task.status}"/></c:otherwise></c:choose></span>
                                        <c:if test="${task.overdue}"><span class="workflow-status status-alert">Quá hạn</span></c:if>
                                        <c:if test="${task.medicationPriority}"><span class="workflow-status status-alert">Ưu tiên thuốc</span></c:if></p>
                                    <c:if test="${not empty task.result}"><p><strong>${task.status == 'COMPLETED' ? 'Kết quả' : 'Lý do / tình trạng'}:</strong> <c:out value="${task.result}"/></p></c:if>
                                    <c:if test="${not empty task.notes}"><p><strong>Ghi chú:</strong> <c:out value="${task.notes}"/></p></c:if>
                                    <c:if test="${task.incident}"><p class="error">Staff đánh dấu có sự cố cần lưu ý.</p></c:if>
                                    <c:if test="${task.status == 'PENDING' or task.status == 'IN_PROGRESS'}">
                                        <div class="care-task-reminder-bar">
                                            <span>
                                                <c:if test="${task.medicationPriority}"><span class="workflow-status status-alert">Ưu tiên thuốc · tự nhắc mỗi 5 phút</span></c:if>
                                                <c:if test="${not empty task.reminderSentAt}"><small>Nhắc gần nhất <fmt:formatDate value="${task.reminderSentAt}" pattern="dd/MM/yyyy HH:mm"/></small></c:if>
                                            </span>
                                            <c:choose>
                                                <c:when test="${not empty task.staff}">
                                                    <form method="post" action="${root}/task/${task.id}">
                                                        <input type="hidden" name="csrf" value="${csrf}">
                                                        <button class="button button-outline button-compact" name="action" value="remind">
                                                            <c:choose><c:when test="${task.medicationPriority}">Nhắc ngay · ưu tiên thuốc</c:when><c:otherwise>Nhắc hoàn thành công việc</c:otherwise></c:choose>
                                                        </button>
                                                    </form>
                                                </c:when>
                                                <c:otherwise><span class="notice">Chưa có Staff được phân công để nhắc.</span></c:otherwise>
                                            </c:choose>
                                        </div>
                                    </c:if>
                                    <a class="button button-outline button-compact" href="${root}?view=tasks&status=${task.status}">Xem trong danh sách</a>
                                </article></li>
                            </c:forEach>
                        </ul></c:otherwise>
                    </c:choose>
                </section>
            </c:if>
            <c:if test="${role == 'MANAGER' and careView == 'tasks'}">
                <section class="workflow-card workflow-action">
                    <h2>Công việc đã phân công</h2>
                    <p>Theo dõi Staff phụ trách, thời gian và kết quả của cả việc đã hoàn thành lẫn chưa hoàn thành.</p>
                    <c:if test="${empty managerTasks}"><p>Không có công việc phù hợp với bộ lọc hiện tại.</p></c:if>
                    <form class="workflow-task-filter" method="get" action="${root}">
                        <input type="hidden" name="view" value="tasks">
                        <label for="manager-task-search">Tìm cư dân, công việc hoặc Staff<input id="manager-task-search" type="search" name="q" maxlength="100" value="${fn:escapeXml(taskFilterSearch)}" placeholder="Nhập từ khóa"></label>
                        <label for="manager-task-status">Trạng thái<select id="manager-task-status" name="status">
                            <option value="ALL" ${taskFilterStatus == 'ALL' ? 'selected' : ''}>Tất cả trạng thái</option>
                            <option value="OPEN" ${taskFilterStatus == 'OPEN' ? 'selected' : ''}>Chưa có báo cáo</option>
                            <option value="PENDING" ${taskFilterStatus == 'PENDING' ? 'selected' : ''}>Chưa thực hiện</option>
                            <option value="IN_PROGRESS" ${taskFilterStatus == 'IN_PROGRESS' ? 'selected' : ''}>Đang thực hiện</option>
                            <option value="COMPLETED" ${taskFilterStatus == 'COMPLETED' ? 'selected' : ''}>Đã hoàn thành</option>
                            <option value="NOT_COMPLETED" ${taskFilterStatus == 'NOT_COMPLETED' ? 'selected' : ''}>Chưa hoàn thành</option>
                            <option value="DEFERRED" ${taskFilterStatus == 'DEFERRED' ? 'selected' : ''}>Đề nghị chuyển ca</option>
                            <option value="CANCELLED" ${taskFilterStatus == 'CANCELLED' ? 'selected' : ''}>Cư dân từ chối / hủy</option>
                        </select></label>
                        <label for="manager-task-category">Nhóm công việc<select id="manager-task-category" name="category">
                            <option value="ALL" ${taskFilterCategory == 'ALL' ? 'selected' : ''}>Tất cả nhóm</option>
                            <c:forEach items="${categoryOptions}" var="category"><option value="${category}" ${taskFilterCategory == category ? 'selected' : ''}><c:out value="${categoryLabels[category]}"/></option></c:forEach>
                        </select></label>
                        <label class="workflow-checkbox"><input type="checkbox" name="overdue" value="1" ${taskFilterOverdue ? 'checked' : ''}> Chỉ xem việc quá hạn chưa báo cáo</label>
                        <div class="workflow-task-filter-actions"><button class="button button-outline button-compact" type="submit">Lọc công việc</button>
                            <c:if test="${not empty taskFilterSearch or taskFilterStatus != 'ALL' or taskFilterCategory != 'ALL' or taskFilterOverdue}"><a href="${root}?view=tasks">Xóa lọc</a></c:if>
                        </div>
                    </form>
                    <ul class="care-task-list">
                    <c:forEach items="${managerTasks}" var="task">
                        <li>
                            <article class="workflow-card care-task-item">
                            <details class="care-task-details">
                                <summary class="care-task-summary">
                                    <span class="care-task-summary-main">
                                        <strong><c:out value="${task.elderly}"/> · <c:out value="${task.title}"/></strong>
                                        <small>Staff: <c:out value="${task.staff}" default="Chưa phân công"/>
                                            <c:if test="${not empty task.position}">· ${task.position == 'Nurse' ? 'Điều dưỡng' : 'Chăm sóc'}</c:if>
                                            · <fmt:formatDate value="${task.scheduled}" pattern="dd/MM/yyyy HH:mm"/>
                                        </small>
                                    </span>
                                    <span class="workflow-status"><c:choose><c:when test="${task.status == 'CANCELLED' and not empty task.reportedAt}">Cư dân từ chối / hủy</c:when><c:otherwise><c:out value="${taskLabels[task.status]}" default="${task.status}"/></c:otherwise></c:choose></span>
                                </summary>
                                <div class="care-task-content">
                                    <c:if test="${task.category == 'MEDICATION'}"><p><span class="workflow-status status-alert">Ưu tiên thuốc · cần xử lý đúng giờ</span></p></c:if>
                                    <p>Thời gian dự kiến <fmt:formatDate value="${task.scheduled}" pattern="dd/MM/yyyy HH:mm"/>
                                        · Ca <c:out value="${states[task.shift]}" default="${task.shift}"/>
                                        <c:if test="${not empty task.location}">· <c:out value="${task.location}"/></c:if>
                                    </p>
                                    <c:if test="${not empty task.performedAt}"><p>Thời gian thực hiện <fmt:formatDate value="${task.performedAt}" pattern="dd/MM/yyyy HH:mm"/></p></c:if>
                                    <c:if test="${not empty task.result}"><p><strong>${task.status == 'COMPLETED' ? 'Kết quả' : 'Lý do / tình trạng'}:</strong> <c:out value="${task.result}"/></p></c:if>
                                    <c:if test="${not empty task.notes}"><p><strong>Ghi chú:</strong> <c:out value="${task.notes}"/></p></c:if>
                                    <c:if test="${task.incident}"><p class="error">Staff đánh dấu có sự cố cần lưu ý.</p></c:if>
                                    <c:choose>
                                        <c:when test="${task.status == 'PENDING' or task.status == 'IN_PROGRESS'}">
                                            <c:if test="${not empty task.reminderSentAt}"><p>Nhắc gần nhất <fmt:formatDate value="${task.reminderSentAt}" pattern="dd/MM/yyyy HH:mm"/></p></c:if>
                                            <c:if test="${task.category == 'MEDICATION'}"><p class="notice">Thuốc là việc ưu tiên: cần xử lý đúng giờ hoặc báo cáo ngay nếu không thể thực hiện.</p></c:if>
                                        </c:when>
                                        <c:when test="${task.status == 'COMPLETED'}"><span class="workflow-status">Đã hoàn thành và ghi nhận</span></c:when>
                                        <c:when test="${task.status == 'NOT_COMPLETED'}"><p class="notice">Staff đã báo cáo chưa hoàn thành. Xem kết quả ở trên.</p></c:when>
                                        <c:when test="${task.status == 'DEFERRED'}"><p class="notice">Staff đã báo công việc cần chuyển sang ca sau. Thông tin đã được gửi Manager và hiển thị trên Dashboard công việc.</p></c:when>
                                        <c:when test="${task.status == 'CANCELLED' and not empty task.reportedAt}"><p class="notice">Cư dân đã từ chối hoặc không thể thực hiện. Công việc không bị ép tiếp tục.</p></c:when>
                                    </c:choose>
                                </div>
                            </details>
                            <c:if test="${task.status == 'PENDING' or task.status == 'IN_PROGRESS'}">
                                <div class="care-task-reminder-bar">
                                    <span>
                                        <c:if test="${task.category == 'MEDICATION'}"><span class="workflow-status status-alert">Ưu tiên thuốc · tự nhắc mỗi 5 phút</span></c:if>
                                        <c:if test="${not empty task.reminderSentAt}"><small>Nhắc gần nhất <fmt:formatDate value="${task.reminderSentAt}" pattern="dd/MM/yyyy HH:mm"/></small></c:if>
                                    </span>
                                    <c:choose>
                                        <c:when test="${not empty task.staff}">
                                            <form method="post" action="${root}/task/${task.id}">
                                                <input type="hidden" name="csrf" value="${csrf}">
                                                <button class="button button-outline button-compact" name="action" value="remind">
                                                    <c:choose><c:when test="${task.category == 'MEDICATION'}">Nhắc ngay · ưu tiên thuốc</c:when><c:otherwise>Nhắc hoàn thành công việc</c:otherwise></c:choose>
                                                </button>
                                            </form>
                                        </c:when>
                                        <c:otherwise><span class="notice">Chưa có Staff được phân công để nhắc.</span></c:otherwise>
                                    </c:choose>
                                </div>
                            </c:if>
                            </article>
                        </li>
                    </c:forEach>
                    </ul>
                </section>
            </c:if>
            <c:if test="${role == 'MANAGER' and careView == 'diaries'}">
                <section class="workflow-card workflow-action">
                    <h2>Nhật ký cư dân theo ngày</h2>
                    <c:if test="${empty dailyDiaries}"><p>Chưa có nhật ký cư dân.</p></c:if>
                    <ul class="workflow-services workflow-services-actions"><c:forEach items="${dailyDiaries}" var="item"><li>
                        <span class="diary-row-person">
                            <span><c:out value="${item.elderly}"/> · <fmt:formatDate value="${item.diaryDate}" pattern="EEEE, dd/MM/yyyy"/></span>
                            <small>Hạn nộp <fmt:formatDate value="${item.diaryDeadline}" pattern="HH:mm dd/MM/yyyy"/></small>
                        </span>
                        <a class="button button-outline button-compact" href="${root}/diary/${item.id}">Xem nhật ký</a>
                        <span class="diary-row-status">
                            <span class="workflow-status"><c:out value="${diaryLabels[item.status]}" default="${item.status}"/></span>
                            <c:if test="${item.late}"><span class="workflow-status"><c:out value="${item.lateLabel}"/></span></c:if>
                        </span>
                    </li></c:forEach></ul>
                </section>
            </c:if>
            <c:if test="${(role == 'FAMILY' or role == 'ELDERLY') and careView == 'diaries'}">
                <section class="workflow-card workflow-action">
                    <h2>Nhật ký sinh hoạt đã được công bố</h2>
                    <c:if test="${empty dailyDiaries}"><p>Chưa có nhật ký được công bố.</p></c:if>
                    <c:forEach items="${dailyDiaries}" var="entry">
                        <article class="workflow-card">
                            <h3><c:if test="${role == 'FAMILY'}"><c:out value="${entry.elderly}"/> · </c:if><fmt:formatDate value="${entry.diaryDate}" pattern="EEEE, dd/MM/yyyy"/></h3>
                            <dl class="workflow-facts">
                                <dt>Ăn uống</dt><dd><c:out value="${entry.meals}" default="Chưa có ghi nhận"/></dd>
                                <dt>Vệ sinh cá nhân</dt><dd><c:out value="${entry.personalCare}" default="Chưa có ghi nhận"/></dd>
                                <dt>Vận động</dt><dd><c:out value="${entry.mobility}" default="Chưa có ghi nhận"/> <c:out value="${entry.exercise}"/></dd>
                                <dt>Sinh hoạt, nghỉ ngơi</dt><dd><c:out value="${entry.recreation}" default="Chưa có ghi nhận"/> <c:out value="${entry.rest}"/></dd>
                                <dt>Sử dụng thuốc</dt><dd><c:out value="${entry.medication}" default="Chưa có ghi nhận"/></dd>
                                <dt>Kết quả công việc</dt><dd><pre class="diary-task-snapshot"><c:out value="${entry.taskSummary}" default="Chưa có báo cáo task được lưu"/></pre></dd>
                                <dt>Sức khỏe, tinh thần</dt><dd><c:out value="${entry.health}" default="Chưa có ghi nhận"/> <c:out value="${entry.mental}"/></dd>
                                <dt>Hoạt động khác</dt><dd><c:out value="${entry.other}" default="Chưa có ghi nhận"/></dd>
                                <dt>Sự cố</dt><dd><c:out value="${entry.incidents}" default="Không ghi nhận sự cố"/></dd>
                                <dt>Ghi chú</dt><dd><c:out value="${entry.staffNotes}" default="Không có ghi chú"/></dd>
                            </dl>
                            <c:if test="${role == 'FAMILY'}"><a class="button button-outline button-compact" href="${root}/diary/${entry.id}">Xem nhật ký và góp ý</a></c:if>
                        </article>
                    </c:forEach>
                </section>
            </c:if>
        </c:when>
    </c:choose>
    <c:if test="${role == 'STAFF' and careView == 'diaries'}">
        <section class="workflow-card workflow-action">
            <h2>Nhật ký theo ngày</h2>
            <p>Hoạt động, thời gian và kết quả của cả ngày được lấy từ các công việc đã phân công. Staff bổ sung ghi chú nếu cần rồi gửi Manager khi không còn hoạt động chờ báo cáo.</p>
            <c:if test="${empty dailyDiaries}"><p>Không có nhật ký ngày nào cần gửi hoặc bổ sung.</p></c:if>
            <c:forEach items="${dailyDiaries}" var="entry">
                <article class="workflow-card">
                    <h3><c:out value="${entry.elderly}"/> · <fmt:formatDate value="${entry.diaryDate}" pattern="EEEE, dd/MM/yyyy"/></h3>
                    <p><c:out value="${diaryLabels[entry.status]}" default="${entry.status}"/> · Hạn nộp <fmt:formatDate value="${entry.diaryDeadline}" pattern="HH:mm dd/MM/yyyy"/></p>
                    <c:if test="${entry.late}"><p class="notice">Đã quá hạn. Vui lòng gửi sớm để Manager tiếp nhận.</p></c:if>
                    <c:if test="${not empty entry.reviewNotes}"><p class="notice">Yêu cầu Manager: <c:out value="${entry.reviewNotes}"/></p></c:if>
                    <a class="button" href="${root}/diary/${entry.id}">${entry.status == 'REVISION_REQUIRED' ? 'Bổ sung nhật ký' : entry.status == 'PENDING_REVIEW' ? 'Xem nhật ký đã gửi' : 'Mở nhật ký'}</a>
                </article>
            </c:forEach>
        </section>
    </c:if>
    <c:if test="${taskPage}">
            <c:set var="taskStates" value="${{'PENDING':'Chờ thực hiện','IN_PROGRESS':'Đang thực hiện','COMPLETED':'Đã hoàn thành','NOT_COMPLETED':'Chưa hoàn thành','DEFERRED':'Đề nghị chuyển ca','CANCELLED':'Cư dân từ chối / hủy'}}"/>
            <c:set var="taskStatus" value="${not empty taskStates[param.taskStatus] ? param.taskStatus : ''}"/>
        <%@ include file="care-timetable.jspf" %>
        <section class="workflow-card workflow-action assignment-task-list" id="care-tasks">
            <header class="assignment-task-heading">
                <h2>Công việc đã phân công <span class="workflow-status">${fn:length(tasks)}</span></h2>
                <a class="quiet-link" href="#daily-timetable">Xem thời khóa biểu ↑</a>
            </header>
            <c:if test="${param.updated == 'assign'}"><p class="notice" role="status">Đã lưu phân công.</p></c:if>
            <c:if test="${param.updated == 'editTask'}"><p class="notice" role="status">Đã cập nhật công việc.</p></c:if>
            <c:if test="${param.updated == 'cancelTask'}"><p class="notice" role="status">Đã hủy công việc.</p></c:if>
            <c:set var="taskCount" value="${0}"/>
            <c:if test="${not empty tasks}">
                <form class="assignment-task-filter" method="get" action="#care-tasks">
                    <label>Trạng thái công việc<select name="taskStatus">
                        <option value="">Tất cả</option>
                        <c:forEach items="${taskStates}" var="state">
                            <option value="${state.key}" ${taskStatus == state.key ? 'selected' : ''}><c:out value="${state.value}"/></option>
                        </c:forEach>
                    </select></label>
                    <button class="button button-outline" type="submit">Áp dụng</button><c:if test="${not empty taskStatus}"><a class="quiet-link" href="${root}/plan/${plan.id}/tasks#care-tasks">Xóa bộ lọc</a></c:if>
                </form>
            </c:if>
            <c:forEach items="${tasks}" var="task">
                <c:if test="${empty taskStatus or task.status == taskStatus}">
                <c:set var="taskCount" value="${taskCount + 1}"/>
                <article class="assignment-task-card" id="task-${task.id}">
                    <header class="assignment-task-heading">
                        <div>
                            <small>Công việc #${task.id} · <c:out value="${categoryLabels[task.category]}" default="Chưa phân nhóm"/></small>
                            <h3><c:out value="${task.title}"/></h3>
                        </div>
                        <span class="workflow-status" data-task-status="<c:out value='${task.status}'/>"><c:out value="${taskStates[task.status]}" default="${task.status}"/></span>
                    </header>
                    <dl class="assignment-task-facts">
                        <div><dt>Nhân viên phụ trách</dt><dd><c:out value="${task.staff}"/></dd><dd class="assignment-task-secondary">${task.type == 'NURSING' ? 'Điều dưỡng' : 'Sinh hoạt'}</dd></div>
                        <div><dt>Lịch thực hiện</dt><dd><fmt:formatDate value="${task.scheduled}" pattern="HH:mm · dd/MM/yyyy"/></dd><dd class="assignment-task-secondary"><c:out value="${states[task.shift]}" default="${task.shift}"/> · ${task.shiftStart}–${task.shiftEnd}</dd></div>
                        <div><dt>Khu vực</dt><dd><c:out value="${task.location}" default="Chưa xác định"/></dd></div>
                        <div><dt>Người xếp ca</dt><dd><c:out value="${task.assignedBy}" default="Chưa ghi nhận"/></dd></div>
                    </dl>
                    <section class="assignment-task-instructions">
                        <h4>Hướng dẫn thực hiện</h4>
                        <p><c:out value="${empty task.description ? 'Chưa có hướng dẫn bổ sung.' : task.description}"/></p>
                    </section>
                    <c:if test="${not empty task.reportedAt}">
                        <section class="assignment-task-instructions">
                            <h4>Báo cáo thực hiện</h4>
                            <small>Gửi lúc <fmt:formatDate value="${task.reportedAt}" pattern="HH:mm · dd/MM/yyyy"/></small>
                            <c:if test="${not empty task.notes}"><p><c:out value="${task.notes}"/></p></c:if>
                        </section>
                    </c:if>
                    <c:if test="${role == 'MANAGER' and plan.status == 'ACTIVE' and task.status == 'PENDING'}">
                        <details class="assignment-task-action" ${param.action == 'editTask' and param.task == task.id and not empty error ? 'open' : ''}>
                            <summary>Chỉnh sửa công việc</summary>
                            <form class="workflow-action-form" method="post">
                                <input type="hidden" name="csrf" value="${csrf}">
                                <input type="hidden" name="task" value="${task.id}">
                                <label>Tên công việc<input name="taskTitle" maxlength="150" required
                                     value="<c:out value='${param.action == "editTask" and param.task == task.id and not empty error ? param.taskTitle : task.title}'/>"></label>
                                <label>Hướng dẫn<textarea name="taskDescription" maxlength="4000" rows="3"><c:out value="${param.action == 'editTask' and param.task == task.id and not empty error ? param.taskDescription : task.description}"/></textarea></label>
                                <button class="button" name="action" value="editTask">Lưu thay đổi</button>
                            </form>
                        </details>
                        <details class="assignment-task-action" ${param.action == 'cancelTask' and param.task == task.id and not empty error ? 'open' : ''}>
                            <summary>Hủy công việc</summary>
                            <form class="workflow-action-form" method="post">
                                <input type="hidden" name="csrf" value="${csrf}">
                                <input type="hidden" name="task" value="${task.id}">
                                <label><input type="checkbox" name="agreed" value="yes" required> Xác nhận hủy công việc này</label>
                                <button class="button button-outline" name="action" value="cancelTask">Xác nhận hủy</button>
                            </form>
                        </details>
                    </c:if>
                </article>
                </c:if>
            </c:forEach>
            <c:if test="${taskCount == 0}"><p>${empty tasks ? 'Chưa có công việc được giao.' : 'Không có công việc ở trạng thái đã chọn.'}</p></c:if>
        </section>
    </c:if>
    <c:if test="${role == 'STAFF' and careView == 'tasks'}">
        <%@ include file="care-staff-week.jspf" %>
    </c:if>
    <%@ include file="pagination.jspf" %>
</main>
<c:if test="${role == 'MANAGER'}">
    <script defer src="${pageContext.request.contextPath}/assets/js/care-draft-timetable.js?v=2"></script>
</c:if>
</body>
</html>
