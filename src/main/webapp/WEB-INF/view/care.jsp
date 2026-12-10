<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" session="false" %>
<%@ page import="com.eldercare.service.CareService, com.eldercare.service.MedicationService" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fmt" uri="jakarta.tags.fmt" %>
<fmt:setLocale value="vi_VN"/>
<c:set var="root" value="${pageContext.request.contextPath}/care"/>
<c:set var="states" value="${{'Morning':'Ca sáng', 'Afternoon':'Ca chiều', 'Night':'Ca đêm'}}"/>
<!doctype html>
<html lang="vi">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>Kế hoạch chăm sóc | ElderCare</title>
    <%@ include file="stylesheet.jspf" %>
</head>
<body>
<%@ include file="app-header.jspf" %>
<main class="shell portal">
    <div class="workflow-toolbar workflow-toolbar-compact">
        <div>
            <p class="eyebrow">${role == 'DOCTOR' ? 'Bác sĩ' : role == 'STAFF' ? 'Nhân viên chăm sóc' : role == 'MANAGER' ? 'Quản lý' : 'Người thân'}</p>
            <h1>${role == 'DOCTOR' ? 'Lịch khám và khuyến nghị' : role == 'STAFF' ? 'Công việc được giao' : 'Kế hoạch chăm sóc'}</h1>
        </div>
        <c:if test="${not empty plan or not empty resident or not empty exam}"><a class="quiet-link" href="${root}">← Quay lại danh sách</a></c:if>
        <c:if test="${role == 'MANAGER' and empty plan and empty resident and empty exam}">
            <div class="toolbar-side">
                <p class="toolbar-summary" role="status">
                    <span class="workflow-status">${residents.size()} cư dân đang lưu trú</span>
                    <span class="workflow-status status-muted">${plans.size()} kế hoạch</span>
                </p>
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
        <c:when test="${not empty resident or not empty plan}">
            <c:if test="${param.updated == 'deleteDraft'}"><p class="notice" role="status">Đã xóa bản nháp.</p></c:if>
            <c:if test="${param.updated == 'editDraft'}"><p class="notice" role="status">Đã cập nhật bản nháp.</p></c:if>
            <c:if test="${param.updated == 'editTask'}"><p class="notice" role="status">Đã cập nhật công việc.</p></c:if>
            <c:if test="${param.updated == 'cancelTask'}"><p class="notice" role="status">Đã hủy công việc.</p></c:if>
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
                        <dt>Tiền sử bệnh</dt><dd><c:out value="${resident.history}" default="—"/></dd>
                        <dt>Dị ứng</dt><dd><c:out value="${resident.allergies}" default="—"/></dd>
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
                    <form class="workflow-action-form" method="post">
                        <input type="hidden" name="csrf" value="${csrf}">
                        <label>Tên kế hoạch<input name="title" maxlength="150" required
                             value="<c:out value='${param.action == "editDraft" and not empty error ? param.title : plan.title}'/>"></label>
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
                <c:when test="${role == 'MANAGER' and (plan.status == 'CONFIRMED' or plan.status == 'ACTIVE')}">
                    <section class="workflow-card workflow-action">
                        <h2>Phân công theo ca</h2>
                        <p>Công việc sinh hoạt giao cho Nhân viên chăm sóc. Theo dõi y tế và điều dưỡng giao cho Điều dưỡng.</p>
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
                                        <label class="workflow-wide">Hướng dẫn công việc<textarea name="description" maxlength="4000"><c:out value="${param.description}"/></textarea></label>
                                    </div>
                                    <button class="button" name="action" value="assign">Lưu phân công</button>
                                </form>
                            </c:otherwise>
                        </c:choose>
                    </section>
                </c:when>
            </c:choose>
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
            <c:if test="${role == 'MANAGER'}">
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
        </c:when>
    </c:choose>
    <c:if test="${role == 'STAFF' or not empty tasks}">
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
                <article class="workflow-card">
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
</main>
</body>
</html>
