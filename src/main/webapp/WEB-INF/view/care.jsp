<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" session="false" %>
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
            <p class="eyebrow">${role == 'DOCTOR' ? 'Bác sĩ' : role == 'STAFF' ? 'Nhân viên chăm sóc' : role == 'MANAGER' ? 'Quản lý' : 'Người thân'}</p>
            <h1>${role == 'DOCTOR' ? 'Lịch khám và khuyến nghị' : role == 'STAFF' ? 'Công việc được giao' : 'Kế hoạch chăm sóc'}</h1>
        </div>
        <c:if test="${not empty plan or not empty resident or not empty exam}"><a class="quiet-link" href="${root}">← Quay lại danh sách</a></c:if>
    </div>
    <c:if test="${not empty error}"><p class="error" role="alert"><c:out value="${error}"/></p></c:if>
    <c:choose>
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
                                            <c:forEach items="${employees}" var="staff"><option value="${staff.id}" ${param.employee == staff.id ? 'selected' : ''}><c:out value="${staff.name}"/> · ${staff.position == 'Nurse' ? 'Điều dưỡng' : 'Chăm sóc'}</option></c:forEach>
                                        </select></label>
                                        <label>Ngày giờ thực hiện<input name="at" type="datetime-local" value="<c:out value='${param.at}'/>" required></label>
                                        <label>Ca làm việc<select name="shift" required>
                                            <option value="Morning" ${param.shift == 'Morning' ? 'selected' : ''}>Sáng (06:00–14:00)</option>
                                            <option value="Afternoon" ${param.shift == 'Afternoon' ? 'selected' : ''}>Chiều (14:00–22:00)</option>
                                            <option value="Night" ${param.shift == 'Night' ? 'selected' : ''}>Đêm (22:00–06:00)</option>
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
                <h2>Lịch khám của cư dân đang lưu trú</h2>
                <c:if test="${empty exams}"><p>Chưa có lịch khám để xử lý. Check-in tạo lịch khám ban đầu cho cư dân.</p></c:if>
                <ul class="workflow-services"><c:forEach items="${exams}" var="item"><li>
                    <a href="${root}/exam/${item.id}"><c:out value="${item.elderly}"/> · <fmt:formatDate value="${item.scheduled}" pattern="dd/MM/yyyy HH:mm"/></a>
                    <span class="workflow-status">${item.status == 'COMPLETED' ? 'Đã lưu kết quả' : 'Chờ ghi kết quả'}</span>
                </li></c:forEach></ul>
            </section>
        </c:when>
        <c:when test="${role != 'STAFF'}">
            <c:if test="${role == 'MANAGER'}">
                <section class="workflow-card workflow-action">
                    <h2>Cư dân đang lưu trú</h2>
                    <c:if test="${empty residents}"><p>Chưa có cư dân đã check-in.</p></c:if>
                    <ul class="workflow-services"><c:forEach items="${residents}" var="item"><li>
                        <a href="${root}/resident/${item.id}"><c:out value="${item.name}"/> · Mở hồ sơ và lập kế hoạch</a>
                    </li></c:forEach></ul>
                </section>
            </c:if>
            <section class="workflow-card workflow-action">
                <h2>Danh sách kế hoạch</h2>
                <c:if test="${empty plans}"><p>Chưa có kế hoạch chăm sóc.</p></c:if>
                <ul class="workflow-services"><c:forEach items="${plans}" var="item"><li>
                    <a href="${root}/plan/${item.id}"><c:out value="${item.title}"/> · <c:out value="${item.elderly}"/></a>
                    <span class="workflow-status"><c:out value="${labels[item.status]}" default="${item.status}"/></span>
                </li></c:forEach></ul>
            </section>
        </c:when>
    </c:choose>
    <c:if test="${role == 'STAFF' or not empty tasks}">
        <section class="workflow-card workflow-action">
            <h2>Phân công chăm sóc</h2>
            <c:if test="${empty tasks}"><p>Chưa có công việc được giao.</p></c:if>
            <c:forEach items="${tasks}" var="task">
                <article class="workflow-card">
                    <h3><c:out value="${task.title}"/></h3>
                    <p><fmt:formatDate value="${task.scheduled}" pattern="dd/MM/yyyy HH:mm"/> · <c:out value="${states[task.shift]}" default="${task.shift}"/> · <c:out value="${task.location}"/></p>
                    <p><c:out value="${task.elderly}"/> · <c:out value="${task.staff}"/></p>
                    <p class="workflow-terms"><c:out value="${task.description}"/></p>
                </article>
            </c:forEach>
        </section>
    </c:if>
</main>
</body>
</html>
