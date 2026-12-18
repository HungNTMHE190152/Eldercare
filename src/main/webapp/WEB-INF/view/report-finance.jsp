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
    <title>Báo cáo Tài chính &amp; Chi phí | ElderCare</title>
    <%@ include file="stylesheet.jspf" %>
    <%@ include file="report-styles.jspf" %>
</head>
<body>
<%@ include file="app-header.jspf" %>
<main class="shell portal">
    <section class="portal-banner">
        <div>
            <p class="eyebrow">Mục 4.14 · Báo cáo thống kê cho Quản lý (Manager)</p>
            <h1>Báo cáo Tài chính, Chi phí &amp; Công nợ</h1>
            <p>Theo dõi doanh thu thực thu, cơ cấu tiền phòng và dịch vụ chăm sóc, danh sách hóa đơn quá hạn và gửi nhắc thanh toán trực tiếp cho người thân.</p>
        </div>
        <div class="rp-header-actions">
            <a class="button portal-cta" href="${rRoot}/finance?export=csv&amp;from=${fromMonth}&amp;to=${toMonth}&amp;status=${selectedStatus}&amp;q=<c:out value='${searchQuery}'/>">Xuất Excel (CSV)</a>
            <button type="button" class="button button-outline" style="background:rgba(255,255,255,.14);color:#fff;border-color:rgba(255,255,255,.45)" onclick="window.print()">In báo cáo / PDF</button>
        </div>
    </section>

    <nav class="rp-nav-tabs" aria-label="Chuyển màn hình báo cáo">
        <a href="${rRoot}/finance" aria-current="page">1. Tài chính &amp; Chi phí</a>
        <a href="${rRoot}/users">2. Người dùng &amp; Nhân sự</a>
        <a href="${rRoot}/operations">3. Phòng giường &amp; Vận hành</a>
    </nav>

    <c:if test="${not empty notice}"><p class="notice" role="status"><c:out value="${notice}"/></p></c:if>
    <c:if test="${not empty error}"><p class="error" role="alert"><c:out value="${error}"/></p></c:if>

    <form method="get" action="${rRoot}/finance" class="rp-filter-card">
        <div class="rp-filter-grid">
            <label>Từ tháng
                <input type="month" name="from" value="<c:out value='${fromMonth}'/>">
            </label>
            <label>Đến tháng
                <input type="month" name="to" value="<c:out value='${toMonth}'/>">
            </label>
            <label>Trạng thái hóa đơn
                <select name="status">
                    <option value="ALL" ${selectedStatus == 'ALL' ? 'selected' : ''}>Tất cả trạng thái</option>
                    <option value="PAID" ${selectedStatus == 'PAID' ? 'selected' : ''}>Đã thanh toán</option>
                    <option value="UNPAID" ${selectedStatus == 'UNPAID' ? 'selected' : ''}>Chưa thanh toán</option>
                    <option value="OVERDUE" ${selectedStatus == 'OVERDUE' ? 'selected' : ''}>Quá hạn thanh toán</option>
                </select>
            </label>
            <label>Tìm mã HĐ / cư dân / người thân
                <input type="search" name="q" maxlength="100" placeholder="VD: INV-2026, Nguyễn..." value="<c:out value='${searchQuery}'/>">
            </label>
            <div class="rp-filter-actions">
                <button class="button button-small" type="submit">Lọc báo cáo</button>
                <a class="button button-small button-outline" href="${rRoot}/finance">Đặt lại</a>
            </div>
        </div>
    </form>

    <%-- 5 KPI CARDS --%>
    <section class="rp-kpi-grid" aria-label="Chỉ số tài chính tổng hợp">
        <article class="rp-kpi">
            <span class="rp-kpi-label">Tổng thực thu</span>
            <strong class="rp-kpi-value"><fmt:formatNumber value="${collectedAmount}" type="number" maxFractionDigits="0"/> đ</strong>
            <span class="rp-kpi-sub">CK: <fmt:formatNumber value="${transferAmount}" type="number" maxFractionDigits="0"/> đ · TM: <fmt:formatNumber value="${cashAmount}" type="number" maxFractionDigits="0"/> đ</span>
        </article>
        <article class="rp-kpi">
            <span class="rp-kpi-label">Tổng hóa đơn phát hành</span>
            <strong class="rp-kpi-value"><fmt:formatNumber value="${totalBilled}" type="number" maxFractionDigits="0"/> đ</strong>
            <span class="rp-kpi-sub">${invoiceCount} hóa đơn (${paidCount} đã đóng)</span>
        </article>
        <article class="rp-kpi is-warn">
            <span class="rp-kpi-label">Công nợ chưa thu</span>
            <strong class="rp-kpi-value"><fmt:formatNumber value="${unpaidAmount}" type="number" maxFractionDigits="0"/> đ</strong>
            <span class="rp-kpi-sub">${unpaidCount} hóa đơn đang mở</span>
        </article>
        <article class="rp-kpi is-danger">
            <span class="rp-kpi-label">Nợ quá hạn</span>
            <strong class="rp-kpi-value"><fmt:formatNumber value="${overdueAmount}" type="number" maxFractionDigits="0"/> đ</strong>
            <span class="rp-kpi-sub">${overdueCount} hóa đơn cần nhắc đóng</span>
        </article>
        <article class="rp-kpi">
            <span class="rp-kpi-label">Tỷ lệ thu hồi</span>
            <strong class="rp-kpi-value">${collectionRate}%</strong>
            <div class="rp-bar-track" style="margin-top:.2rem"><div class="rp-bar-fill ${collectionRate < 60 ? 'is-danger' : collectionRate < 85 ? 'is-warn' : ''}" style="width:${collectionRate}%"></div></div>
        </article>
    </section>

    <%-- 2 CHARTS --%>
    <section class="rp-charts" aria-label="Biểu đồ tài chính">
        <article class="rp-chart-card">
            <h2>Doanh thu thực thu vs Phải thu theo tháng</h2>
            <p class="rp-chart-sub">So sánh tổng giá trị hóa đơn phát hành và khoản tiền đã xác nhận thanh toán (VNĐ).</p>
            <div class="rp-chart-wrap">
                <c:choose>
                    <c:when test="${empty monthlyTrend}">
                        <div class="rp-empty-chart">Chưa có dữ liệu hóa đơn trong khoảng ${fromMonth} → ${toMonth}.</div>
                    </c:when>
                    <c:otherwise>
                        <canvas id="financeTrendChart" aria-label="Biểu đồ doanh thu theo tháng"></canvas>
                    </c:otherwise>
                </c:choose>
            </div>
        </article>

        <article class="rp-chart-card">
            <h2>Cơ cấu chi phí &amp; nguồn thu</h2>
            <p class="rp-chart-sub">Phân bổ tiền phòng lưu trú, phí dịch vụ chăm sóc, phụ phí và chiết khấu.</p>
            <div class="rp-chart-wrap">
                <c:choose>
                    <c:when test="${invoiceCount == 0}">
                        <div class="rp-empty-chart">Chưa có cơ cấu chi phí để vẽ biểu đồ trong kỳ đã chọn.</div>
                    </c:when>
                    <c:otherwise>
                        <canvas id="costStructureChart" aria-label="Biểu đồ cơ cấu chi phí"></canvas>
                    </c:otherwise>
                </c:choose>
            </div>
            <div class="rp-pill-row">
                <span class="rp-pill">Tiền phòng: <fmt:formatNumber value="${roomFeeTotal}" type="number" maxFractionDigits="0"/> đ</span>
                <span class="rp-pill">Chăm sóc: <fmt:formatNumber value="${careFeeTotal}" type="number" maxFractionDigits="0"/> đ</span>
                <span class="rp-pill">Phụ phí: <fmt:formatNumber value="${additionalFeeTotal}" type="number" maxFractionDigits="0"/> đ</span>
            </div>
        </article>
    </section>

    <%-- SERVICE REVENUE BREAKDOWN --%>
    <section class="rp-section">
        <div class="rp-section-head">
            <h2>Doanh thu ước tính theo gói dịch vụ chăm sóc</h2>
            <small>Tổng hợp từ danh mục dịch vụ (<code>Services</code>) và hợp đồng đang hiệu lực</small>
        </div>
        <div class="workflow-table-wrap">
            <table class="workflow-table">
                <thead>
                <tr>
                    <th scope="col">Tên dịch vụ chăm sóc</th>
                    <th scope="col" class="rp-num">Đơn giá / tháng</th>
                    <th scope="col" class="rp-num">Hợp đồng đang dùng</th>
                    <th scope="col" class="rp-num">Doanh thu tháng dự kiến</th>
                    <th scope="col">Trạng thái</th>
                </tr>
                </thead>
                <tbody>
                <c:forEach items="${services}" var="svc">
                    <tr>
                        <th scope="row"><c:out value="${svc.name}"/></th>
                        <td class="rp-num"><fmt:formatNumber value="${svc.monthlyPrice}" type="number" maxFractionDigits="0"/> đ</td>
                        <td class="rp-num"><strong>${svc.subscriberCount}</strong></td>
                        <td class="rp-num"><strong><fmt:formatNumber value="${svc.monthlyRevenue}" type="number" maxFractionDigits="0"/> đ</strong></td>
                        <td><span class="workflow-status ${svc.active ? '' : 'status-muted'}">${svc.active ? 'Đang cung cấp' : 'Tạm ngưng'}</span></td>
                    </tr>
                </c:forEach>
                </tbody>
            </table>
        </div>
    </section>

    <%-- INVOICE & DEBT DETAIL TABLE WITH PAYMENT REMINDER ACTION --%>
    <section class="rp-section">
        <div class="rp-section-head">
            <h2>Chi tiết hóa đơn &amp; công nợ (${invoices.size()} hóa đơn)</h2>
            <small>Quản lý có thể gửi thông báo nhắc thanh toán trực tiếp cho người thân đối với các hóa đơn chưa đóng hoặc quá hạn.</small>
        </div>
        <c:choose>
            <c:when test="${empty invoices}">
                <p class="workflow-card">Không tìm thấy hóa đơn nào khớp bộ lọc hiện tại.</p>
            </c:when>
            <c:otherwise>
                <div class="workflow-table-wrap">
                    <table class="workflow-table">
                        <thead>
                        <tr>
                            <th scope="col">Hóa đơn / Hợp đồng</th>
                            <th scope="col">Cư dân &amp; Người thân</th>
                            <th scope="col">Kỳ / Hạn đóng</th>
                            <th scope="col" class="rp-num">Tiền phòng + Chăm sóc</th>
                            <th scope="col" class="rp-num">Tổng cộng</th>
                            <th scope="col" class="rp-num">Đã thu / Còn nợ</th>
                            <th scope="col">Trạng thái</th>
                            <th scope="col" class="rp-no-print">Thao tác</th>
                        </tr>
                        </thead>
                        <tbody>
                        <c:forEach items="${invoices}" var="inv">
                            <tr>
                                <th scope="row">
                                    <strong><c:out value="${inv.invoiceCode}"/></strong>
                                    <br><small><c:out value="${inv.contractCode}"/></small>
                                </th>
                                <td>
                                    <c:out value="${inv.elderlyName}"/>
                                    <br><small>Người thân: <c:out value="${inv.familyName}"/><c:if test="${not empty inv.familyPhone}"> · <c:out value="${inv.familyPhone}"/></c:if></small>
                                </td>
                                <td>
                                    <fmt:formatDate value="${inv.billingMonth}" pattern="MM/yyyy"/>
                                    <br><small>Hạn: <fmt:formatDate value="${inv.dueDate}" pattern="dd/MM/yyyy"/></small>
                                </td>
                                <td class="rp-num">
                                    <fmt:formatNumber value="${inv.roomFee}" type="number" maxFractionDigits="0"/> đ
                                    <br><small>+ <fmt:formatNumber value="${inv.careFee}" type="number" maxFractionDigits="0"/> đ</small>
                                </td>
                                <td class="rp-num"><strong><fmt:formatNumber value="${inv.totalAmount}" type="number" maxFractionDigits="0"/> đ</strong></td>
                                <td class="rp-num">
                                    <fmt:formatNumber value="${inv.paidAmount}" type="number" maxFractionDigits="0"/> đ
                                    <c:if test="${inv.remainingAmount > 0}">
                                        <br><small style="color:#8f2d22">Nợ: <fmt:formatNumber value="${inv.remainingAmount}" type="number" maxFractionDigits="0"/> đ</small>
                                    </c:if>
                                </td>
                                <td>
                                    <span class="workflow-status ${inv.effectiveStatus == 'PAID' ? 'vc-status-live' : inv.effectiveStatus == 'OVERDUE' ? 'vc-status-danger' : 'status-warn'}">
                                        <c:out value="${inv.statusLabel}"/>
                                    </span>
                                </td>
                                <td class="rp-no-print">
                                    <c:choose>
                                        <c:when test="${inv.canRemind}">
                                            <form method="post" action="${rRoot}/finance" style="display:inline">
                                                <input type="hidden" name="csrf" value="${csrf}">
                                                <input type="hidden" name="action" value="remind">
                                                <input type="hidden" name="invoiceId" value="${inv.id}">
                                                <input type="hidden" name="from" value="<c:out value='${fromMonth}'/>">
                                                <input type="hidden" name="to" value="<c:out value='${toMonth}'/>">
                                                <input type="hidden" name="status" value="<c:out value='${selectedStatus}'/>">
                                                <input type="hidden" name="q" value="<c:out value='${searchQuery}'/>">
                                                <button class="button button-small button-outline" type="submit">Nhắc thanh toán</button>
                                            </form>
                                        </c:when>
                                        <c:otherwise><small style="color:var(--muted)">Đã hoàn tất</small></c:otherwise>
                                    </c:choose>
                                </td>
                            </tr>
                        </c:forEach>
                        </tbody>
                    </table>
                </div>
            </c:otherwise>
        </c:choose>
    </section>
