<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" session="false" %>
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
<%@ include file="app-sidebar.jspf" %>
<header class="site-header">
    <div class="shell header-inner">
        <%@ include file="brand.jspf" %>
        <nav aria-label="Chăm sóc">
            <a href="${pageContext.request.contextPath}/portal">Khu vực của tôi</a><a href="${root}">Chăm sóc</a>
        </nav>
        <form method="post" action="${pageContext.request.contextPath}/logout">
            <input type="hidden" name="csrf" value="${csrf}">
            <button class="button button-outline" type="submit">Đăng xuất</button>
        </form>
    </div>
</header>
<main class="shell portal">
    <div class="workflow-toolbar">
        <div>
            <p class="eyebrow">${role == 'DOCTOR' ? 'Bác sĩ' : role == 'STAFF' ? 'Nhân viên chăm sóc' : role == 'MANAGER' ? 'Quản lý' : role == 'ELDERLY' ? 'Cư dân' : 'Người thân'}</p>
            <h1><c:out value="${pageTitle}"/></h1>
        </div>
        <c:if test="${not empty plan or not empty resident or not empty exam or not empty dailyDiary}"><a class="quiet-link" href="${root}?view=${careView}">← Quay lại danh sách</a></c:if>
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
                <p>Lịch khám <fmt:formatDate value="${exam.scheduled}" pattern="dd/MM/yyyy HH:mm"/></p>
                <c:choose>
                    <c:when test="${exam.status == 'SCHEDULED'}">
                        <form method="post" class="workflow-action-form">
                            <input type="hidden" name="csrf" value="${csrf}">
                            <label>Nhận định sau khám<textarea name="findings" maxlength="4000"><c:out value="${param.findings}"/></textarea></label>
                            <label>Khuyến nghị chăm sóc<textarea name="recommendation" rows="6" maxlength="6000" required><c:out value="${param.recommendation}"/></textarea></label>
                            <button class="button" type="submit">Lưu kết quả và khuyến nghị</button>
                        </form>
                    </c:when>
                    <c:otherwise>
                        <p><strong>Kết quả khám</strong></p><p class="workflow-terms"><c:out value="${exam.findings}" default="—"/></p>
                        <p><strong>Khuyến nghị</strong></p><p class="workflow-terms"><c:out value="${exam.recommendation}" default="—"/></p>
                    </c:otherwise>
                </c:choose>
            </section>
            <%@ include file="care-health.jspf" %>
        </c:when>
        <c:when test="${not empty resident or not empty plan}">
            <c:if test="${not empty plan}">
                <section class="workflow-card workflow-action">
                    <h2><c:out value="${plan.title}"/> · <c:out value="${plan.elderly}"/></h2>
                    <p><span class="workflow-status"><c:out value="${labels[plan.status]}" default="${plan.status}"/></span></p>
                    <p>Thời gian ${plan.starts} → ${plan.ends}</p>
                    <p class="workflow-terms"><c:out value="${plan.description}"/></p>
                    <c:if test="${not empty plan.feedback}"><p class="notice"><strong>Phản hồi người thân</strong><br><c:out value="${plan.feedback}"/></p></c:if>
                    <c:if test="${not empty plan.previousId}"><a href="${root}/plan/${plan.previousId}">Xem phiên bản trước</a></c:if>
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
                                            <c:forEach items="${employees}" var="staff"><option value="${staff.id}" ${param.employee == staff.id ? 'selected' : ''}><c:out value="${staff.name}"/> · ${staff.position == 'Nurse' ? 'Điều dưỡng' : 'Chăm sóc'}</option></c:forEach>
                                        </select></label>
                                        <label>Ngày giờ thực hiện<input name="at" type="datetime-local" value="<c:out value='${param.at}'/>" required></label>
                                        <label>Ca làm việc<select name="shift" required>
                                            <option value="Morning" ${param.shift == 'Morning' ? 'selected' : ''}>Sáng (06:00–14:00)</option>
                                            <option value="Afternoon" ${param.shift == 'Afternoon' ? 'selected' : ''}>Chiều (14:00–22:00)</option>
                                            <option value="Night" ${param.shift == 'Night' ? 'selected' : ''}>Đêm (22:00–06:00)</option>
                                        </select></label>
                                        <label class="workflow-wide">Yêu cầu chăm sóc / chỉ định của Bác sĩ<textarea name="description" maxlength="4000"><c:out value="${param.description}"/></textarea></label>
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
                <h2>Lịch khám của cư dân đang lưu trú</h2>
                <c:if test="${empty exams}"><p>Chưa có lịch khám để xử lý. Check-in tạo lịch khám ban đầu cho cư dân.</p></c:if>
                <ul class="workflow-services workflow-services-actions"><c:forEach items="${exams}" var="item"><li>
                    <span><c:out value="${item.elderly}"/> · <fmt:formatDate value="${item.scheduled}" pattern="dd/MM/yyyy HH:mm"/></span>
                    <a class="button button-outline button-compact" href="${root}/exam/${item.id}">Xem lịch khám</a>
                    <span class="workflow-status">${item.status == 'COMPLETED' ? 'Đã lưu kết quả' : 'Chờ ghi kết quả'}</span>
                </li></c:forEach></ul>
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
                    <h2>Cư dân đang lưu trú</h2>
                    <c:if test="${empty residents}"><p>Chưa có cư dân đã check-in.</p></c:if>
                    <ul class="workflow-services workflow-services-actions"><c:forEach items="${residents}" var="item"><li>
                        <span><c:out value="${item.name}"/></span>
                        <a class="button button-outline button-compact" href="${root}/resident/${item.id}">Mở hồ sơ <span aria-hidden="true">→</span></a>
                    </li></c:forEach></ul>
                </section>
            </c:if>
            <c:if test="${(role == 'MANAGER' or role == 'FAMILY') and careView == 'plans'}">
                <section class="workflow-card workflow-action">
                    <h2>Danh sách kế hoạch</h2>
                    <c:if test="${empty plans}"><p>Chưa có kế hoạch chăm sóc.</p></c:if>
                    <ul class="workflow-services workflow-services-actions"><c:forEach items="${plans}" var="item"><li>
                        <span><strong><c:out value="${item.title}"/></strong> · <c:out value="${item.elderly}"/></span>
                        <a class="button button-outline button-compact" href="${root}/plan/${item.id}">Xem kế hoạch <span aria-hidden="true">→</span></a>
                        <span class="workflow-status"><c:out value="${labels[item.status]}" default="${item.status}"/></span>
                    </li></c:forEach></ul>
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
