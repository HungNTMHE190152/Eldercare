<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" session="false" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fn" uri="jakarta.tags.functions" %>
<c:set var="availCount" value="0"/>
<c:set var="reservedCount" value="0"/>
<c:set var="occupiedCount" value="0"/>
<c:forEach items="${beds}" var="b">
    <c:if test="${b.status == 'AVAILABLE' and not b.maintenanceReported}"><c:set var="availCount" value="${availCount + 1}"/></c:if>
    <c:if test="${b.status == 'RESERVED'}"><c:set var="reservedCount" value="${reservedCount + 1}"/></c:if>
    <c:if test="${b.status == 'OCCUPIED'}"><c:set var="occupiedCount" value="${occupiedCount + 1}"/></c:if>
</c:forEach>
<!doctype html>
<html lang="vi">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>Phòng và giường | ElderCare</title>
    <%@ include file="stylesheet.jspf" %>
</head>
<body class="adm-body" id="top">
    <%@ include file="admission-header.jspf" %>
    <main class="shell adm-main">
        <section class="adm-page-head">
            <div>
                <p class="eyebrow">Dành cho quản lý</p>
                <h1>Danh mục phòng và giường</h1>
                <p class="adm-page-sub">Bổ sung phòng/giường trống để Nhân viên tiếp nhận giữ chỗ cho hồ sơ đã duyệt.</p>
            </div>
            <div class="adm-head-actions">
                <a class="button button-outline" href="${pageContext.request.contextPath}/equipment">Quản lý thiết bị</a>
                <button type="button" class="button" id="open-add-bed-modal">
                    <svg class="adm-icon" viewBox="0 0 24 24" aria-hidden="true"><path d="M12 5v14M5 12h14"/></svg>
                    Thêm giường mới
                </button>
                <a class="button button-outline" href="${pageContext.request.contextPath}/admissions">← Danh sách hồ sơ</a>
            </div>
        </section>

        <div class="adm-kpi-grid adm-kpi-grid--4" style="margin-top:1.15rem;">
            <div class="adm-kpi"><span>Tổng số giường</span><strong>${fn:length(beds)}</strong></div>
            <div class="adm-kpi adm-kpi--accent"><span>Còn trống</span><strong>${availCount}</strong></div>
            <div class="adm-kpi adm-kpi--warn"><span>Đang giữ chỗ</span><strong>${reservedCount}</strong></div>
            <div class="adm-kpi"><span>Đang sử dụng</span><strong>${occupiedCount}</strong></div>
        </div>

        <c:if test="${not empty error}">
            <p class="adm-callout adm-callout--error" role="alert"><c:out value="${error}"/></p>
        </c:if>

        <section class="adm-stack" style="margin-top:1.15rem;">
                <c:choose>
                    <c:when test="${empty beds}">
                        <div class="adm-empty-card" style="margin-top:0;">Chưa có giường nào trong danh mục.</div>
                    </c:when>
                    <c:otherwise>
                        <section class="adm-filter-card" style="margin-top:0;" aria-label="Lọc danh mục phòng và giường">
                            <div class="adm-inv-filters">
                                <div class="adm-search-box">
                                    <svg class="adm-icon adm-icon--sm" viewBox="0 0 24 24" aria-hidden="true"><circle cx="11" cy="11" r="7"/><path d="M21 21l-4.35-4.35"/></svg>
                                    <input type="search" id="inv-q" placeholder="Tìm phòng, giường, cư dân..." aria-label="Tìm nhanh phòng giường">
                                </div>
                                <select class="adm-filter-select" id="inv-building" aria-label="Lọc theo tòa nhà">
                                    <option value="">Tất cả tòa nhà</option>
                                    <c:set var="seenBuildings" value="|"/>
                                    <c:forEach items="${beds}" var="b">
                                        <c:set var="bToken" value="|${b.building}|"/>
                                        <c:if test="${not fn:contains(seenBuildings, bToken)}">
                                            <option value="${fn:escapeXml(b.building)}"><c:out value="${b.building}"/></option>
                                            <c:set var="seenBuildings" value="${seenBuildings}${b.building}|"/>
                                        </c:if>
                                    </c:forEach>
                                </select>
                                <select class="adm-filter-select" id="inv-tier" aria-label="Lọc theo phân hạng">
                                    <option value="">Tất cả hạng phòng</option>
                                    <option value="STANDARD">Tiêu chuẩn (Standard)</option>
                                    <option value="DELUXE">Cao cấp (Deluxe)</option>
                                    <option value="LUXURY">Hạng sang (Luxury)</option>
                                </select>
                                <select class="adm-filter-select" id="inv-status" aria-label="Lọc theo trạng thái">
                                    <option value="">Tất cả trạng thái</option>
                                    <option value="AVAILABLE">Còn trống</option>
                                    <option value="RESERVED">Đang giữ chỗ</option>
                                    <option value="OCCUPIED">Đang sử dụng</option>
                                    <option value="WAITING_REPAIR">Chờ sửa chữa</option>
                                </select>
                                <button type="button" class="button button-outline" id="inv-reset">Đặt lại</button>
                            </div>
                            <div class="adm-filter-meta">
                                <span id="inv-count">Hiển thị <strong>${fn:length(beds)}</strong> / ${fn:length(beds)} giường</span>
                            </div>
                        </section>

                        <div class="adm-table-wrap" style="margin-top:0;">
                            <table class="adm-table" id="inv-table" style="min-width:46rem;">
                                <thead>
                                    <tr>
                                        <th scope="col">Vị trí phòng</th>
                                        <th scope="col">Giường</th>
                                        <th scope="col">Loại phòng</th>
                                        <th scope="col">Trạng thái</th>
                                        <th scope="col">Cư dân đang ở / giữ chỗ</th>
                                    </tr>
                                </thead>
                                <tbody>
                                    <c:forEach items="${beds}" var="bed">
                                        <c:set var="btone" value="${bed.maintenanceReported ? 'amber' : bed.status == 'AVAILABLE' ? 'success' : bed.status == 'RESERVED' ? 'amber' : bed.status == 'OCCUPIED' ? 'teal' : 'neutral'}"/>
                                        <tr data-inv-row
                                            data-building="${fn:escapeXml(bed.building)}"
                                            data-tier="${fn:escapeXml(bed.quality)}"
                                            data-status="${bed.maintenanceReported ? 'WAITING_REPAIR' : fn:escapeXml(bed.status)}"
                                            data-search="${fn:escapeXml(fn:toLowerCase(bed.building))} ${bed.floor} ${fn:escapeXml(fn:toLowerCase(bed.room))} ${fn:escapeXml(fn:toLowerCase(bed.bed))} ${fn:escapeXml(fn:toLowerCase(bed.roomTypeVi))} ${fn:escapeXml(fn:toLowerCase(bed.occupantName))}">
                                            <td>
                                                <span class="adm-room-main-line">Phòng <c:out value="${bed.room}"/></span>
                                                <span class="adm-room-sub-line"><c:out value="${bed.building}"/> · Tầng ${bed.floor}</span>
                                            </td>
                                            <td><span class="adm-id-chip"><c:out value="${bed.bed}"/></span></td>
                                            <td>
                                                <span class="adm-room-main-line"><c:out value="${bed.roomTierLine}" default="${bed.roomTypeVi}"/></span>
                                                <c:if test="${not empty bed.roomBedLine}"><span class="adm-room-sub-line"><c:out value="${bed.roomBedLine}"/></span></c:if>
                                            </td>
                                            <td>
                                                <span class="status-badge status-badge--${btone}">
                                                    <c:choose>
                                                        <c:when test="${bed.maintenanceReported}">Chờ sửa chữa</c:when>
                                                        <c:otherwise>${bed.status == 'AVAILABLE' ? 'Còn trống' : bed.status == 'RESERVED' ? 'Đang giữ chỗ' : bed.status == 'OCCUPIED' ? 'Đang sử dụng' : ''}
                                                            <c:if test="${bed.status != 'AVAILABLE' and bed.status != 'RESERVED' and bed.status != 'OCCUPIED'}"><c:out value="${bed.status}"/></c:if>
                                                        </c:otherwise>
                                                    </c:choose>
                                                </span>
                                            </td>
                                            <td>
                                                <c:choose>
                                                    <c:when test="${not empty bed.occupantName}">
                                                        <a class="adm-cell-name" href="${pageContext.request.contextPath}/admissions/${bed.requestId}"><c:out value="${bed.occupantName}"/></a>
                                                        <span class="adm-room-sub-line">Hồ sơ #${bed.requestId}<c:if test="${not empty bed.occupantGender}"> · <c:out value="${bed.occupantGender}"/></c:if><c:if test="${not empty bed.plannedEndVi}"> · đến ${bed.plannedEndVi}</c:if></span>
                                                    </c:when>
                                                    <c:otherwise><span class="adm-next-none">—</span></c:otherwise>
                                                </c:choose>
                                            </td>
                                        </tr>
                                    </c:forEach>
                                </tbody>
                            </table>
                        </div>
                        <div class="adm-empty-card" id="inv-empty" style="display:none; margin-top:0;">Không có giường nào khớp với bộ lọc hiện tại.</div>
                        <nav class="pagination" id="inv-pagination" aria-label="Phân trang phòng và giường" hidden>
                            <p id="inv-page-summary"></p>
                            <div class="pagination-controls">
                                <button type="button" class="button button-outline button-compact" id="inv-previous">← Trước</button>
                                <span class="pagination-current" id="inv-page-number" aria-live="polite"></span>
                                <button type="button" class="button button-outline button-compact" id="inv-next">Tiếp →</button>
                            </div>
                        </nav>
                    </c:otherwise>
                </c:choose>
        </section>
    </main>

    <dialog class="modal workflow-card" id="add-bed-modal" aria-labelledby="add-bed-title">
        <div class="modal-head">
            <h2 id="add-bed-title">Thêm giường mới</h2>
            <button type="button" class="modal-close" id="close-add-bed-modal" aria-label="Đóng">×</button>
        </div>
        <p class="adm-action-lead" style="margin-top:.35rem;">Chọn loại phòng và vị trí. Hệ thống tự tạo tầng và phòng nếu chưa tồn tại.</p>
        <c:if test="${not empty error}">
            <p class="adm-callout adm-callout--error" role="alert"><c:out value="${error}"/></p>
        </c:if>
        <form class="workflow-action" style="margin-top:.9rem;" method="post">
            <input type="hidden" name="csrf" value="${csrf}">
            <div class="workflow-fields">
                <label>Tòa nhà<input name="building" maxlength="100" placeholder="Ví dụ: Tòa B" value="<c:out value='${param.building}'/>" required></label>
                <label>Tầng<input name="floor" type="number" min="0" max="99" placeholder="1" value="<c:out value='${param.floor}'/>" required></label>
                <label>Số phòng<input name="room" maxlength="20" placeholder="B112" value="<c:out value='${param.room}'/>" required></label>
                <label>Số giường<input name="bed" maxlength="20" placeholder="G1" value="<c:out value='${param.bed}'/>" required></label>
                <label class="workflow-wide">Loại phòng<select name="roomType" required>
                    <option value="">Chọn loại phòng</option>
                    <c:forEach items="${roomTypes}" var="room"><option value="${room.id}" ${param.roomType == room.id ? 'selected' : ''}><c:out value="${room.labelVi}" default="${room.label}"/></option></c:forEach>
                </select></label>
            </div>
            <div class="adm-btn-row" style="margin-top:.5rem;">
                <button class="button" type="submit">Lưu giường mới</button>
                <button class="button button-outline" type="button" id="cancel-add-bed-modal">Hủy</button>
            </div>
        </form>
    </dialog>

    <%@ include file="admission-footer.jspf" %>
    <script>
        (function () {
            var addModal = document.getElementById('add-bed-modal');
            var openBtn = document.getElementById('open-add-bed-modal');
            var closeBtn = document.getElementById('close-add-bed-modal');
            var cancelBtn = document.getElementById('cancel-add-bed-modal');
            if (addModal && typeof addModal.showModal === 'function') {
                if (openBtn) { openBtn.addEventListener('click', function () { addModal.showModal(); }); }
                if (closeBtn) { closeBtn.addEventListener('click', function () { addModal.close(); }); }
                if (cancelBtn) { cancelBtn.addEventListener('click', function () { addModal.close(); }); }
                addModal.addEventListener('click', function (e) { if (e.target === addModal) { addModal.close(); } });
                <c:if test="${not empty error}">addModal.showModal();</c:if>
            }
            var qInput = document.getElementById('inv-q');
            var bSel = document.getElementById('inv-building');
            var tSel = document.getElementById('inv-tier');
            var sSel = document.getElementById('inv-status');
            var resetBtn = document.getElementById('inv-reset');
            var countEl = document.getElementById('inv-count');
            var emptyEl = document.getElementById('inv-empty');
            var pager = document.getElementById('inv-pagination');
            var rows = Array.prototype.slice.call(document.querySelectorAll('[data-inv-row]'));
            if (!rows.length) { return; }
            var page = 1;
            var pageSize = 10;
            var filteredRows = rows;

            function applyFilter() {
                var q = (qInput ? qInput.value : '').trim().toLowerCase();
                var b = bSel ? bSel.value : '';
                var t = tSel ? tSel.value : '';
                var s = sSel ? sSel.value : '';
                filteredRows = rows.filter(function (tr) {
                    var ok = (!b || tr.getAttribute('data-building') === b)
                        && (!t || tr.getAttribute('data-tier') === t)
                        && (!s || tr.getAttribute('data-status') === s)
                        && (!q || (tr.getAttribute('data-search') || '').indexOf(q) !== -1);
                    return ok;
                });
                var pages = Math.max(1, Math.ceil(filteredRows.length / pageSize));
                page = Math.min(page, pages);
                rows.forEach(function (tr) { tr.style.display = 'none'; });
                filteredRows.slice((page - 1) * pageSize, page * pageSize).forEach(function (tr) { tr.style.display = ''; });
                if (countEl) {
                    countEl.innerHTML = 'Tìm thấy <strong>' + filteredRows.length + '</strong> / ' + rows.length + ' giường';
                }
                if (emptyEl) {
                    emptyEl.style.display = filteredRows.length === 0 ? 'block' : 'none';
                }
                if (pager) {
                    pager.hidden = filteredRows.length <= pageSize;
                    document.getElementById('inv-page-summary').textContent = 'Trang ' + page + ' / ' + pages;
                    document.getElementById('inv-page-number').textContent = page + ' / ' + pages;
                    document.getElementById('inv-previous').disabled = page <= 1;
                    document.getElementById('inv-next').disabled = page >= pages;
                }
            }

            function updateFilter() {
                page = 1;
                applyFilter();
            }
            if (qInput) { qInput.addEventListener('input', updateFilter); }
            if (bSel) { bSel.addEventListener('change', updateFilter); }
            if (tSel) { tSel.addEventListener('change', updateFilter); }
            if (sSel) { sSel.addEventListener('change', updateFilter); }
            if (resetBtn) {
                resetBtn.addEventListener('click', function () {
                    if (qInput) { qInput.value = ''; }
                    if (bSel) { bSel.value = ''; }
                    if (tSel) { tSel.value = ''; }
                    if (sSel) { sSel.value = ''; }
                    updateFilter();
                });
            }
            document.getElementById('inv-previous').addEventListener('click', function () { page--; applyFilter(); });
            document.getElementById('inv-next').addEventListener('click', function () { page++; applyFilter(); });
            applyFilter();
        })();
    </script>
</body>
</html>
