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

    <%-- Manual entry first (the everyday case), the file upload beside it for a whole round of measurements. --%>
    <div class="health-layout">
        <form method="post" class="workflow-card workflow-action health-entry">
            <div class="health-card-head">
                <span class="health-card-icon" aria-hidden="true"><svg viewBox="0 0 24 24"><path d="M3 12h4l2-5 4 10 2-5h6"/></svg></span>
                <div>
                    <h2>Nhập một lần đo</h2>
                    <p>Để trống chỉ số không đo. Số vượt ngưỡng vẫn được lưu và bác sĩ nhận cảnh báo ngay.</p>
                </div>
            </div>
            <input type="hidden" name="csrf" value="${csrf}">
            <div class="health-who">
                <label>Cư dân<select name="resident" required data-search>
                    <option value="">Chọn cư dân</option>
                    <c:forEach items="${residents}" var="resident"><option value="${resident.id}" ${param.resident == resident.id.toString() ? 'selected' : ''}><c:out value="${resident.name}"/><c:if test="${not empty resident.room}"> · <c:out value="${resident.room}"/></c:if></option></c:forEach>
                </select></label>
                <label>Thời điểm đo<input type="datetime-local" name="measured" max="${now}" value="<c:out value='${empty param.measured ? now : param.measured}'/>" required></label>
            </div>
            <%-- Blood pressure is one reading of two numbers, so its two boxes share one tile. --%>
            <div class="vital-grid">
                <label class="vital"><span class="vital-head"><span>Nhịp tim</span><small>lần/phút</small></span><input name="heart" inputmode="decimal" value="<c:out value='${param.heart}'/>"></label>
                <fieldset class="vital vital-pressure">
                    <legend><span class="vital-head"><span>Huyết áp</span><small>mmHg</small></span></legend>
                    <span class="vital-pair">
                        <input name="systolic" inputmode="decimal" placeholder="Tâm thu" aria-label="Huyết áp tâm thu" value="<c:out value='${param.systolic}'/>">
                        <span aria-hidden="true">/</span>
                        <input name="diastolic" inputmode="decimal" placeholder="Tâm trương" aria-label="Huyết áp tâm trương" value="<c:out value='${param.diastolic}'/>">
                    </span>
                </fieldset>
                <label class="vital"><span class="vital-head"><span>SpO2</span><small>%</small></span><input name="spo" inputmode="decimal" value="<c:out value='${param.spo}'/>"></label>
                <label class="vital"><span class="vital-head"><span>Nhiệt độ</span><small>°C</small></span><input name="temperature" inputmode="decimal" value="<c:out value='${param.temperature}'/>"></label>
                <label class="vital"><span class="vital-head"><span>Đường huyết</span><small>mg/dL</small></span><input name="glucose" inputmode="decimal" value="<c:out value='${param.glucose}'/>"></label>
            </div>
            <div class="health-entry-foot"><button class="button" name="action" value="record">Lưu lần đo</button></div>
        </form>

        <section class="workflow-card health-upload">
            <div class="health-card-head">
                <span class="health-card-icon" aria-hidden="true"><svg viewBox="0 0 24 24"><path d="M12 16V4m0 0-4 4m4-4 4 4M4 16v3a1 1 0 0 0 1 1h14a1 1 0 0 0 1-1v-3"/></svg></span>
                <div>
                    <h2>Tải lên cả đợt đo</h2>
                    <p>Nhập cho nhiều cư dân một lần từ tệp Excel hoặc CSV.</p>
                </div>
            </div>
            <ol class="upload-steps">
                <li><a href="${ctx}/care/health?template">Tải tệp mẫu</a> và điền chỉ số.</li>
                <li>Chọn tệp đã điền.</li>
                <li>Kiểm tra và lưu: có dòng sai thì chưa lưu gì và hệ thống chỉ ra từng lỗi.</li>
            </ol>
            <form method="post" enctype="multipart/form-data" class="workflow-action-form">
                <input type="hidden" name="csrf" value="${csrf}">
                <label class="file-drop">
                    <input type="file" name="file" accept=".csv,.xlsx" required
                           onchange="this.nextElementSibling.textContent = this.files.length ? this.files[0].name : 'Chọn tệp chỉ số'">
                    <strong>Chọn tệp chỉ số</strong>
                    <small>.xlsx hoặc .csv · tối đa ${HealthService.MAX_ROWS} dòng, ${HealthService.MAX_MEGABYTES} MB · đo trong ${HealthService.MAX_AGE_HOURS} giờ gần nhất</small>
                </label>
                <button class="button health-upload-submit" name="action" value="upload">Kiểm tra và lưu</button>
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
    </div>

    <section class="workflow-card">
        <div class="care-card-head">
            <h2>Chỉ số vừa ghi nhận</h2>
            <c:set var="searchPageSize" value="5"/>
            <c:if test="${not empty recent}"><%@ include file="name-search.jspf" %></c:if>
        </div>
        <c:choose>
            <c:when test="${empty recent}"><p>Chưa có chỉ số nào.</p></c:when>
            <c:otherwise>
                <p class="health-legend"><span class="reading-alert-swatch" aria-hidden="true"></span> Ô tô đỏ: chỉ số vượt ngưỡng cảnh báo, bác sĩ đã được báo.</p>
                <div class="workflow-table-wrap"><table class="workflow-table health-table">
                    <thead><tr><th scope="col">Thời điểm đo</th><th scope="col">Cư dân</th><th scope="col">Nhịp tim<small>lần/phút</small></th>
                        <th scope="col">Huyết áp<small>mmHg</small></th><th scope="col">SpO2<small>%</small></th><th scope="col">Nhiệt độ<small>°C</small></th>
                        <th scope="col">Đường huyết<small>mg/dL</small></th><th scope="col">Người ghi</th></tr></thead>
                    <tbody><c:forEach items="${recent}" var="reading"><tr data-name="<c:out value='${reading.elderly}'/>">
                        <th scope="row"><fmt:formatDate value="${reading.measured}" pattern="dd/MM HH:mm"/></th>
                        <td><c:out value="${reading.elderly}"/></td>
                        <td class="${reading.flags.heart ? 'reading-alert' : ''}"><c:out value="${reading.heart}" default="–"/><c:if test="${not empty reading.flagLabels.heart}"><small><c:out value="${reading.flagLabels.heart}"/></small></c:if></td>
                        <td class="${reading.flags.systolic or reading.flags.diastolic ? 'reading-alert' : ''}"><c:out value="${reading.systolic}" default="–"/>/<c:out value="${reading.diastolic}" default="–"/><c:if test="${not empty reading.flagLabels.pressure}"><small><c:out value="${reading.flagLabels.pressure}"/></small></c:if></td>
                        <td class="${reading.flags.spo ? 'reading-alert' : ''}"><c:out value="${reading.spo}" default="–"/><c:if test="${not empty reading.flagLabels.spo}"><small><c:out value="${reading.flagLabels.spo}"/></small></c:if></td>
                        <td class="${reading.flags.temperature ? 'reading-alert' : ''}"><c:out value="${reading.temperature}" default="–"/><c:if test="${not empty reading.flagLabels.temperature}"><small><c:out value="${reading.flagLabels.temperature}"/></small></c:if></td>
                        <td class="${reading.flags.glucose ? 'reading-alert' : ''}"><c:out value="${reading.glucose}" default="–"/><c:if test="${not empty reading.flagLabels.glucose}"><small><c:out value="${reading.flagLabels.glucose}"/></small></c:if></td>
                        <td><c:out value="${reading.nurse}"/><small><c:out value="${reading.source}"/></small></td>
                    </tr></c:forEach></tbody>
                </table></div>
            </c:otherwise>
        </c:choose>
    </section>
<script defer src="${pageContext.request.contextPath}/assets/js/select-search.js?v=6"></script>
</main>
</body>
</html>
