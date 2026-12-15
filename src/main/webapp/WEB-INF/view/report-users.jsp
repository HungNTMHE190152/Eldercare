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
    <title>Báo cáo Người dùng &amp; Nhân sự | ElderCare</title>
    <%@ include file="stylesheet.jspf" %>
    <%@ include file="report-styles.jspf" %>
</head>
<body>
<%@ include file="app-header.jspf" %>
<main class="shell portal">
    <section class="portal-banner">
        <div>
            <p class="eyebrow">Mục 4.14 · Báo cáo thống kê cho Quản lý (Manager)</p>
            <h1>Báo cáo Người dùng, Cư dân &amp; Nhân sự</h1>
            <p>Tổng hợp phân bổ tài khoản theo vai trò, tình hình lưu trú, tỷ lệ xác minh người thân, hiệu suất ca làm việc và tiến độ chăm sóc.</p>
        </div>
        <div class="rp-header-actions">
            <a class="button portal-cta" href="${rRoot}/users?export=csv&amp;from=${fromDate}&amp;to=${toDate}&amp;role=${selectedRole}&amp;status=${selectedStatus}&amp;q=<c:out value='${searchQuery}'/>">Xuất Excel (CSV)</a>
            <button type="button" class="button button-outline" style="background:rgba(255,255,255,.14);color:#fff;border-color:rgba(255,255,255,.45)" onclick="window.print()">In báo cáo / PDF</button>
        </div>
    </section>

    <nav class="rp-nav-tabs" aria-label="Chuyển màn hình báo cáo">
        <a href="${rRoot}/finance">1. Tài chính &amp; Chi phí</a>
        <a href="${rRoot}/users" aria-current="page">2. Người dùng &amp; Nhân sự</a>
        <a href="${rRoot}/operations">3. Phòng giường &amp; Vận hành</a>
    </nav>

    <form method="get" action="${rRoot}/users" class="rp-filter-card">
        <div class="rp-filter-grid">
            <label>Từ ngày
                <input type="date" name="from" value="<c:out value='${fromDate}'/>">
            </label>
            <label>Đến ngày
                <input type="date" name="to" value="<c:out value='${toDate}'/>">
            </label>
            <label>Vai trò tài khoản
                <select name="role">
                    <option value="ALL" ${selectedRole == 'ALL' ? 'selected' : ''}>Tất cả vai trò</option>
                    <option value="Administrator" ${selectedRole == 'Administrator' ? 'selected' : ''}>Quản trị viên</option>
                    <option value="Manager" ${selectedRole == 'Manager' ? 'selected' : ''}>Quản lý</option>
                    <option value="Staff" ${selectedRole == 'Staff' ? 'selected' : ''}>Nhân viên</option>
                    <option value="Doctor" ${selectedRole == 'Doctor' ? 'selected' : ''}>Bác sĩ</option>
                    <option value="Family" ${selectedRole == 'Family' ? 'selected' : ''}>Người thân</option>
                    <option value="Elderly" ${selectedRole == 'Elderly' ? 'selected' : ''}>Cư dân</option>
                </select>
            </label>
            <label>Trạng thái / Tìm kiếm
                <div style="display:flex;gap:.4rem">
                    <select name="status" style="width:45%">
                        <option value="ALL" ${selectedStatus == 'ALL' ? 'selected' : ''}>Mọi TT</option>
                        <option value="ACTIVE" ${selectedStatus == 'ACTIVE' ? 'selected' : ''}>ACTIVE</option>
                        <option value="INACTIVE" ${selectedStatus == 'INACTIVE' ? 'selected' : ''}>INACTIVE</option>
                    </select>
                    <input type="search" name="q" maxlength="100" placeholder="Tên, email..." value="<c:out value='${searchQuery}'/>">
                </div>
            </label>
            <div class="rp-filter-actions">
                <button class="button button-small" type="submit">Lọc báo cáo</button>
                <a class="button button-small button-outline" href="${rRoot}/users">Đặt lại</a>
            </div>
        </div>
    </form>

    <%-- 5 KPI CARDS --%>
    <section class="rp-kpi-grid" aria-label="Chỉ số người dùng và nhân sự">
        <article class="rp-kpi">
            <span class="rp-kpi-label">Tổng tài khoản</span>
            <strong class="rp-kpi-value">${totalUsers}</strong>
            <span class="rp-kpi-sub">${activeUsers} hoạt động · ${inactiveUsers} khóa/ngưng · +${newUsersInRange} trong kỳ</span>
        </article>
        <article class="rp-kpi">
            <span class="rp-kpi-label">Cư dân lưu trú</span>
            <strong class="rp-kpi-value">${activeElderly} / ${totalElderly}</strong>
            <span class="rp-kpi-sub">${activeResidencies} hồ sơ đang ở · ${pendingElderly} chờ duyệt</span>
        </article>
        <article class="rp-kpi">
            <span class="rp-kpi-label">Xác minh người thân</span>
            <strong class="rp-kpi-value">${verifiedRate}%</strong>
            <span class="rp-kpi-sub">${verifiedRelationships}/${totalRelationships} đã xác minh · ${pendingRelationships} chờ</span>
        </article>
        <article class="rp-kpi ${taskCompletionRate < 70 and totalTasks > 0 ? 'is-warn' : ''}">
            <span class="rp-kpi-label">Hoàn thành công việc</span>
            <strong class="rp-kpi-value">${taskCompletionRate}%</strong>
            <span class="rp-kpi-sub">${completedTasks}/${totalTasks} việc · ${notCompletedTasks} chưa xong</span>
        </article>
        <article class="rp-kpi">
            <span class="rp-kpi-label">Kế hoạch &amp; Nhật ký</span>
            <strong class="rp-kpi-value">${activePlans} KH · ${publishedDiaries} NK</strong>
            <span class="rp-kpi-sub">Tổng ${totalPlans} kế hoạch · ${pendingDiaries} nhật ký chờ duyệt</span>
        </article>
    </section>

    <%-- 2 CHARTS --%>
    <section class="rp-charts" aria-label="Biểu đồ người dùng">
        <article class="rp-chart-card">
            <h2>Phân bổ người dùng theo vai trò</h2>
            <p class="rp-chart-sub">Số lượng tài khoản trên từng vai trò trong hệ thống và cơ cấu vị trí nhân viên.</p>
            <div class="rp-chart-wrap">
                <canvas id="roleDistChart" aria-label="Biểu đồ vai trò người dùng"></canvas>
            </div>
            <c:if test="${not empty staffByPosition}">
                <div class="rp-pill-row">
                    <c:forEach items="${staffByPosition}" var="pos">
                        <span class="rp-pill"><c:out value="${pos.positionLabel}"/>: ${pos.totalCount}</span>
                    </c:forEach>
                </div>
            </c:if>
        </article>

        <article class="rp-chart-card">
            <h2>Tài khoản mới đăng ký theo tháng</h2>
            <p class="rp-chart-sub">Biến động tạo tài khoản mới trong khoảng ${fromDate} → ${toDate}.</p>
            <div class="rp-chart-wrap">
                <canvas id="userGrowthChart" aria-label="Biểu đồ tài khoản mới theo tháng"></canvas>
            </div>
        </article>
    </section>

    <%-- STAFF PERFORMANCE TABLE --%>
    <section class="rp-section">
        <div class="rp-section-head">
            <h2>Hiệu suất nhân sự &amp; phân công chăm sóc (${staffPerformance.size()} nhân viên)</h2>
            <small>Thống kê ca trực (<code>ShiftAssignments</code>), công việc (<code>CareTasks</code>) và hỗ trợ gọi video trong kỳ lọc</small>
        </div>
        <div class="workflow-table-wrap">
            <table class="workflow-table">
                <thead>
                <tr>
                    <th scope="col">Nhân viên</th>
                    <th scope="col">Vị trí</th>
                    <th scope="col" class="rp-num">Ca trực</th>
                    <th scope="col" class="rp-num">Tổng việc</th>
                    <th scope="col" class="rp-num">Hoàn thành</th>
                    <th scope="col" class="rp-num">Chưa xong</th>
                    <th scope="col">Tỷ lệ hoàn thành</th>
                    <th scope="col" class="rp-num">Hỗ trợ Video Call</th>
                </tr>
                </thead>
                <tbody>
                <c:forEach items="${staffPerformance}" var="st">
                    <tr>
                        <th scope="row">
                            <c:out value="${st.fullName}"/>
                            <br><small><c:out value="${st.email}"/></small>
                        </th>
                        <td><span class="workflow-status"><c:out value="${st.positionLabel}"/></span></td>
                        <td class="rp-num">${st.shiftCount}</td>
                        <td class="rp-num"><strong>${st.totalTasks}</strong></td>
                        <td class="rp-num">${st.completedTasks}</td>
                        <td class="rp-num">${st.notCompletedTasks}</td>
                        <td>
                            <div class="rp-bar-cell">
                                <div class="rp-bar-track"><div class="rp-bar-fill ${st.completionRate < 60 and st.totalTasks > 0 ? 'is-danger' : st.completionRate < 85 and st.totalTasks > 0 ? 'is-warn' : ''}" style="width:${st.completionRate}%"></div></div>
                                <strong>${st.completionRate}%</strong>
                            </div>
                        </td>
                        <td class="rp-num">${st.videoCallCount}</td>
                    </tr>
                </c:forEach>
                </tbody>
            </table>
        </div>
    </section>

    <%-- RESIDENT SUMMARY TABLE --%>
    <section class="rp-section">
        <div class="rp-section-head">
            <h2>Báo cáo cư dân đang lưu trú (${residents.size()} hồ sơ)</h2>
            <small>Liên kết hồ sơ lưu trú, người thân đã xác minh, kế hoạch chăm sóc, nhật ký và kết nối gia đình</small>
        </div>
        <div class="workflow-table-wrap">
            <table class="workflow-table">
                <thead>
                <tr>
                    <th scope="col">Cư dân</th>
                    <th scope="col">Phòng / Giường</th>
                    <th scope="col">Trạng thái</th>
                    <th scope="col" class="rp-num">Người thân xác minh</th>
                    <th scope="col" class="rp-num">KH chăm sóc</th>
                    <th scope="col" class="rp-num">Nhật ký công bố</th>
                    <th scope="col" class="rp-num">Video Call xong</th>
                </tr>
                </thead>
                <tbody>
                <c:forEach items="${residents}" var="res">
                    <tr>
                        <th scope="row">
                            <c:out value="${res.fullName}"/>
                            <br><small><c:out value="${res.gender}"/> · Sinh <fmt:formatDate value="${res.dob}" pattern="dd/MM/yyyy"/></small>
                        </th>
                        <td><c:out value="${res.location}" default="Chưa xếp giường"/></td>
                        <td><span class="workflow-status ${res.status == 'ACTIVE' ? 'vc-status-live' : ''}">${res.statusLabel}</span></td>
                        <td class="rp-num">${res.verifiedFamilyCount}</td>
                        <td class="rp-num">${res.activePlanCount}</td>
                        <td class="rp-num">${res.publishedDiaryCount}</td>
                        <td class="rp-num">${res.completedVideoCalls}</td>
                    </tr>
                </c:forEach>
                </tbody>
            </table>
        </div>
    </section>

    <%-- FILTERED USER DIRECTORY --%>
    <section class="rp-section">
        <div class="rp-section-head">
            <h2>Danh sách tài khoản theo bộ lọc (${directory.size()} tài khoản)</h2>
            <small>Hiển thị toàn bộ tài khoản khớp tiêu chí vai trò, trạng thái và từ khóa tìm kiếm</small>
        </div>
        <div class="workflow-table-wrap">
            <table class="workflow-table">
                <thead>
                <tr>
                    <th scope="col">ID</th>
                    <th scope="col">Họ và tên</th>
                    <th scope="col">Email &amp; Điện thoại</th>
                    <th scope="col">Vai trò</th>
                    <th scope="col">Vị trí</th>
                    <th scope="col">Trạng thái</th>
                    <th scope="col">Ngày tạo</th>
                </tr>
                </thead>
                <tbody>
                <c:forEach items="${directory}" var="u">
                    <tr>
                        <td>#${u.id}</td>
                        <th scope="row"><c:out value="${u.fullName}"/></th>
                        <td>
                            <c:out value="${u.email}"/>
                            <c:if test="${not empty u.phone}"><br><small><c:out value="${u.phone}"/></small></c:if>
                        </td>
                        <td><span class="workflow-status"><c:out value="${u.roleLabel}"/></span></td>
                        <td><c:out value="${u.positionLabel}"/></td>
                        <td><span class="workflow-status ${u.status == 'ACTIVE' ? '' : 'vc-status-danger'}"><c:out value="${u.status}"/></span></td>
                        <td><fmt:formatDate value="${u.createdAt}" pattern="dd/MM/yyyy HH:mm"/></td>
                    </tr>
                </c:forEach>
                </tbody>
            </table>
        </div>
    </section>
