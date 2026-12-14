<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" session="false" %>
<%@ page import="com.eldercare.service.CareService, com.eldercare.service.ExamService, com.eldercare.service.MedicationService" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fmt" uri="jakarta.tags.fmt" %>
<%@ taglib prefix="fn" uri="jakarta.tags.functions" %>
<fmt:setLocale value="vi_VN"/>
<fmt:setTimeZone value="Asia/Ho_Chi_Minh"/>
<c:set var="root" value="${pageContext.request.contextPath}/care"/>
<c:set var="states" value="${{'Morning':'Ca sáng', 'Afternoon':'Ca chiều', 'Night':'Ca đêm'}}"/>
<c:choose>
    <c:when test="${not empty dailyDiary}"><c:set var="pageTitle" value="Nhật ký cư dân"/></c:when>
    <c:when test="${not empty exam}"><c:set var="pageTitle" value="Lịch khám và khuyến nghị"/></c:when>
    <c:when test="${taskPage}"><c:set var="pageTitle" value="Phân công theo kế hoạch"/></c:when>
    <c:when test="${not empty plan}"><c:set var="pageTitle" value="Kế hoạch chăm sóc"/></c:when>
    <c:when test="${not empty resident}"><c:set var="pageTitle" value="Hồ sơ cư dân và lập kế hoạch"/></c:when>
    <c:when test="${role == 'MANAGER' and careView == 'overview'}"><c:set var="pageTitle" value="Tổng quan chăm sóc"/></c:when>
    <c:when test="${role == 'MANAGER' and careView == 'residents'}"><c:set var="pageTitle" value="Cư dân đang lưu trú"/></c:when>
    <c:when test="${careView == 'plans'}"><c:set var="pageTitle" value="Kế hoạch chăm sóc"/></c:when>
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
<main class="shell portal">
    <div class="workflow-toolbar workflow-toolbar-compact">
        <div>
            <c:if test="${role != 'DOCTOR'}"><p class="eyebrow">${role == 'STAFF' ? 'Nhân viên chăm sóc' : role == 'MANAGER' ? 'Quản lý' : role == 'ELDERLY' ? 'Cư dân' : 'Người thân'}</p></c:if>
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
                    <span class="workflow-status">${residents.size()} cư dân đang lưu trú</span>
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
    <c:choose>
        <c:when test="${not empty dailyDiary}">
            <section class="workflow-card workflow-action">
                <h2><c:out value="${dailyDiary.elderly}"/> · ngày <fmt:formatDate value="${dailyDiary.diaryDate}" pattern="dd/MM/yyyy"/></h2>
                <p><span class="workflow-status"><c:out value="${diaryLabels[dailyDiary.status]}" default="${dailyDiary.status}"/></span></p>
                <c:if test="${not empty dailyDiary.reviewNotes}"><p class="notice"><strong>Ghi chú của quản lý:</strong> <c:out value="${dailyDiary.reviewNotes}"/></p></c:if>
                <c:choose>
                    <c:when test="${role == 'STAFF' and canSubmitDiary}">
                        <form class="workflow-action-form" method="post" action="${root}/diary/${dailyDiary.id}">
                            <input type="hidden" name="csrf" value="${csrf}">
                            <p>Ghi nhận tình hình sinh hoạt thực tế trong ngày rồi gửi Manager. Hạn nộp: <fmt:formatDate value="${diaryDeadline}" pattern="HH:mm dd/MM/yyyy"/>.</p>
                            <c:if test="${diaryLate}"><p class="notice">Đã quá hạn. Bạn vẫn có thể gửi nhật ký để Manager tiếp nhận.</p></c:if>
                            <label>Ăn uống trong ngày<textarea name="meals" rows="3" maxlength="4000" placeholder="Ví dụ: ăn sáng, trưa, tối và lượng thức ăn" required><c:out value="${not empty param.meals ? param.meals : dailyDiary.meals}"/></textarea></label>
                            <label>Vệ sinh cá nhân<textarea name="personalCare" maxlength="4000"><c:out value="${not empty param.personalCare ? param.personalCare : dailyDiary.personalCare}"/></textarea></label>
                            <label>Di chuyển<textarea name="mobility" maxlength="4000"><c:out value="${not empty param.mobility ? param.mobility : dailyDiary.mobility}"/></textarea></label>
                            <label>Tập thể dục<textarea name="exercise" maxlength="4000"><c:out value="${not empty param.exercise ? param.exercise : dailyDiary.exercise}"/></textarea></label>
                            <label>Sinh hoạt và giải trí<textarea name="recreation" maxlength="4000"><c:out value="${not empty param.recreation ? param.recreation : dailyDiary.recreation}"/></textarea></label>
                            <label>Nghỉ ngơi<textarea name="rest" maxlength="4000"><c:out value="${not empty param.rest ? param.rest : dailyDiary.rest}"/></textarea></label>
                            <label>Sử dụng thuốc<textarea name="medication" rows="3" maxlength="4000" placeholder="Đã dùng, từ chối hoặc bỏ lỡ; ghi rõ theo chỉ định" required><c:out value="${not empty param.medication ? param.medication : dailyDiary.medication}"/></textarea></label>
                            <label>Tình trạng sức khỏe<textarea name="health" maxlength="4000"><c:out value="${not empty param.health ? param.health : dailyDiary.health}"/></textarea></label>
                            <label>Tâm trạng, tinh thần<textarea name="mental" rows="3" maxlength="4000" placeholder="Ví dụ: vui vẻ, lo lắng, mệt mỏi" required><c:out value="${not empty param.mental ? param.mental : dailyDiary.mental}"/></textarea></label>
                            <label>Hoạt động khác<textarea name="other" maxlength="4000"><c:out value="${not empty param.other ? param.other : dailyDiary.other}"/></textarea></label>
                            <label>Sự cố phát sinh<textarea name="incidents" maxlength="4000"><c:out value="${not empty param.incidents ? param.incidents : dailyDiary.incidents}"/></textarea></label>
                            <label>Ghi chú của nhân viên<textarea name="staffNotes" maxlength="4000"><c:out value="${not empty param.staffNotes ? param.staffNotes : dailyDiary.staffNotes}"/></textarea></label>
                            <button class="button" name="action" value="submit">${dailyDiary.status == 'REVISION_REQUIRED' ? 'Gửi lại nhật ký cho Manager' : 'Gửi nhật ký cho Manager'}</button>
                        </form>
                    </c:when>
                    <c:otherwise>
                        <dl class="workflow-facts">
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
                        </dl>
                    </c:otherwise>
                </c:choose>
                <c:if test="${role == 'MANAGER'}">
                    <c:choose>
                        <c:when test="${dailyDiary.status == 'DRAFT'}"><p class="notice">Staff chưa hoàn thiện và gửi nhật ký lên Manager.</p></c:when>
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
                                <h3><c:out value="${familyNote.familyName}"/></h3>
                                <p class="workflow-terms"><c:out value="${familyNote.feedback}"/></p>
                                <p><c:choose><c:when test="${not empty familyNote.updatedAt}">Cập nhật <fmt:formatDate value="${familyNote.updatedAt}" pattern="dd/MM/yyyy HH:mm"/></c:when><c:otherwise>Gửi <fmt:formatDate value="${familyNote.submittedAt}" pattern="dd/MM/yyyy HH:mm"/></c:otherwise></c:choose></p>
                            </article>
                        </c:forEach>
                    </section>
                </c:if>
                <c:if test="${role == 'FAMILY' and canCommentDiary}">
                    <section class="workflow-card workflow-action">
                        <h2>Góp ý về nhật ký</h2>
                        <c:if test="${not empty familyDiaryFeedback.feedback}"><p>Góp ý trước đó đã được lưu. Bạn có thể cập nhật bên dưới.</p></c:if>
                        <form class="workflow-action-form" method="post" action="${root}/diary/${dailyDiary.id}">
                            <input type="hidden" name="csrf" value="${csrf}">
                            <label>Ý kiến của người thân<textarea name="feedback" rows="4" maxlength="4000" required><c:out value="${not empty param.feedback ? param.feedback : familyDiaryFeedback.feedback}"/></textarea></label>
                            <button class="button" name="action" value="feedback">${empty familyDiaryFeedback.feedback ? 'Gửi góp ý cho trung tâm' : 'Cập nhật góp ý'}</button>
                        </form>
                    </section>
                </c:if>
            </section>
        </c:when>
        <c:when test="${not empty exam}">
            <section class="workflow-card workflow-action">
                <h2><c:out value="${exam.elderly}"/></h2>
                <p>${ExamService.TYPES[exam.type]} · Lịch hẹn <fmt:formatDate value="${exam.scheduled}" pattern="dd/MM/yyyy HH:mm"/>
                    <c:if test="${exam.status == 'COMPLETED'}"> · <span class="workflow-status">Đã khám</span></c:if>
                    <c:if test="${exam.status == 'SCHEDULED' and not empty exam.started}"> · <span class="workflow-status status-warn">Đang khám từ <fmt:formatDate value="${exam.started}" pattern="HH:mm"/></span></c:if></p>
                <dl class="workflow-facts">
                    <dt>Tuổi</dt><dd>${exam.age} tuổi · <c:out value="${exam.gender}"/></dd>
                    <dt>Tiền sử bệnh</dt><dd style="white-space:pre-line;"><c:out value="${exam.history}" default="—"/></dd>
                    <dt>Dị ứng</dt><dd><c:out value="${exam.allergies}" default="—"/></dd>
                    <c:if test="${not empty exam.medicalDoc and not empty exam.admissionId}">
                        <dt>Hồ sơ bệnh án gốc</dt><dd><a class="button button-outline button-small" href="${pageContext.request.contextPath}/admissions/${exam.admissionId}/medical" target="_blank" rel="noopener">Xem Giấy khám / Bệnh án (PDF/Ảnh)</a></dd>
                    </c:if>
                </dl>
            </section>
            <section class="workflow-card workflow-action">
                <h2>Chỉ số sức khỏe ${CareService.READINGS_BEFORE_EXAM_HOURS} giờ trước giờ khám</h2>
                <c:choose>
                    <c:when test="${empty readings}">
                        <p class="notice">Chưa có chỉ số nào trong ${CareService.READINGS_BEFORE_EXAM_HOURS} giờ trước giờ khám.</p>
                        <c:if test="${not empty baselineReadings}">
                            <p style="margin-top:.6rem; font-weight:600;">Chỉ số sức khỏe đã ghi nhận gần nhất (bao gồm chỉ số lúc nhập hồ sơ):</p>
                            <div class="workflow-table-wrap"><table class="workflow-table">
                                <thead><tr><th scope="col">Thời điểm</th><th scope="col">Nhịp tim (lần/phút)</th><th scope="col">Huyết áp (mmHg)</th><th scope="col">SpO2 (%)</th><th scope="col">Nhiệt độ (°C)</th><th scope="col">Đường huyết (mg/dL)</th></tr></thead>
                                <tbody><c:forEach items="${baselineReadings}" var="reading"><tr>
                                    <th scope="row"><fmt:formatDate value="${reading.measured}" pattern="dd/MM/yyyy HH:mm"/></th>
                                    <td class="${reading.flags.heart ? 'reading-alert' : ''}"><c:out value="${reading.heart}" default="-"/></td>
                                    <td class="${reading.flags.systolic or reading.flags.diastolic ? 'reading-alert' : ''}"><c:out value="${reading.systolic}" default="-"/> / <c:out value="${reading.diastolic}" default="-"/></td>
                                    <td class="${reading.flags.spo ? 'reading-alert' : ''}"><c:out value="${reading.spo}" default="-"/></td>
                                    <td class="${reading.flags.temperature ? 'reading-alert' : ''}"><c:out value="${reading.temperature}" default="-"/></td>
                                    <td class="${reading.flags.glucose ? 'reading-alert' : ''}"><c:out value="${reading.glucose}" default="-"/></td>
                                </tr></c:forEach></tbody>
                            </table></div>
                        </c:if>
                    </c:when>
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
                <%-- Folded to keep the exam page short: the summary line is usually enough. --%>
                <details class="workflow-card workflow-action fold-card">
                    <summary><h2>Lần khám trước</h2>
                        <span><fmt:formatDate value="${previous.examined}" pattern="dd/MM/yyyy"/> · <c:out value="${previous.findings}" default="—"/></span>
                        <span class="fold-more">Xem chi tiết</span></summary>
                    <dl class="workflow-facts">
                        <dt>Ngày khám</dt><dd><fmt:formatDate value="${previous.examined}" pattern="dd/MM/yyyy HH:mm"/> · ${ExamService.TYPES[previous.type]} · <c:out value="${previous.doctor}" default="—"/></dd>
                        <dt>Chẩn đoán</dt><dd><c:out value="${previous.findings}" default="—"/></dd>
                        <dt>Khuyến nghị</dt><dd><c:out value="${previous.recommendation}" default="—"/></dd>
                    </dl>
                </details>
            </c:if>
            <c:choose>
                <%-- Starting marks the doctor as examining, so nurses and managers calling an urgent exam can see it. --%>
                <c:when test="${exam.status == 'SCHEDULED' and empty exam.started}">
                    <form method="post" class="workflow-card workflow-action">
                        <h2>Bắt đầu khám</h2>
                        <p>Bấm khi người cao tuổi đã vào khám. Quản lý và điều dưỡng sẽ thấy bạn đang khám, sau đó bạn ghi kết quả ngay tại đây.</p>
                        <input type="hidden" name="csrf" value="${csrf}">
                        <button class="button" name="action" value="start">Bắt đầu khám</button>
                    </form>
                </c:when>
                <c:when test="${exam.status == 'SCHEDULED'}">
                    <form method="post" class="workflow-card workflow-action workflow-action-form">
                        <h2>Kết quả khám</h2>
                        <input type="hidden" name="csrf" value="${csrf}">
                        <%-- Two groups in exam order: what was found, then what to do. Required fields carry a red *. --%>
                        <fieldset class="exam-group">
                            <legend>Đánh giá</legend>
                            <div class="workflow-fields">
                                <%-- An urgent exam or follow-up starts with its reason as the symptoms. --%>
                                <label><span>Triệu chứng <span class="field-note">Không bắt buộc</span></span>
                                    <textarea name="symptoms" rows="3" maxlength="4000" class="auto-grow" placeholder="Ví dụ: khó thở khi gắng sức, phù nhẹ hai chân"><c:out value="${pageContext.request.method == 'POST' ? param.symptoms : exam.symptoms}"/></textarea></label>
                                <label><span>Chẩn đoán <span class="field-req" aria-hidden="true">*</span></span>
                                    <textarea name="findings" rows="3" maxlength="4000" class="auto-grow" required placeholder="Ví dụ: suy tim độ II"><c:out value="${param.findings}"/></textarea></label>
                            </div>
                        </fieldset>
                        <fieldset class="exam-group">
                            <legend>Kế hoạch</legend>
                            <div class="workflow-fields">
                                <label><span>Hướng điều trị <span class="field-note">Không bắt buộc</span></span>
                                    <textarea name="treatment" rows="3" maxlength="4000" class="auto-grow" placeholder="Ví dụ: tiếp tục lợi tiểu, tái khám sau 1 tuần"><c:out value="${param.treatment}"/></textarea></label>
                                <label><span>Khuyến nghị chăm sóc <span class="field-req" aria-hidden="true">*</span></span>
                                    <textarea name="recommendation" rows="3" maxlength="6000" class="auto-grow" required aria-describedby="recommendation-hint" placeholder="Ví dụ: ăn nhạt dưới 5g muối/ngày, đo huyết áp 2 lần/ngày"><c:out value="${param.recommendation}"/></textarea>
                                    <small id="recommendation-hint">Gia đình và hộ lý sẽ nhận nội dung này, hãy viết dễ hiểu.</small></label>
                            </div>
                        </fieldset>
                        <script>
                            // Boxes start at 3 lines and grow with the text instead of showing large empty areas.
                            document.querySelectorAll('textarea.auto-grow').forEach(function (box) {
                                var fit = function () { box.style.height = 'auto'; box.style.height = box.scrollHeight + 2 + 'px'; };
                                box.addEventListener('input', fit);
                                fit();
                            });
                        </script>
                        <%@ include file="care-prescription.jspf" %>
                        <%-- Optional, so folded; it reopens when the doctor already filled it in and the form came back with an error. --%>
                        <details class="med-section fold" ${not empty param.followUpDate or not empty param.followUpTime or not empty param.followUpReason ? 'open' : ''}>
                            <summary>Hẹn tái khám <span class="fold-note">Không bắt buộc</span></summary>
                            <p class="med-intro">Lịch tái khám là của bạn; quản lý, điều dưỡng và gia đình sẽ được báo.</p>
                            <div class="workflow-fields">
                            <c:set var="slotName" value="followUp"/><c:set var="slotWhat" value="tái khám"/><c:set var="slotRequired" value="${false}"/>
                            <c:set var="slotDate" value="${param.followUpDate}"/><c:set var="slotTime" value="${param.followUpTime}"/>
                            <%@ include file="exam-time.jspf" %>
                            <label>Lý do tái khám<input name="followUpReason" maxlength="500" placeholder="Ví dụ: kiểm tra lại huyết áp sau 1 tuần dùng thuốc" value="<c:out value='${param.followUpReason}'/>"></label>
                            </div>
                        </details>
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
            <section class="workflow-card workflow-action">
                <h2><c:out value="${plan.title}"/></h2>
                <dl class="workflow-facts">
                    <dt>Cư dân</dt><dd><c:out value="${plan.elderly}"/></dd>
                    <dt>Kế hoạch</dt><dd>#${plan.id} · <c:out value="${labels[plan.status]}" default="${plan.status}"/></dd>
                    <dt>Kỳ áp dụng</dt><dd><c:out value="${plan.starts}"/> → <c:out value="${plan.ends}" default="—"/></dd>
                </dl>
            </section>
            <c:if test="${param.updated == 'assign'}"><p class="notice" role="status">Đã lưu phân công.</p></c:if>
            <c:if test="${param.updated == 'editTask'}"><p class="notice" role="status">Đã cập nhật công việc.</p></c:if>
            <c:if test="${param.updated == 'cancelTask'}"><p class="notice" role="status">Đã hủy công việc.</p></c:if>
            <c:if test="${plan.status == 'CONFIRMED' or plan.status == 'ACTIVE'}">
                <section class="workflow-card workflow-action">
                        <h2>Phân công theo ca</h2>
                        <p>Công việc sinh hoạt giao cho Nhân viên chăm sóc. Công việc điều dưỡng hoặc sử dụng thuốc chỉ giao cho Điều dưỡng theo chỉ định của Bác sĩ.</p>
                        <c:choose>
                            <c:when test="${empty employees}"><p class="notice">Chưa có Nhân viên chăm sóc hoặc Điều dưỡng đang hoạt động.</p></c:when>
                            <c:otherwise>
                                <form class="workflow-action-form" method="post">
                                    <input type="hidden" name="csrf" value="${csrf}">
                                    <div class="workflow-fields">
                                        <label>Tên công việc<input name="title" maxlength="150" value="<c:out value='${param.title}'/>" required></label>
                                        <label>Loại công việc<select name="type">
                                            <option value="DAILY_CARE" ${param.type == 'DAILY_CARE' ? 'selected' : ''}>Sinh hoạt</option>
                                            <option value="NURSING" ${param.type == 'NURSING' ? 'selected' : ''}>Điều dưỡng</option>
                                        </select></label>
                                        <label>Nhóm chăm sóc<select name="category" required>
                                            <c:forEach items="${categoryOptions}" var="category"><option value="${category}" ${param.category == category ? 'selected' : ''}><c:out value="${categoryLabels[category]}"/></option></c:forEach>
                                        </select></label>
                                        <label>Nhân viên<select name="employee" required>
                                            <option value="">Chọn nhân viên</option>
                                            <c:forEach items="${employees}" var="staff"><option value="${staff.id}" ${param.employee == staff.id.toString() ? 'selected' : ''}><c:out value="${staff.name}"/> · ${staff.position == 'Nurse' ? 'Điều dưỡng' : 'Chăm sóc'}</option></c:forEach>
                                        </select></label>
                                        <label>Ngày giờ thực hiện<input name="at" type="datetime-local" value="<c:out value='${param.at}'/>" required></label>
                                        <label>Ca làm việc<select name="shift" required>
                                            <c:forEach items="${CareService.SHIFT_STARTS}" var="shift">
                                                <option value="${shift.key}" ${param.shift == shift.key ? 'selected' : ''}>${states[shift.key]} (${shift.value}–${shift.value.plusHours(CareService.SHIFT_HOURS)})</option>
                                            </c:forEach>
                                        </select></label>
                                        <label class="workflow-wide">Yêu cầu chăm sóc / chỉ định của Bác sĩ<textarea name="description" maxlength="4000"><c:out value="${param.description}"/></textarea></label>
                                    </div>
                                    <button class="button" name="action" value="assign">Lưu phân công</button>
                                </form>
                            </c:otherwise>
                        </c:choose>
                    </section>
            </c:if>
        </c:when>
        <c:when test="${not empty resident or not empty plan}">
            <c:if test="${param.updated == 'deleteDraft'}"><p class="notice" role="status">Đã xóa bản nháp.</p></c:if>
            <c:if test="${param.updated == 'editDraft'}"><p class="notice" role="status">Đã cập nhật bản nháp.</p></c:if>
            <c:if test="${param.updated == 'copyDraft'}"><p class="notice" role="status">Đã sao chép nội dung sang bản nháp mới.</p></c:if>
            <c:if test="${not empty plan}">
                <section class="workflow-card workflow-action">
                    <h2><c:out value="${plan.title}"/> · <c:out value="${plan.elderly}"/></h2>
                    <p><span class="workflow-status"><c:out value="${labels[plan.status]}" default="${plan.status}"/></span></p>
                    <p>Thời gian <c:if test="${not empty plan.starts}"><fmt:parseDate parseLocale="en" value="${plan.starts}" pattern="yyyy-MM-dd" var="planStartDate" type="date"/><fmt:formatDate value="${planStartDate}" pattern="dd/MM/yyyy"/></c:if> → <c:if test="${not empty plan.ends}"><fmt:parseDate parseLocale="en" value="${plan.ends}" pattern="yyyy-MM-dd" var="planEndDate" type="date"/><fmt:formatDate value="${planEndDate}" pattern="dd/MM/yyyy"/></c:if></p>
                    <dl class="workflow-facts">
                        <dt>Mã kế hoạch</dt><dd>#${plan.id}</dd>
                        <dt>Người lập</dt><dd><c:out value="${plan.author}" default="—"/></dd>
                        <c:if test="${not empty plan.confirmer}">
                            <dt>Người xác nhận</dt><dd><c:out value="${plan.confirmer}"/></dd>
                            <dt>Xác nhận lúc</dt><dd><fmt:formatDate value="${plan.confirmedAt}" pattern="dd/MM/yyyy HH:mm"/></dd>
                        </c:if>
                    </dl>
                    <p class="workflow-terms"><c:out value="${plan.description}"/></p>
                    <c:if test="${not empty plan.feedback}"><p class="notice"><strong>Phản hồi người thân</strong><br><c:out value="${plan.feedback}"/></p></c:if>
                    <c:if test="${not empty plan.previousId}"><a href="${root}/plan/${plan.previousId}">Xem phiên bản trước</a></c:if>
                    <a class="quiet-link" href="${root}/plan/${plan.id}/history">Lịch sử phiên bản kế hoạch</a>
                </section>
            </c:if>
            <c:if test="${role == 'MANAGER'}">
                <details class="workflow-card workflow-action" ${empty plan ? 'open' : ''}>
                    <summary>Hồ sơ cư dân và khuyến nghị đã ghi nhận</summary>
                    <dl class="workflow-facts">
                        <dt>Cư dân</dt><dd><c:out value="${resident.name}"/></dd>
                        <dt>Khu vực</dt><dd><c:out value="${resident.building}"/> · Tầng ${resident.floor}</dd>
                        <dt>Nhu cầu chăm sóc</dt><dd><c:out value="${resident.needs}" default="—"/></dd>
                        <dt>Tiền sử bệnh</dt><dd style="white-space:pre-line;"><c:out value="${resident.history}" default="—"/></dd>
                        <dt>Dị ứng</dt><dd><c:out value="${resident.allergies}" default="—"/></dd>
                        <c:if test="${not empty resident.medicalDoc and not empty resident.admission}">
                            <dt>Hồ sơ bệnh án gốc</dt><dd><a class="button button-outline button-small" href="${pageContext.request.contextPath}/admissions/${resident.admission}/medical" target="_blank" rel="noopener">Xem Giấy khám / Bệnh án (PDF/Ảnh)</a></dd>
                        </c:if>
                        <dt>Dịch vụ</dt><dd><c:forEach items="${services}" var="service" varStatus="loop"><c:out value="${service.label}"/>${loop.last ? '' : ', '}</c:forEach></dd>
                        <dt>Khuyến nghị bác sĩ</dt><dd><c:out value="${recommendation.recommendation}" default="Chưa có khuyến nghị đã lưu."/></dd>
                        <dt>Kết quả khám</dt><dd><c:out value="${recommendation.findings}" default="—"/></dd>
                    </dl>
                    <%@ include file="care-health.jspf" %>
                </details>
            </c:if>
            <c:if test="${role == 'MANAGER' and plan.status == 'DRAFT'}">
                <details class="workflow-card workflow-action" ${param.action == 'editDraft' and not empty error ? 'open' : ''}>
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
                <c:when test="${role == 'MANAGER' and empty plan and not empty recommendation}">
                    <form class="workflow-card workflow-action" method="post">
                        <h2>Tạo bản nháp</h2><input type="hidden" name="csrf" value="${csrf}">
                        <label>Tên kế hoạch<input name="title" maxlength="150" value="<c:out value='${param.title}'/>" required></label>
                        <div class="workflow-fields">
                            <label>Bắt đầu<input name="starts" type="date" min="${today}" max="${resident.stayEnds}" value="<c:out value='${param.starts}'/>" required></label>
                            <label>Kết thúc<input name="ends" type="date" min="${today}" max="${resident.stayEnds}" value="<c:out value='${param.ends}'/>" required></label>
                        </div>
                        <label>Hoạt động chăm sóc dự kiến<textarea name="description" rows="6" maxlength="6000" required><c:out value="${param.description}"/></textarea></label>
                        <button class="button" type="submit">Lưu bản nháp</button>
                    </form>
                </c:when>
                <c:when test="${role == 'MANAGER' and empty plan}"><p class="notice">Bác sĩ cần lưu khuyến nghị trước khi Quản lý lập kế hoạch.</p></c:when>
                <c:when test="${role == 'MANAGER' and (plan.status == 'DRAFT' or plan.status == 'FAMILY_ACCEPTED')}">
                    <form class="workflow-card workflow-action" method="post">
                        <input type="hidden" name="csrf" value="${csrf}">
                        <button class="button" name="action" value="${plan.status == 'DRAFT' ? 'send' : 'confirm'}">${plan.status == 'DRAFT' ? 'Gửi kế hoạch cho người thân' : 'Xác nhận kế hoạch cuối cùng'}</button>
                    </form>
                </c:when>
                <c:when test="${role == 'FAMILY' and plan.status == 'WAITING_FEEDBACK'}">
                    <form class="workflow-card workflow-action" method="post">
                        <h2>Phản hồi kế hoạch</h2><input type="hidden" name="csrf" value="${csrf}">
                        <label>Góp ý về sinh hoạt và chăm sóc<textarea name="feedback" maxlength="4000"><c:out value="${param.feedback}"/></textarea></label>
                        <div class="actions">
                            <button class="button" name="action" value="feedback">Gửi góp ý</button>
                            <button class="button button-outline" name="action" value="accept">Không có thêm góp ý</button>
                        </div>
                    </form>
                </c:when>
                <c:when test="${role == 'MANAGER' and plan.status == 'REVISION_REQUIRED'}">
                    <form class="workflow-card workflow-action" method="post">
                        <h2>Chỉnh sửa theo phản hồi</h2><input type="hidden" name="csrf" value="${csrf}">
                        <label>Tên kế hoạch<input name="title" maxlength="150" value="<c:out value='${empty param.title ? plan.title : param.title}'/>" required></label>
                        <label>Nội dung bản sửa<textarea name="description" rows="6" maxlength="6000" required><c:out value="${empty param.description ? plan.description : param.description}"/></textarea></label>
                        <button class="button" name="action" value="revise">Lưu phiên bản mới và gửi lại</button>
                    </form>
                </c:when>
                <c:when test="${role == 'MANAGER' and (plan.status == 'CONFIRMED' or plan.status == 'ACTIVE' or not empty tasks)}">
                    <p><a class="button" href="${root}/plan/${plan.id}/tasks">Mở phân công kế hoạch</a></p>
                </c:when>
            </c:choose>
        </c:when>
        <c:when test="${role == 'DOCTOR'}">
            <section class="workflow-card workflow-action">
                <div class="care-card-head">
                    <h2>Chờ khám (${pending.size()})</h2>
                    <%@ include file="name-search.jspf" %>
                </div>
                <c:choose>
                    <c:when test="${empty pending}"><p>Không có lịch khám nào đang chờ bạn.</p></c:when>
                    <c:otherwise>
                        <div class="workflow-table-wrap"><table class="workflow-table">
                            <thead><tr><th scope="col">Giờ hẹn</th><th scope="col">Người cao tuổi</th><th scope="col">Phòng</th>
                                <th scope="col">Loại khám</th><th scope="col">Chỉ số ${CareService.READINGS_BEFORE_EXAM_HOURS} giờ</th><th scope="col">Thao tác</th></tr></thead>
                            <tbody><c:forEach items="${pending}" var="item"><tr data-name="<c:out value='${item.elderly}'/>">
                                <th scope="row"><fmt:formatDate value="${item.scheduled}" pattern="dd/MM HH:mm"/>
                                    <c:if test="${item.today}"> <span class="workflow-status">Hôm nay</span></c:if>
                                    <c:if test="${not empty item.started}"> <span class="workflow-status status-warn">Đang khám</span></c:if></th>
                                <td><c:out value="${item.elderly}"/></td>
                                <td><c:out value="${item.room}" default="—"/></td>
                                <td><span class="${item.type == 'ADDITIONAL' ? 'workflow-status status-alert' : ''}">${ExamService.TYPES[item.type]}</span>
                                    <c:if test="${not empty item.reason}"><br><small><c:out value="${item.reason}"/></small></c:if></td>
                                <td><c:choose>
                                    <c:when test="${item.abnormal > 0}"><span class="workflow-status status-alert">${item.abnormal} chỉ số bất thường</span></c:when>
                                    <c:when test="${item.readings == 0}">Chưa có chỉ số</c:when>
                                    <c:otherwise>Bình thường</c:otherwise>
                                </c:choose></td>
                                <td><a class="button" href="${root}/exam/${item.id}">${empty item.started ? 'Khám' : 'Tiếp tục'}</a></td>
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
                            <tbody><c:forEach items="${done}" var="item"><tr data-name="<c:out value='${item.elderly}'/>">
                                <th scope="row"><fmt:formatDate value="${empty item.examined ? item.scheduled : item.examined}" pattern="dd/MM/yyyy"/></th>
                                <td><c:out value="${item.elderly}"/></td>
                                <td>${ExamService.TYPES[item.type]}</td>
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
                    <a class="care-dashboard-card" href="${root}?view=residents"><span>Cư dân đang lưu trú</span><strong>${fn:length(residents)}</strong><small>Xem hồ sơ và lập kế hoạch</small></a>
                    <a class="care-dashboard-card" href="${root}?view=plans"><span>Kế hoạch chăm sóc</span><strong>${fn:length(plans)}</strong><small>Theo dõi kế hoạch và phân công</small></a>
                    <a class="care-dashboard-card" href="${root}?view=tasks"><span>Công việc đã phân công</span><strong>${fn:length(managerTasks)}</strong><small>Xem người phụ trách và mọi trạng thái</small></a>
                    <a class="care-dashboard-card" href="${root}?view=diaries"><span>Nhật ký cư dân</span><strong>${fn:length(dailyDiaries)}</strong><small>Kiểm tra, phê duyệt và công bố</small></a>
                </section>
            </c:if>
            <c:if test="${role == 'MANAGER' and careView == 'residents'}">
                <section class="workflow-card workflow-action">
                    <div class="care-card-head">
                        <h2>Cư dân đang lưu trú</h2>
                        <c:if test="${not empty residents}">
                            <input type="search" class="care-filter" placeholder="Tìm theo tên hoặc phòng..." aria-label="Tìm cư dân">
                        </c:if>
                    </div>
                    <c:choose>
                        <c:when test="${empty residents}">
                            <div class="care-empty">
                                <p>Chưa có cư dân đang lưu trú.</p>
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
            <c:if test="${(role == 'MANAGER' or role == 'FAMILY') and careView == 'plans'}">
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
                            <option value="PENDING" ${taskFilterStatus == 'PENDING' ? 'selected' : ''}>Chưa thực hiện</option>
                            <option value="IN_PROGRESS" ${taskFilterStatus == 'IN_PROGRESS' ? 'selected' : ''}>Đang thực hiện</option>
                            <option value="COMPLETED" ${taskFilterStatus == 'COMPLETED' ? 'selected' : ''}>Đã hoàn thành</option>
                            <option value="NOT_COMPLETED" ${taskFilterStatus == 'NOT_COMPLETED' ? 'selected' : ''}>Chưa hoàn thành</option>
                            <option value="CANCELLED" ${taskFilterStatus == 'CANCELLED' ? 'selected' : ''}>Đã hủy</option>
                        </select></label>
                        <div class="workflow-task-filter-actions"><button class="button button-outline button-compact" type="submit">Lọc công việc</button>
                            <c:if test="${not empty taskFilterSearch or taskFilterStatus != 'ALL'}"><a href="${root}?view=tasks">Xóa lọc</a></c:if>
                        </div>
                    </form>
                    <ul class="care-task-list">
                    <c:forEach items="${managerTasks}" var="task">
                        <li>
                            <details class="workflow-card care-task-item">
                                <summary class="care-task-summary">
                                    <span class="care-task-summary-main">
                                        <strong><c:out value="${task.elderly}"/> · <c:out value="${task.title}"/></strong>
                                        <small>Staff: <c:out value="${task.staff}" default="Chưa phân công"/>
                                            <c:if test="${not empty task.position}">· ${task.position == 'Nurse' ? 'Điều dưỡng' : 'Chăm sóc'}</c:if>
                                            · <fmt:formatDate value="${task.scheduled}" pattern="dd/MM/yyyy HH:mm"/>
                                        </small>
                                    </span>
                                    <span class="workflow-status"><c:out value="${taskLabels[task.status]}" default="${task.status}"/></span>
                                </summary>
                                <div class="care-task-content">
                                    <p>Thời gian dự kiến <fmt:formatDate value="${task.scheduled}" pattern="dd/MM/yyyy HH:mm"/>
                                        · Ca <c:out value="${states[task.shift]}" default="${task.shift}"/>
                                        <c:if test="${not empty task.location}">· <c:out value="${task.location}"/></c:if>
                                    </p>
                                    <c:if test="${not empty task.performedAt}"><p>Thời gian thực hiện <fmt:formatDate value="${task.performedAt}" pattern="dd/MM/yyyy HH:mm"/></p></c:if>
                                    <c:if test="${not empty task.result}"><p><strong>Kết quả:</strong> <c:out value="${task.result}"/></p></c:if>
                                    <c:choose>
                                        <c:when test="${task.status == 'PENDING' or task.status == 'IN_PROGRESS'}">
                                            <c:choose>
                                                <c:when test="${not empty task.reminderSentAt}"><span class="workflow-status">Đã gửi nhắc nhở Staff</span></c:when>
                                                <c:when test="${not empty task.staff}">
                                                    <form method="post" action="${root}/task/${task.id}">
                                                        <input type="hidden" name="csrf" value="${csrf}">
                                                        <button class="button button-outline button-compact" name="action" value="remind">Nhắc Staff hoàn thành</button>
                                                    </form>
                                                </c:when>
                                                <c:otherwise><p class="notice">Chưa có Staff được phân công để nhắc.</p></c:otherwise>
                                            </c:choose>
                                        </c:when>
                                        <c:when test="${task.status == 'COMPLETED'}"><span class="workflow-status">Đã hoàn thành và ghi nhận</span></c:when>
                                        <c:when test="${task.status == 'NOT_COMPLETED'}"><p class="notice">Staff đã báo cáo chưa hoàn thành. Xem kết quả ở trên.</p></c:when>
                                    </c:choose>
                                </div>
                            </details>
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
                            <span><c:out value="${item.elderly}"/> · <fmt:formatDate value="${item.diaryDate}" pattern="dd/MM/yyyy"/></span>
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
                            <h3><c:if test="${role == 'FAMILY'}"><c:out value="${entry.elderly}"/> · </c:if>Ngày <fmt:formatDate value="${entry.diaryDate}" pattern="dd/MM/yyyy"/></h3>
                            <dl class="workflow-facts">
                                <dt>Ăn uống</dt><dd><c:out value="${entry.meals}" default="Chưa có ghi nhận"/></dd>
                                <dt>Vệ sinh cá nhân</dt><dd><c:out value="${entry.personalCare}" default="Chưa có ghi nhận"/></dd>
                                <dt>Vận động</dt><dd><c:out value="${entry.mobility}" default="Chưa có ghi nhận"/> <c:out value="${entry.exercise}"/></dd>
                                <dt>Sinh hoạt, nghỉ ngơi</dt><dd><c:out value="${entry.recreation}" default="Chưa có ghi nhận"/> <c:out value="${entry.rest}"/></dd>
                                <dt>Sử dụng thuốc</dt><dd><c:out value="${entry.medication}" default="Chưa có ghi nhận"/></dd>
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
            <h2>Nhật ký hằng ngày cần hoàn thiện</h2>
            <p>Ghi nhận sinh hoạt hằng ngày và gửi nhật ký cho Manager trước hạn nộp.</p>
            <c:if test="${empty dailyDiaries}"><p>Chưa có nhật ký cần hoàn thiện.</p></c:if>
            <c:forEach items="${dailyDiaries}" var="entry">
                <article class="workflow-card">
                    <h3><c:out value="${entry.elderly}"/> · ngày <fmt:formatDate value="${entry.diaryDate}" pattern="dd/MM/yyyy"/></h3>
                    <p><c:out value="${diaryLabels[entry.status]}" default="${entry.status}"/> · Hạn nộp <fmt:formatDate value="${entry.diaryDeadline}" pattern="HH:mm dd/MM/yyyy"/></p>
                    <c:if test="${entry.late}"><p class="notice">Đã quá hạn. Vui lòng gửi sớm để Manager tiếp nhận.</p></c:if>
                    <c:if test="${not empty entry.reviewNotes}"><p class="notice">Yêu cầu Manager: <c:out value="${entry.reviewNotes}"/></p></c:if>
                    <a class="button" href="${root}/diary/${entry.id}">${entry.status == 'REVISION_REQUIRED' ? 'Bổ sung và gửi lại' : 'Viết nhật ký và gửi Manager'}</a>
                </article>
            </c:forEach>
        </section>
    </c:if>
    <c:if test="${taskPage}">
        <section class="workflow-card workflow-action" id="care-tasks">
            <h2>Phân công chăm sóc</h2>
            <c:set var="taskStates" value="${{'PENDING':'Chờ thực hiện','COMPLETED':'Đã hoàn thành','NOT_COMPLETED':'Chưa hoàn thành','CANCELLED':'Đã hủy'}}"/>
            <c:set var="taskStatus" value="${not empty taskStates[param.taskStatus] ? param.taskStatus : ''}"/>
            <c:set var="taskCount" value="${0}"/>
            <c:if test="${not empty tasks}">
                <form class="workflow-fields" method="get" action="#care-tasks">
                    <label>Trạng thái công việc<select name="taskStatus">
                        <option value="">Tất cả</option>
                        <c:forEach items="${taskStates}" var="state">
                            <option value="${state.key}" ${taskStatus == state.key ? 'selected' : ''}><c:out value="${state.value}"/></option>
                        </c:forEach>
                    </select></label>
                    <div><button class="button button-outline" type="submit">Lọc công việc</button></div>
                </form>
            </c:if>
            <c:forEach items="${tasks}" var="task">
                <c:if test="${empty taskStatus or task.status == taskStatus}">
                <c:set var="taskCount" value="${taskCount + 1}"/>
                <article class="workflow-card" id="task-${task.id}">
                    <h3><c:out value="${task.title}"/></h3>
                    <p><span class="workflow-status"><c:out value="${taskStates[task.status]}" default="${task.status}"/></span></p>
                    <dl class="workflow-facts">
                        <dt>Cư dân</dt><dd><c:out value="${task.elderly}"/></dd>
                        <dt>Loại công việc</dt><dd>${task.type == 'NURSING' ? 'Điều dưỡng' : 'Sinh hoạt'}</dd>
                        <dt>Thời điểm</dt><dd><fmt:formatDate value="${task.scheduled}" pattern="dd/MM/yyyy HH:mm"/></dd>
                        <dt>Ca làm</dt><dd><c:out value="${states[task.shift]}" default="${task.shift}"/> · ${task.shiftStart}–${task.shiftEnd}</dd>
                        <dt>Khu vực</dt><dd><c:out value="${task.location}" default="—"/></dd>
                        <dt>Nhân viên</dt><dd><c:out value="${task.staff}"/></dd>
                    </dl>
                    <p class="workflow-terms"><c:out value="${task.description}" default="Chưa có hướng dẫn bổ sung."/></p>
                    <c:if test="${role == 'MANAGER' and plan.status == 'ACTIVE' and task.status == 'PENDING'}">
                        <details ${param.action == 'editTask' and param.task == task.id and not empty error ? 'open' : ''}>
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
                        <details>
                            <summary>Hủy công việc</summary>
                            <form class="workflow-action-form" method="post">
                                <input type="hidden" name="csrf" value="${csrf}">
                                <input type="hidden" name="task" value="${task.id}">
                                <label><input type="checkbox" name="agreed" value="yes" required> Xác nhận hủy công việc này</label>
                                <button class="button button-outline" name="action" value="cancelTask">Hủy công việc</button>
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
        <section class="workflow-card workflow-action">
            <h2>Công việc được giao</h2>
            <p>Chọn một công việc để xem hướng dẫn, bắt đầu thực hiện và gửi kết quả cho Manager.</p>
            <c:if test="${empty tasks}"><p>Không có công việc phù hợp với bộ lọc hiện tại.</p></c:if>
            <form class="workflow-task-filter" method="get" action="${root}">
                <input type="hidden" name="view" value="tasks">
                <label for="staff-task-search">Tìm cư dân hoặc công việc<input id="staff-task-search" type="search" name="q" maxlength="100" value="${fn:escapeXml(taskFilterSearch)}" placeholder="Nhập từ khóa"></label>
                <label for="staff-task-status">Trạng thái<select id="staff-task-status" name="status">
                    <option value="ALL" ${taskFilterStatus == 'ALL' ? 'selected' : ''}>Tất cả trạng thái</option>
                    <option value="PENDING" ${taskFilterStatus == 'PENDING' ? 'selected' : ''}>Chưa thực hiện</option>
                    <option value="IN_PROGRESS" ${taskFilterStatus == 'IN_PROGRESS' ? 'selected' : ''}>Đang thực hiện</option>
                    <option value="COMPLETED" ${taskFilterStatus == 'COMPLETED' ? 'selected' : ''}>Đã hoàn thành</option>
                    <option value="NOT_COMPLETED" ${taskFilterStatus == 'NOT_COMPLETED' ? 'selected' : ''}>Chưa hoàn thành</option>
                    <option value="CANCELLED" ${taskFilterStatus == 'CANCELLED' ? 'selected' : ''}>Đã hủy</option>
                </select></label>
                <div class="workflow-task-filter-actions"><button class="button button-outline button-compact" type="submit">Lọc công việc</button>
                    <c:if test="${not empty taskFilterSearch or taskFilterStatus != 'ALL'}"><a href="${root}?view=tasks">Xóa lọc</a></c:if>
                </div>
            </form>
            <ul class="care-task-list">
            <c:forEach items="${tasks}" var="task">
                    <fmt:formatDate value="${task.performedAt}" pattern="yyyy-MM-dd'T'HH:mm" var="storedActualTime"/>
                    <c:set var="taskActualTime" value="${empty task.performedAt ? now : storedActualTime}"/>
                    <c:set var="taskResultValue" value="${task.result}"/>
                    <c:set var="taskNotesValue" value="${task.notes}"/>
                    <c:if test="${not empty param.taskId and param.taskId == task.id}">
                        <c:set var="taskActualTime" value="${param.actualTime}"/>
                        <c:set var="taskResultValue" value="${param.result}"/>
                        <c:set var="taskNotesValue" value="${param.notes}"/>
                    </c:if>
                <li>
                    <details class="workflow-card care-task-item" ${not empty param.taskId and param.taskId == task.id ? 'open' : ''}>
                        <summary class="care-task-summary">
                            <span class="care-task-summary-main">
                                <strong><c:out value="${task.title}"/> · <c:out value="${task.elderly}"/></strong>
                                <small><fmt:formatDate value="${task.scheduled}" pattern="dd/MM/yyyy HH:mm"/> · <c:out value="${taskTypeLabels[task.type]}" default="${task.type}"/> · <c:out value="${categoryLabels[task.category]}" default="${task.category}"/></small>
                            </span>
                            <span class="workflow-status"><c:out value="${taskLabels[task.status]}" default="${task.status}"/></span>
                        </summary>
                        <div class="care-task-content">
                            <p>Ca <c:out value="${states[task.shift]}" default="${task.shift}"/> · <c:out value="${task.location}"/> · Nhân viên: <c:out value="${task.staff}"/></p>
                            <p class="workflow-terms"><c:out value="${task.description}"/></p>
                            <c:if test="${not empty task.needs}"><p><strong>Yêu cầu chăm sóc:</strong> <c:out value="${task.needs}"/></p></c:if>
                            <c:if test="${not empty task.history or not empty task.allergies}"><p class="notice"><strong>Lưu ý sức khỏe:</strong> <c:out value="${task.history}" default="Không có tiền sử ghi nhận"/> · Dị ứng: <c:out value="${task.allergies}" default="Không có ghi nhận"/></p></c:if>
                            <c:if test="${role == 'STAFF' and task.status == 'PENDING' and not task.startable}"><p class="notice">Chưa đến giờ dự kiến. Nút bắt đầu và báo cáo sẽ hiện khi đến lịch công việc.</p></c:if>
                            <c:if test="${not empty task.result}"><p><strong>Ghi nhận:</strong> <c:out value="${task.result}"/></p></c:if>
                            <c:if test="${not empty task.notes}"><p><strong>Ghi chú báo cáo:</strong> <c:out value="${task.notes}"/></p></c:if>
                            <c:if test="${task.incident}"><p class="error">Báo cáo có đánh dấu sự cố</p></c:if>
                            <c:if test="${task.category == 'MEDICATION'}"><p class="notice">Chỉ Điều dưỡng thực hiện theo chỉ định của Bác sĩ. Nếu bỏ lỡ hoặc cư dân từ chối thuốc, ghi nhận tình trạng trong kết quả hoặc ghi chú và làm theo hướng dẫn chuyên môn; không tự ý cho uống bù hoặc tiêm bù.</p></c:if>
                            <c:if test="${role == 'STAFF' and task.startable}">
                                <form method="post" action="${root}/task/${task.id}">
                                    <input type="hidden" name="csrf" value="${csrf}">
                                    <button class="button" name="action" value="start">Bắt đầu công việc</button>
                                </form>
                            </c:if>
                            <c:if test="${role == 'STAFF' and task.reportable}">
                                <form class="workflow-action-form" method="post" action="${root}/task/${task.id}">
                                    <input type="hidden" name="csrf" value="${csrf}">
                                    <input type="hidden" name="taskId" value="${task.id}">
                                    <input type="hidden" name="action" value="report">
                                    <label>Kết quả công việc<select name="outcome" required>
                                        <option value="COMPLETED" ${task.status == 'COMPLETED' ? 'selected' : ''}>Đã hoàn thành</option>
                                        <option value="NOT_COMPLETED" ${task.status == 'NOT_COMPLETED' ? 'selected' : ''}>Chưa hoàn thành</option>
                                    </select></label>
                                    <label>Thời gian thực hiện thực tế<input type="datetime-local" name="actualTime" value="${fn:escapeXml(taskActualTime)}" required></label>
                                    <label>Kết quả thực hiện<textarea name="result" maxlength="4000"><c:out value="${taskResultValue}"/></textarea></label>
                                    <label>Ghi chú bổ sung<textarea name="notes" maxlength="1000"><c:out value="${taskNotesValue}"/></textarea></label>
                                    <label><input type="checkbox" name="incident" value="true" ${task.incident ? 'checked' : ''}>Có sự cố cần lưu ý</label>
                                    <p>Ghi nhận kết quả thực tế; nếu chưa hoàn thành, Manager sẽ thấy trạng thái và thông tin báo cáo. Báo cáo công việc được lưu độc lập với nhật ký hằng ngày.</p>
                                    <button class="button" type="submit">Gửi báo cáo công việc</button>
                                </form>
                            </c:if>
                        </div>
                    </details>
                </li>
            </c:forEach>
            </ul>
        </section>
    </c:if>
    <%@ include file="pagination.jspf" %>
</main>
</body>
</html>