</main>

<script id="trend-data" type="application/json">${trendChartJson}</script>
<script id="cost-data" type="application/json">${costChartJson}</script>
<script src="https://cdn.jsdelivr.net/npm/chart.js@4.4.3/dist/chart.umd.min.js"></script>
<script>
(function () {
    if (typeof window.Chart !== 'function') { return; }
    var trend = JSON.parse(document.getElementById('trend-data').textContent || '{}');
    var trendEl = document.getElementById('financeTrendChart');
    if (trendEl && trend.labels && trend.labels.length) {
        new window.Chart(trendEl, {
            type: 'bar',
            data: {
                labels: trend.labels,
                datasets: [
                    { label: 'Tổng hóa đơn', data: trend.billed, backgroundColor: '#9fb8a5', borderRadius: 6 },
                    { label: 'Thực thu', data: trend.collected, backgroundColor: '#203b2e', borderRadius: 6 },
                    { label: 'Chưa thu', data: trend.unpaid, backgroundColor: '#c98a1c', borderRadius: 6 }
                ]
            },
            options: {
                responsive: true, maintainAspectRatio: false,
                plugins: { legend: { position: 'bottom' } },
                scales: { y: { beginAtZero: true } }
            }
        });
    }
    var cost = JSON.parse(document.getElementById('cost-data').textContent || '{}');
    var costEl = document.getElementById('costStructureChart');
    if (costEl && cost.values && cost.values.some(function (v) { return v > 0; })) {
        new window.Chart(costEl, {
            type: 'doughnut',
            data: {
                labels: cost.labels,
                datasets: [{
                    data: cost.values,
                    backgroundColor: ['#203b2e', '#4c7c61', '#c98a1c', '#a12d22'],
                    borderWidth: 2, borderColor: '#fffdf8'
                }]
            },
            options: {
                responsive: true, maintainAspectRatio: false,
                plugins: { legend: { position: 'bottom' } }
            }
        });
    }
})();
</script>
</body>
</html>