</main>

<script id="role-data" type="application/json">${roleChartJson}</script>
<script id="growth-data" type="application/json">${growthChartJson}</script>
<script src="https://cdn.jsdelivr.net/npm/chart.js@4.4.3/dist/chart.umd.min.js"></script>
<script>
(function () {
    if (typeof window.Chart !== 'function') { return; }
    var roleData = JSON.parse(document.getElementById('role-data').textContent || '{}');
    var roleEl = document.getElementById('roleDistChart');
    if (roleEl && roleData.labels && roleData.labels.length) {
        new window.Chart(roleEl, {
            type: 'doughnut',
            data: {
                labels: roleData.labels,
                datasets: [{
                    data: roleData.values,
                    backgroundColor: ['#203b2e', '#4c7c61', '#7ea38c', '#c98a1c', '#5b7aa6', '#a12d22'],
                    borderWidth: 2, borderColor: '#fffdf8'
                }]
            },
            options: { responsive: true, maintainAspectRatio: false, plugins: { legend: { position: 'bottom' } } }
        });
    }
    var growth = JSON.parse(document.getElementById('growth-data').textContent || '{}');
    var growthEl = document.getElementById('userGrowthChart');
    if (growthEl && growth.labels && growth.labels.length) {
        new window.Chart(growthEl, {
            type: 'bar',
            data: {
                labels: growth.labels,
                datasets: [{ label: 'Tài khoản mới', data: growth.values, backgroundColor: '#203b2e', borderRadius: 6 }]
            },
            options: {
                responsive: true, maintainAspectRatio: false,
                plugins: { legend: { position: 'bottom' } },
                scales: { y: { beginAtZero: true, ticks: { precision: 0 } } }
            }
        });
    }
})();
</script>
</body>
</html>
