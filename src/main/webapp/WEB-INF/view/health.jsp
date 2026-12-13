<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" session="false" %>
<%@ page import="com.eldercare.service.HealthService" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fmt" uri="jakarta.tags.fmt" %>
<fmt:setLocale value="vi_VN"/>
<c:set var="ctx" value="${pageContext.request.contextPath}"/>
<!doctype html>
<html lang="vi">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>Chỉ số sức khỏe | ElderCare</title>
    <%@ include file="stylesheet.jspf" %>
</head>
<body>
<%@ include file="app-header.jspf" %>
<main class="shell portal">
    <div class="workflow-toolbar workflow-toolbar-compact">
        <div>
            <p class="eyebrow">Điều dưỡng</p>
            <h1>Chỉ số sức khỏe</h1>
        </div>
        <c:if test="${not empty doctors}"><button class="button button-danger" type="button" onclick="document.getElementById('call-dialog').showModal()">Gọi bác sĩ khám ngay</button></c:if>
    </div>
    <c:set var="callAction" value="${ctx}/care/health"/>
    <%@ include file="exam-call.jspf" %>
    <c:if test="${not empty error and param.action != 'urgent'}">
        <div class="error" role="alert"><c:out value="${error}"/>
            <c:if test="${not empty errors}"><ul class="health-errors">
                <c:forEach items="${errors}" var="item" end="49"><li><c:out value="${item}"/></li></c:forEach>
                <c:if test="${errors.size() > 50}"><li>… và ${errors.size() - 50} lỗi khác.</li></c:if>
            </ul></c:if>
        </div>
    </c:if>
    <c:if test="${empty error and not empty param.called}">
        <p class="notice" role="status">Đã gọi bác sĩ khám ngay. Bác sĩ, quản lý và điều dưỡng đã nhận thông báo khẩn.</p>
    </c:if>
    <c:if test="${empty error and not empty param.saved}">
        <p class="notice" role="status">Đã lưu <c:out value="${param.saved}"/> lần đo.
            <c:if test="${not empty param.alerts and param.alerts != '0'}"> Có <c:out value="${param.alerts}"/> cư dân có chỉ số vượt ngưỡng, bác sĩ đã được báo ngay.</c:if></p>
    </c:if>

    <section class="workflow-card workflow-action">
        <h2>Tải lên tệp chỉ số</h2>
        <p>Dùng tệp mẫu (Excel hoặc CSV), tối đa ${HealthService.MAX_ROWS} dòng và ${HealthService.MAX_MEGABYTES} MB. Chỉ nhận lần đo trong ${HealthService.MAX_AGE_HOURS} giờ gần nhất. Nếu có dòng sai, hệ thống chưa lưu gì và chỉ ra từng lỗi để bạn sửa rồi tải lên lại.</p>
        <form method="post" enctype="multipart/form-data" class="workflow-action-form">
            <input type="hidden" name="csrf" value="${csrf}">
            <label>Tệp chỉ số<input type="file" name="file" accept=".csv,.xlsx" required></label>
            <div class="actions">
                <button class="button" name="action" value="upload">Kiểm tra và lưu</button>
                <a class="quiet-link" href="${ctx}/care/health?template">Tải tệp mẫu</a>
            </div>
        </form>
        <details>
            <summary>Các cột và giới hạn hợp lệ</summary>
            <ul class="workflow-services">
                <li>Mã cư dân và Họ tên: lấy từ tệp mẫu; họ tên phải khớp với mã.</li>
                <li>Thời điểm đo: ngày/tháng/năm giờ:phút (ví dụ 09/12/2026 08:30), không ở tương lai và không cũ hơn ${HealthService.MAX_AGE_HOURS} giờ.</li>
                <li>${HealthService.limits()}. Huyết áp tâm thu phải lớn hơn tâm trương.</li>
                <li>Có thể để trống chỉ số không đo, nhưng mỗi dòng cần ít nhất một chỉ số. Dòng chưa nhập gì được bỏ qua.</li>
            </ul>
        </details>
    </section>

    <form method="post" class="workflow-card workflow-action workflow-action-form">
        <h2>Nhập tay một lần đo</h2>
        <input type="hidden" name="csrf" value="${csrf}">
        <div class="workflow-fields">
            <label>Cư dân<select name="resident" required>
                <option value="">Chọn cư dân</option>
                <c:forEach items="${residents}" var="resident"><option value="${resident.id}" ${param.resident == resident.id.toString() ? 'selected' : ''}><c:out value="${resident.name}"/><c:if test="${not empty resident.room}"> · <c:out value="${resident.room}"/></c:if></option></c:forEach>
            </select></label>
            <label>Thời điểm đo<input type="datetime-local" name="measured" max="${now}" value="<c:out value='${empty param.measured ? now : param.measured}'/>" required></label>
            <label>Nhịp tim (lần/phút)<input name="heart" inputmode="decimal" value="<c:out value='${param.heart}'/>"></label>
            <label>Huyết áp tâm thu (mmHg)<input name="systolic" inputmode="decimal" value="<c:out value='${param.systolic}'/>"></label>
            <label>Huyết áp tâm trương (mmHg)<input name="diastolic" inputmode="decimal" value="<c:out value='${param.diastolic}'/>"></label>
            <label>SpO2 (%)<input name="spo" inputmode="decimal" value="<c:out value='${param.spo}'/>"></label>
            <label>Nhiệt độ (°C)<input name="temperature" inputmode="decimal" value="<c:out value='${param.temperature}'/>"></label>
            <label>Đường huyết (mg/dL)<input name="glucose" inputmode="decimal" value="<c:out value='${param.glucose}'/>"></label>
        </div>
        <button class="button" name="action" value="record">Lưu lần đo</button>
    </form>

    <section class="workflow-card workflow-action">
        <h2>Chỉ số vừa ghi nhận</h2>
        <c:choose>
            <c:when test="${empty recent}"><p>Chưa có chỉ số nào.</p></c:when>
            <c:otherwise>
                <div class="workflow-table-wrap"><table class="workflow-table">
                    <thead><tr><th scope="col">Thời điểm đo</th><th scope="col">Cư dân</th><th scope="col">Nhịp tim</th><th scope="col">Huyết áp</th>
                        <th scope="col">SpO2</th><th scope="col">Nhiệt độ</th><th scope="col">Đường huyết</th><th scope="col">Nguồn</th></tr></thead>
                    <tbody><c:forEach items="${recent}" var="reading"><tr>
                        <th scope="row"><fmt:formatDate value="${reading.measured}" pattern="dd/MM/yyyy HH:mm"/></th>
                        <td><c:out value="${reading.elderly}"/></td>
                        <td class="${reading.flags.heart ? 'reading-alert' : ''}"><c:out value="${reading.heart}" default="-"/></td>
                        <td class="${reading.flags.systolic or reading.flags.diastolic ? 'reading-alert' : ''}"><c:out value="${reading.systolic}" default="-"/> / <c:out value="${reading.diastolic}" default="-"/></td>
                        <td class="${reading.flags.spo ? 'reading-alert' : ''}"><c:out value="${reading.spo}" default="-"/></td>
                        <td class="${reading.flags.temperature ? 'reading-alert' : ''}"><c:out value="${reading.temperature}" default="-"/></td>
                        <td class="${reading.flags.glucose ? 'reading-alert' : ''}"><c:out value="${reading.glucose}" default="-"/></td>
                        <td><small><c:out value="${reading.source}"/> · <c:out value="${reading.nurse}"/></small></td>
                    </tr></c:forEach></tbody>
                </table></div>
            </c:otherwise>
        </c:choose>
    </section>
</main>
</body>
</html>
