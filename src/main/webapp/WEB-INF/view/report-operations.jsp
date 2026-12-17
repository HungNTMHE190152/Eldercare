<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" session="false" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fmt" uri="jakarta.tags.fmt" %>
<fmt:setLocale value="vi_VN"/>
<c:set var="rRoot" value="${pageContext.request.contextPath}/reports"/>
<!doctype html>
<html lang="vi">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>Báo cáo Phòng giường &amp; Vận hành | ElderCare</title>
    <%@ include file="stylesheet.jspf" %>
    <%@ include file="report-styles.jspf" %>
</head>
<body>
<%@ include file="app-header.jspf" %>
<main class="shell portal">
    <section class="portal-banner">
        <div>
            <p class="eyebrow">Mục 4.14 · Báo cáo thống kê cho Quản lý (Manager)</p>
            <h1>Báo cáo Phòng giường, Cơ sở vật chất &amp; Y tế / Sự cố</h1>
            <p>Theo dõi tỷ lệ lấp đầy giường theo tòa nhà và loại phòng, tình trạng thiết bị y tế, tiến độ khám – dùng thuốc và xử lý sự cố.</p>
        </div>
        <div class="rp-header-actions">
            <a class="button portal-cta" href="${rRoot}/operations?export=csv&amp;floorId=${selectedFloorId}&amp;roomTypeId=${selectedRoomTypeId}&amp;from=${fromDate}&amp;to=${toDate}">Xuất Excel (CSV)</a>
            <button type="button" class="button button-outline" style="background:rgba(255,255,255,.14);color:#fff;border-color:rgba(255,255,255,.45)" onclick="window.print()">In báo cáo / PDF</button>
        </div>
    </section>

    <nav class="rp-nav-tabs" aria-label="Chuyển màn hình báo cáo">
        <a href="${rRoot}/finance">1. Tài chính &amp; Chi phí</a>
        <a href="${rRoot}/users">2. Người dùng &amp; Nhân sự</a>
        <a href="${rRoot}/operations" aria-current="page">3. Phòng giường &amp; Vận hành</a>
    </nav>

    <form method="get" action="${rRoot}/operations" class="rp-filter-card">
        <div class="rp-filter-grid">
            <label>Tòa nhà / Tầng
                <select name="floorId">
                    <option value="">Tất cả tòa nhà &amp; tầng</option>
                    <c:forEach items="${floors}" var="fl">
                        <option value="${fl.id}" ${selectedFloorId == fl.id ? 'selected' : ''}>
                            <c:out value="${fl.building}"/> · Tầng ${fl.floorNumber}
                        </option>
                    </c:forEach>
                </select>
            </label>
            <label>Loại phòng
                <select name="roomTypeId">
                    <option value="">Tất cả loại phòng</option>
                    <c:forEach items="${roomTypes}" var="rt">
                        <option value="${rt.id}" ${selectedRoomTypeId == rt.id ? 'selected' : ''}>
                            <c:out value="${rt.typeLabel}"/>
                        </option>
                    </c:forEach>
                </select>
            </label>
            <label>Y tế &amp; Sự cố từ ngày
                <input type="date" name="from" value="<c:out value='${fromDate}'/>">
            </label>
            <label>Đến ngày
                <input type="date" name="to" value="<c:out value='${toDate}'/>">
            </label>
            <div class="rp-filter-actions">
                <button class="button button-small" type="submit">Lọc báo cáo</button>
                <a class="button button-small button-outline" href="${rRoot}/operations">Đặt lại</a>
            </div>
        </div>
    </form>

    <%-- 5 KPI CARDS --%>
    <section class="rp-kpi-grid" aria-label="Chỉ số vận hành và cơ sở vật chất">
        <article class="rp-kpi">
            <span class="rp-kpi-label">Tỷ lệ lấp đầy giường</span>
            <strong class="rp-kpi-value">${occupancyRate}%</strong>
            <span class="rp-kpi-sub">${occupiedBeds}/${totalBeds} giường (${totalRooms} phòng)</span>
        </article>
        <article class="rp-kpi">
            <span class="rp-kpi-label">Giường trống sẵn sàng</span>
            <strong class="rp-kpi-value">${availableBeds}</strong>
            <span class="rp-kpi-sub">${reservedBeds} đang giữ chỗ · ${maintenanceBeds} bảo trì</span>
        </article>
        <article class="rp-kpi ${issueEquipment > 0 ? 'is-warn' : ''}">
            <span class="rp-kpi-label">Thiết bị cơ sở vật chất</span>
            <strong class="rp-kpi-value">${totalEquipment}</strong>
            <span class="rp-kpi-sub">${issueEquipment} thiết bị cần bảo trì / hỏng</span>
        </article>
        <article class="rp-kpi">
            <span class="rp-kpi-label">Khám &amp; Tuân thủ thuốc</span>
            <strong class="rp-kpi-value">${medComplianceRate}%</strong>
            <span class="rp-kpi-sub">${completedExams}/${totalExams} lượt khám · ${abnormalVitalCount} chỉ số cảnh báo</span>
        </article>
        <article class="rp-kpi ${openIncidents > 0 ? 'is-danger' : ''}">
            <span class="rp-kpi-label">Sự cố &amp; Cấp cứu</span>
            <strong class="rp-kpi-value">${openIncidents} mở / ${totalIncidents}</strong>
            <span class="rp-kpi-sub">${healthIncidents} y tế · ${maintenanceIncidents} CSVC · ${resolvedIncidents} đã xử lý</span>
        </article>
    </section>

    <%-- 2 CHARTS --%>
    <section class="rp-charts" aria-label="Biểu đồ công suất và thiết bị">
        <article class="rp-chart-card">
            <h2>Công suất giường theo loại phòng</h2>
            <p class="rp-chart-sub">So sánh số giường đang có cư dân ở, đang giữ chỗ và còn trống theo từng hạng phòng.</p>
            <div class="rp-chart-wrap">
                <canvas id="bedOccupancyChart" aria-label="Biểu đồ công suất giường"></canvas>
            </div>
        </article>

        <article class="rp-chart-card">
            <h2>Tình trạng thiết bị &amp; Tổng quan Y tế</h2>
            <p class="rp-chart-sub">Phân loại trạng thái thiết bị hiện có và các chỉ số khám chữa bệnh trong kỳ ${fromDate} → ${toDate}.</p>
            <div class="rp-chart-wrap" style="height:190px">
                <c:choose>
                    <c:when test="${empty equipmentByStatus}">
                        <div class="rp-empty-chart">Chưa có bản ghi thiết bị trong khu vực đã chọn.</div>
                    </c:when>
                    <c:otherwise>
                        <canvas id="equipmentChart" aria-label="Biểu đồ tình trạng thiết bị"></canvas>
                    </c:otherwise>
                </c:choose>
            </div>
            <div class="rp-mini-grid">
                <div class="rp-mini-box">
                    <span>Bản ghi sinh hiệu (bất thường)</span>
                    <strong>${healthRecordCount} (${abnormalVitalCount})</strong>
                </div>
                <div class="rp-mini-box">
                    <span>Đơn thuốc hiệu lực · Liều đã uống</span>
                    <strong>${activePrescriptions} đơn · ${givenMedDoses}/${totalMedDoses}</strong>
                </div>
            </div>
        </article>
    </section>

    <%-- ROOM & BED OCCUPANCY TABLE --%>
    <section class="rp-section">
        <div class="rp-section-head">
            <h2>Chi tiết công suất phòng &amp; giường (${roomDetails.size()} phòng)</h2>
            <small>Tổng hợp theo tòa nhà, tầng, hạng phòng, số giường trống và thiết bị trong phòng</small>
        </div>
        <c:choose>
            <c:when test="${empty roomDetails}">
                <p class="workflow-card">Không có phòng nào khớp điều kiện lọc.</p>
            </c:when>
            <c:otherwise>
                <div class="workflow-table-wrap">
                    <table class="workflow-table">
                        <thead>
                        <tr>
                            <th scope="col">Vị trí / Phòng</th>
                            <th scope="col">Loại phòng</th>
                            <th scope="col" class="rp-num">Giá tháng</th>
                            <th scope="col" class="rp-num">Tổng giường</th>
                            <th scope="col" class="rp-num">Đang ở / Giữ / Trống</th>
                            <th scope="col">Lấp đầy</th>
                            <th scope="col" class="rp-num">Thiết bị</th>
                        </tr>
                        </thead>
                        <tbody>
                        <c:forEach items="${roomDetails}" var="rm">
                            <tr>
                                <th scope="row">
                                    <strong>Phòng <c:out value="${rm.roomNumber}"/></strong>
                                    <br><small><c:out value="${rm.building}"/> · Tầng ${rm.floorNumber}</small>
                                </th>
                                <td><c:out value="${rm.typeLabel}"/></td>
                                <td class="rp-num"><fmt:formatNumber value="${rm.monthlyPrice}" type="number" maxFractionDigits="0"/> đ</td>
                                <td class="rp-num"><strong>${rm.totalBeds}</strong></td>
                                <td class="rp-num">${rm.occupiedBeds} / ${rm.reservedBeds} / <strong style="color:var(--green)">${rm.availableBeds}</strong></td>
                                <td>
                                    <div class="rp-bar-cell">
                                        <div class="rp-bar-track"><div class="rp-bar-fill ${rm.occupancyRate >= 90 ? 'is-warn' : ''}" style="width:${rm.occupancyRate}%"></div></div>
                                        <strong>${rm.occupancyRate}%</strong>
                                    </div>
                                </td>
                                <td class="rp-num">
                                    ${rm.equipmentCount}
                                    <c:if test="${rm.equipmentIssueCount > 0}">
                                        <br><small style="color:#8f2d22">(${rm.equipmentIssueCount} cần sửa)</small>
                                    </c:if>
                                </td>
                            </tr>
                        </c:forEach>
                        </tbody>
                    </table>
                </div>
            </c:otherwise>
        </c:choose>
    </section>

    <%-- EQUIPMENT + INCIDENTS SIDE BY SIDE --%>
    <div class="workflow-columns rp-section">
        <section class="workflow-card">
            <h2>Tình trạng thiết bị (${equipmentList.size()})</h2>
            <c:choose>
                <c:when test="${empty equipmentList}">
                    <p>Chưa có thiết bị nào trong khu vực đã lọc.</p>
                </c:when>
                <c:otherwise>
                    <div class="workflow-table-wrap">
                        <table class="workflow-table">
                            <thead>
                            <tr>
                                <th scope="col">Thiết bị</th>
                                <th scope="col">Vị trí</th>
                                <th scope="col">Trạng thái</th>
                            </tr>
                            </thead>
                            <tbody>
                            <c:forEach items="${equipmentList}" var="equip">
                                <tr>
                                    <th scope="row">
                                        <c:out value="${equip.name}"/>
                                        <c:if test="${not empty equip.category}"><br><small><c:out value="${equip.category}"/></small></c:if>
                                    </th>
                                    <td><c:out value="${equip.location}"/></td>
                                    <td>
                                        <span class="workflow-status ${equip.isIssue ? 'vc-status-danger' : ''}">
                                            <c:out value="${equip.statusLabel}"/>
                                        </span>
                                    </td>
                                </tr>
                            </c:forEach>
                            </tbody>
                        </table>
                    </div>
                </c:otherwise>
            </c:choose>
        </section>

        <section class="workflow-card">
            <h2>Báo cáo sự cố &amp; xử lý (${recentIncidents.size()})</h2>
            <c:choose>
                <c:when test="${empty recentIncidents}">
                    <p>Không ghi nhận sự cố nào trong khoảng ${fromDate} → ${toDate}.</p>
                </c:when>
                <c:otherwise>
                    <div class="workflow-table-wrap">
                        <table class="workflow-table">
                            <thead>
                            <tr>
                                <th scope="col">Sự cố &amp; Đối tượng</th>
                                <th scope="col">Mức độ</th>
                                <th scope="col">Trạng thái</th>
                            </tr>
                            </thead>
                            <tbody>
                            <c:forEach items="${recentIncidents}" var="inc">
                                <tr>
                                    <th scope="row">
                                        <strong>#<c:out value="${inc.id}"/> · <c:out value="${inc.incidentType}"/></strong>
                                        <br><small><c:out value="${inc.categoryLabel}"/> · <fmt:formatDate value="${inc.incidentTime}" pattern="dd/MM/yyyy HH:mm"/></small>
                                        <br><small>
                                            <c:choose>
                                                <c:when test="${not empty inc.elderlyName}">Cư dân: <c:out value="${inc.elderlyName}"/></c:when>
                                                <c:when test="${not empty inc.equipmentName}">Thiết bị: <c:out value="${inc.equipmentName}"/></c:when>
                                                <c:when test="${not empty inc.roomNumber}">Phòng <c:out value="${inc.roomNumber}"/></c:when>
                                                <c:otherwise>Trung tâm</c:otherwise>
                                            </c:choose>
                                             · Báo cáo: <c:out value="${inc.reporterName}"/>
                                        </small>
                                        <c:if test="${not empty inc.description}"><br><small><c:out value="${inc.description}"/></small></c:if>
                                    </th>
                                    <td>
                                        <span class="workflow-status ${(inc.severity == 'CRITICAL' or inc.severity == 'HIGH') ? 'vc-status-danger' : 'status-warn'}">
                                            <c:out value="${inc.severityLabel}"/>
                                        </span>
                                    </td>
                                    <td>
                                        <span class="workflow-status ${inc.isOpen ? 'vc-status-danger' : 'vc-status-live'}">
                                            <c:out value="${inc.statusLabel}"/>
                                        </span>
                                    </td>
                                </tr>
                            </c:forEach>
                            </tbody>
                        </table>
                    </div>
                </c:otherwise>
            </c:choose>
        </section>
    </div>
</main>

<script id="bed-data" type="application/json">${bedChartJson}</script>
<script id="eq-data" type="application/json">${eqChartJson}</script>
<script src="https://cdn.jsdelivr.net/npm/chart.js@4.4.3/dist/chart.umd.min.js"></script>
<script>
(function () {
    if (typeof window.Chart !== 'function') { return; }
    var bed = JSON.parse(document.getElementById('bed-data').textContent || '{}');
    var bedEl = document.getElementById('bedOccupancyChart');
    if (bedEl && bed.labels && bed.labels.length) {
        new window.Chart(bedEl, {
            type: 'bar',
            data: {
                labels: bed.labels,
                datasets: [
                    { label: 'Đang ở', data: bed.occupied, backgroundColor: '#203b2e', borderRadius: 4 },
                    { label: 'Đang giữ chỗ', data: bed.reserved, backgroundColor: '#c98a1c', borderRadius: 4 },
                    { label: 'Còn trống', data: bed.available, backgroundColor: '#b7c8b8', borderRadius: 4 }
                ]
            },
            options: {
                responsive: true, maintainAspectRatio: false,
                plugins: { legend: { position: 'bottom' } },
                scales: {
                    x: { stacked: true },
                    y: { stacked: true, beginAtZero: true, ticks: { precision: 0 } }
                }
            }
        });
    }
    var eq = JSON.parse(document.getElementById('eq-data').textContent || '{}');
    var eqEl = document.getElementById('equipmentChart');
    if (eqEl && eq.labels && eq.labels.length) {
        new window.Chart(eqEl, {
            type: 'doughnut',
            data: {
                labels: eq.labels,
                datasets: [{
                    data: eq.values,
                    backgroundColor: ['#203b2e', '#4c7c61', '#c98a1c', '#a12d22', '#7d8a80'],
                    borderWidth: 2, borderColor: '#fffdf8'
                }]
            },
            options: { responsive: true, maintainAspectRatio: false, plugins: { legend: { position: 'right' } } }
        });
    }
})();
</script>
</body>
</html>
