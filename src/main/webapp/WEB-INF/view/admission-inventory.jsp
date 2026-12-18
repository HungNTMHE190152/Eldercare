<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" session="false" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fmt" uri="jakarta.tags.fmt" %>
<%@ taglib prefix="fn" uri="jakarta.tags.functions" %>
<fmt:setLocale value="vi_VN"/>
<c:set var="availCount" value="0"/>
<c:set var="reservedCount" value="0"/>
<c:set var="occupiedCount" value="0"/>
<c:set var="maintCount" value="0"/>
<c:set var="repairCount" value="0"/>
<c:forEach items="${beds}" var="b">
    <c:if test="${b.status == 'AVAILABLE' and not b.maintenanceReported}"><c:set var="availCount" value="${availCount + 1}"/></c:if>
    <c:if test="${b.status == 'RESERVED'}"><c:set var="reservedCount" value="${reservedCount + 1}"/></c:if>
    <c:if test="${b.status == 'OCCUPIED'}"><c:set var="occupiedCount" value="${occupiedCount + 1}"/></c:if>
    <c:if test="${b.status == 'MAINTENANCE'}"><c:set var="maintCount" value="${maintCount + 1}"/></c:if>
    <c:if test="${b.maintenanceReported}"><c:set var="repairCount" value="${repairCount + 1}"/></c:if>
</c:forEach>
<!doctype html>
<html lang="vi">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>Cài đặt quy mô &amp; Giá phòng | ElderCare</title>
    <%@ include file="stylesheet.jspf" %>
</head>
<body class="adm-body" id="top">
    <%@ include file="admission-header.jspf" %>
    <main class="shell adm-main adm-inventory">
        <section class="adm-page-head">
            <div>
                <p class="eyebrow">Cài đặt hệ thống · Quản lý</p>
                <h1>Quy mô viện dưỡng lão &amp; Giá phòng</h1>
                <p class="adm-page-sub">Quản lý cấu trúc Tòa nhà · Tầng · Phòng · Giường và điều chỉnh đơn giá từng hạng phòng.</p>
            </div>
            <div class="adm-head-actions">
                <a class="button button-outline" href="${pageContext.request.contextPath}/equipment">Quản lý thiết bị</a>
                <button type="button" class="button" id="open-add-bed-modal">
                    <svg class="adm-icon" viewBox="0 0 24 24" aria-hidden="true"><path d="M12 5v14M5 12h14"/></svg>
                    Thêm phòng / giường
                </button>
                <a class="button button-outline" href="${pageContext.request.contextPath}/admissions">← Danh sách hồ sơ</a>
            </div>
        </section>

        <section class="adm-stat-grid" style="margin-top:1.15rem;" aria-label="Thống kê quy mô viện dưỡng lão">
            <div class="adm-stat-card" style="cursor:default;">
                <div>
                    <span class="adm-stat-label">Số tòa nhà</span>
                    <strong class="adm-stat-num">${scale.buildingCount}</strong>
                </div>
                <span class="adm-stat-icon" aria-hidden="true">
                    <svg class="adm-icon" viewBox="0 0 24 24"><path d="M3 21h18M5 21V5l7-2v18M19 21V9l-7-2"/></svg>
                </span>
            </div>
            <div class="adm-stat-card" style="cursor:default;">
                <div>
                    <span class="adm-stat-label">Số tầng</span>
                    <strong class="adm-stat-num">${scale.floorCount}</strong>
                </div>
                <span class="adm-stat-icon" aria-hidden="true">
                    <svg class="adm-icon" viewBox="0 0 24 24"><path d="M4 6h16M4 12h16M4 18h16"/></svg>
                </span>
            </div>
            <div class="adm-stat-card" style="cursor:default;">
                <div>
                    <span class="adm-stat-label">Tổng số phòng</span>
                    <strong class="adm-stat-num">${scale.roomCount}</strong>
                </div>
                <span class="adm-stat-icon" aria-hidden="true">
                    <svg class="adm-icon" viewBox="0 0 24 24"><rect x="4" y="4" width="16" height="16" rx="2"/><path d="M9 4v16M4 12h5"/></svg>
                </span>
            </div>
            <div class="adm-stat-card adm-stat-card--success" style="cursor:default;">
                <div>
                    <span class="adm-stat-label">Giường trống / Tổng</span>
                    <strong class="adm-stat-num">${availCount} / ${scale.bedCount}</strong>
                </div>
                <span class="adm-stat-icon" aria-hidden="true">
                    <svg class="adm-icon" viewBox="0 0 24 24"><path d="M3 18V6m0 9h18v3M3 11h6v4m0-5h9a3 3 0 0 1 3 3v2"/></svg>
                </span>
            </div>
        </section>

        <div style="margin-top:1rem;">
            <nav class="adm-mode-tabs" aria-label="Chế độ cài đặt quy mô và giá">
                <a class="adm-mode-btn ${activeTab != 'pricing' ? 'is-active' : ''}" href="${pageContext.request.contextPath}/admissions/inventory">Sơ đồ Tòa · Tầng · Phòng (${scale.bedCount} giường)</a>
                <a class="adm-mode-btn ${activeTab == 'pricing' ? 'is-active' : ''}" href="${pageContext.request.contextPath}/admissions/inventory?tab=pricing">Cài đặt giá loại phòng (${fn:length(roomTypes)})</a>
                <a class="adm-mode-btn" href="${pageContext.request.contextPath}/admissions/transfers">Yêu cầu chuyển giường<c:if test="${openTransferCount > 0}"> (${openTransferCount})</c:if></a>
            </nav>
        </div>

        <c:if test="${not empty notice}">
            <p class="adm-callout adm-callout--ok" role="status"><c:out value="${notice}"/></p>
        </c:if>
        <c:if test="${not empty error}">
            <p class="adm-callout adm-callout--error" role="alert"><c:out value="${error}"/></p>
        </c:if>

        <c:choose>
            <c:when test="${activeTab == 'pricing'}">
                <section class="adm-stack" style="margin-top:1.15rem;">
                    <p class="adm-callout adm-callout--ok" style="margin-top:0;">
                        <strong>Cài đặt đơn giá theo loại phòng</strong>
                        Giá mới áp dụng cho bảng giá công khai, hồ sơ đăng ký mới và hợp đồng chưa lập; các hợp đồng đã duyệt giữ nguyên đơn giá đã ký.
                    </p>
                    <div class="adm-table-wrap" style="margin-top:0;">
                        <table class="adm-table" style="min-width:54rem;">
                            <thead>
                                <tr>
                                    <th scope="col">Loại phòng</th>
                                    <th scope="col">Quy mô</th>
                                    <th scope="col">Mô tả hiển thị</th>
                                    <th scope="col">Đơn giá / tháng (₫) &amp; Lưu</th>
                                </tr>
                            </thead>
                            <tbody>
                                <c:forEach items="${roomTypes}" var="rt">
                                    <c:set var="priceVal" value="${rt.price.longValue()}"/>
                                    <tr>
                                        <td>
                                            <span class="adm-room-main-line"><c:out value="${rt.labelVi}" default="${rt.label}"/></span>
                                            <span class="adm-room-sub-line"><c:out value="${rt.qualityKey}"/> · <fmt:formatNumber value="${rt.price}"/> ₫/tháng</span>
                                        </td>
                                        <td>
                                            <span class="adm-room-main-line">${rt.roomCount} phòng</span>
                                            <span class="adm-room-sub-line">Trống ${rt.availableBeds} / ${rt.totalBeds} giường</span>
                                        </td>
                                        <td colspan="2">
                                            <form class="adm-price-form" method="post">
                                                <input type="hidden" name="csrf" value="${csrf}">
                                                <input type="hidden" name="action" value="updatePrice">
                                                <input type="hidden" name="roomTypeId" value="${rt.id}">
                                                <input class="adm-price-desc" style="flex:1 1 16rem;" name="description" maxlength="500"
                                                       value="<c:out value='${rt.description}'/>" placeholder="Mô tả tiện nghi phòng..." aria-label="Mô tả ${fn:escapeXml(rt.labelVi)}">
                                                <input type="number" name="price" min="1000" max="1000000000" step="50000"
                                                       value="${priceVal}" required aria-label="Đơn giá tháng ${fn:escapeXml(rt.labelVi)}">
                                                <button type="submit" class="button button-small">Lưu giá</button>
                                            </form>
                                        </td>
                                    </tr>
                                </c:forEach>
                            </tbody>
                        </table>
                    </div>
                </section>
            </c:when>
            <c:otherwise>
        <section class="adm-stack" style="margin-top:1.15rem;">
                <c:choose>
                    <c:when test="${empty beds}">
                        <div class="adm-empty-card" style="margin-top:0;">Chưa có giường nào trong danh mục.</div>
                    </c:when>
                    <c:otherwise>
                        <section class="adm-filter-card" style="margin-top:0;" aria-label="Lọc sơ đồ và danh mục phòng giường">
                            <div class="adm-inv-filters">
                                <div class="adm-search-box">
                                    <svg class="adm-icon adm-icon--sm" viewBox="0 0 24 24" aria-hidden="true"><circle cx="11" cy="11" r="7"/><path d="M21 21l-4.35-4.35"/></svg>
                                    <input type="search" id="inv-q" placeholder="Tìm phòng, giường, tên người già..." aria-label="Tìm nhanh phòng giường">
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
                                    <option value="AVAILABLE">Còn giường trống</option>
                                    <option value="RESERVED">Đang giữ chỗ</option>
                                    <option value="OCCUPIED">Đang sử dụng</option>
                                    <option value="MAINTENANCE">Đang bảo trì</option>
                                    <option value="WAITING_REPAIR">Chờ sửa chữa</option>
                                </select>
                                <button type="button" class="button button-outline" id="inv-reset">Đặt lại</button>
                            </div>
                            <div class="adm-scale-toolbar">
                                <div class="adm-legend" aria-label="Lọc nhanh theo trạng thái giường">
                                    <button type="button" class="adm-legend-btn is-active" data-status-pill="">Tất cả (${scale.bedCount})</button>
                                    <button type="button" class="adm-legend-btn" data-status-pill="AVAILABLE"><span class="adm-dot adm-dot--avail"></span>Giường trống (${availCount})</button>
                                    <button type="button" class="adm-legend-btn" data-status-pill="OCCUPIED"><span class="adm-dot adm-dot--occupied"></span>Đang ở (${occupiedCount})</button>
                                    <button type="button" class="adm-legend-btn" data-status-pill="RESERVED"><span class="adm-dot adm-dot--reserved"></span>Đang giữ chỗ (${reservedCount})</button>
                                    <c:if test="${maintCount > 0}">
                                        <button type="button" class="adm-legend-btn" data-status-pill="MAINTENANCE">Bảo trì (${maintCount})</button>
                                    </c:if>
                                    <c:if test="${repairCount > 0}">
                                        <button type="button" class="adm-legend-btn" data-status-pill="WAITING_REPAIR">Chờ sửa chữa (${repairCount})</button>
                                    </c:if>
                                </div>
                                <div class="adm-filter-meta" style="margin:0; padding-top:0; gap:.6rem;">
                                    <span id="inv-count">Hiển thị <strong>${fn:length(beds)}</strong> / ${fn:length(beds)} giường</span>
                                    <button type="button" class="adm-mini-add" id="scale-toggle-all" style="background:#fff; color:#334155; border-color:#cbd5e1;">Thu gọn tòa</button>
                                    <div class="adm-view-switch" role="tablist" aria-label="Chế độ xem">
                                        <button type="button" class="adm-view-btn is-active" data-inv-view="map">Sơ đồ phòng</button>
                                        <button type="button" class="adm-view-btn" data-inv-view="table">Bảng (${fn:length(beds)})</button>
                                    </div>
                                </div>
                            </div>
                        </section>

                        <c:if test="${not empty scale.buildings}">
                            <section class="adm-scale-grid" id="inv-scale-grid" aria-label="Cấu trúc tòa tầng phòng">
                                <c:forEach items="${scale.buildings}" var="bld">
                                    <fmt:formatNumber var="bldUsedPct" value="${bld.bedCount > 0 ? ((bld.occupiedCount + bld.reservedCount) * 100 / bld.bedCount) : 0}" maxFractionDigits="0" groupingUsed="false"/>
                                    <details class="adm-building-card" data-scale-building="${fn:escapeXml(bld.name)}" open>
                                        <summary class="adm-building-head">
                                            <div class="adm-building-title-row">
                                                <span class="adm-building-icon" aria-hidden="true">
                                                    <svg viewBox="0 0 24 24"><path d="M3 21h18M5 21V5l7-2v18M19 21V9l-7-2M9 9h.01M9 13h.01M9 17h.01M15 13h.01M15 17h.01"/></svg>
                                                </span>
                                                <div>
                                                    <h3><c:out value="${bld.name}"/></h3>
                                                    <span class="adm-building-sub">${fn:length(bld.floors)} tầng · ${bld.roomCount} phòng · ${bld.bedCount} giường</span>
                                                </div>
                                            </div>
                                            <div class="adm-building-stats">
                                                <span class="adm-stat-pill adm-stat-pill--avail">Trống ${bld.availCount}</span>
                                                <c:if test="${bld.occupiedCount > 0}">
                                                    <span class="adm-stat-pill adm-stat-pill--occ">Đang ở ${bld.occupiedCount}</span>
                                                </c:if>
                                                <c:if test="${bld.reservedCount > 0}">
                                                    <span class="adm-stat-pill adm-stat-pill--res">Giữ chỗ ${bld.reservedCount}</span>
                                                </c:if>
                                                <span class="adm-occ-wrap" title="Công suất sử dụng ${bld.occupiedCount + bld.reservedCount}/${bld.bedCount} giường">
                                                    <span class="adm-occ-bar"><span class="adm-occ-fill" style="width:${bldUsedPct}%;"></span></span>
                                                    <span>${bldUsedPct}%</span>
                                                </span>
                                                <svg class="adm-chevron" viewBox="0 0 24 24" aria-hidden="true"><path d="M6 9l6 6 6-6" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"/></svg>
                                            </div>
                                        </summary>
                                        <div class="adm-floor-list">
                                            <c:forEach items="${bld.floors}" var="fl">
                                                <div class="adm-floor-row" data-scale-floor>
                                                    <div class="adm-floor-head">
                                                        <div class="adm-floor-label">
                                                            <span class="adm-floor-badge">Tầng ${fl.floor}</span>
                                                            <span class="adm-room-sub-line" style="display:inline;">${fn:length(fl.rooms)} phòng · Trống <strong>${fl.availCount}/${fl.bedCount}</strong> giường<c:if test="${fl.occupiedCount > 0}"> · Đang ở ${fl.occupiedCount}</c:if><c:if test="${fl.reservedCount > 0}"> · Giữ chỗ ${fl.reservedCount}</c:if></span>
                                                        </div>
                                                        <button type="button" class="adm-mini-add"
                                                                data-prefill-building="${fn:escapeXml(bld.name)}"
                                                                data-prefill-floor="${fl.floor}">+ Thêm vào Tầng ${fl.floor}</button>
                                                    </div>
                                                    <c:choose>
                                                        <c:when test="${empty fl.rooms}">
                                                            <p class="adm-val-empty" style="margin:0; font-size:.82rem;">Chưa có phòng nào ở Tầng ${fl.floor}. Bấm <strong>+ Thêm vào Tầng ${fl.floor}</strong> để thêm số phòng và giường.</p>
                                                        </c:when>
                                                        <c:otherwise>
                                                            <div class="adm-floor-rooms">
                                                        <c:forEach items="${fl.rooms}" var="rm">
                                                            <c:set var="rmClass" value="${rm.total == 0 ? 'is-empty' : (rm.avail == rm.total ? 'is-avail' : rm.avail > 0 ? 'is-partial' : rm.reserved > 0 ? 'is-reserved' : (rm.maintenance > 0 and rm.occupied == 0) ? 'is-empty' : 'is-occupied')}"/>
                                                            <c:set var="rmBadgeTone" value="${rm.total == 0 ? 'neutral' : (rm.avail > 0 ? 'success' : rm.reserved > 0 ? 'amber' : (rm.maintenance > 0 and rm.occupied == 0) ? 'neutral' : 'teal')}"/>
                                                            <c:set var="rmStatuses" value="|"/>
                                                            <c:set var="rmSearchText" value="${fn:toLowerCase(rm.building)} ${rm.floor} ${fn:toLowerCase(rm.room)} ${fn:toLowerCase(rm.roomTierLine)} ${fn:toLowerCase(rm.roomBedLine)}"/>
                                                            <c:forEach items="${rm.beds}" var="rb">
                                                                <c:set var="rmStatuses" value="${rmStatuses}${rb.maintenanceReported and (rb.status == 'OCCUPIED' or rb.status == 'RESERVED') ? rb.status : rb.maintenanceReported ? 'WAITING_REPAIR' : rb.status}|${rb.maintenanceReported ? 'WAITING_REPAIR|' : ''}"/>
                                                                <c:set var="rmSearchText" value="${rmSearchText} ${fn:toLowerCase(rb.bed)} ${fn:toLowerCase(rb.bedCode)} ${fn:toLowerCase(rb.occupantName)}"/>
                                                            </c:forEach>
                                                            <div class="adm-scale-room ${rmClass}"
                                                                 data-scale-room
                                                                 data-building="${fn:escapeXml(rm.building)}"
                                                                 data-tier="${fn:escapeXml(rm.quality)}"
                                                                 data-statuses="${fn:escapeXml(rmStatuses)}"
                                                                 data-search="${fn:escapeXml(rmSearchText)}">
                                                                <div class="inv-room-heading">
                                                                    <div>
                                                                        <h4>Phòng <c:out value="${rm.room}"/></h4>
                                                                        <p><c:out value="${rm.roomTierLine}"/> · ${rm.total} giường</p>
                                                                    </div>
                                                                    <span class="inv-room-availability ${rm.avail > 0 ? 'has-space' : ''}">${rm.avail}/${rm.total} trống</span>
                                                                </div>
                                                                <div class="inv-bed-grid">
                                                                    <c:forEach items="${rm.beds}" var="rb">
                                                                        <c:set var="bedState" value="${rb.status == 'OCCUPIED' ? 'occupied' : rb.status == 'RESERVED' ? 'reserved' : rb.maintenanceReported ? 'maintenance' : rb.status == 'AVAILABLE' ? (not empty rb.heldTransferId ? 'proposed' : 'available') : 'maintenance'}"/>
                                                                        <c:set var="bedLink" value="${bedState == 'proposed' ? '/admissions/transfers' : (bedState == 'occupied' or bedState == 'reserved') ? '/admissions/' : ''}"/>
                                                                        <c:choose>
                                                                            <c:when test="${not empty bedLink}">
                                                                                <a class="inv-bed inv-bed--${bedState}" href="${pageContext.request.contextPath}${bedLink}${bedState == 'proposed' ? '' : rb.requestId}">
                                                                                    <%@ include file="inventory-bed-content.jspf" %>
                                                                                </a>
                                                                            </c:when>
                                                                            <c:otherwise>
                                                                                <div class="inv-bed inv-bed--${bedState}">
                                                                                    <%@ include file="inventory-bed-content.jspf" %>
                                                                                </div>
                                                                            </c:otherwise>
                                                                        </c:choose>
                                                                    </c:forEach>
                                                                    <c:if test="${empty rm.beds}"><p class="inv-room-empty">Chưa có giường. Chọn Quản lý để thêm giường.</p></c:if>
                                                                </div>
                                                                <div class="inv-room-bottom">
                                                                    <span><strong><fmt:formatNumber value="${rm.monthlyPrice}"/> ₫</strong><small>/ tháng</small></span>
                                                                    <button type="button" class="inv-manage" data-manage-room="${rm.roomId}" aria-label="Quản lý phòng ${fn:escapeXml(rm.room)}" aria-haspopup="dialog" aria-controls="manage-room-modal-${rm.roomId}">Quản lý <svg class="adm-icon" viewBox="0 0 24 24" aria-hidden="true"><path d="m9 6 6 6-6 6"/></svg></button>
                                                                </div>
                                                            </div>
                                                        </c:forEach>
                                                    </div>
                                                        </c:otherwise>
                                                    </c:choose>
                                                </div>
                                            </c:forEach>
                                        </div>
                                    </details>
                                </c:forEach>
                            </section>
                        </c:if>

                        <div class="adm-table-wrap" id="inv-table-wrap" style="margin-top:0; display:none;">
                            <table class="adm-table" id="inv-table" style="min-width:54rem;">
                                <thead>
                                    <tr>
                                        <th scope="col">Mã định danh</th>
                                        <th scope="col">Vị trí phòng</th>
                                        <th scope="col">Giường</th>
                                        <th scope="col">Loại phòng</th>
                                        <th scope="col">Trạng thái</th>
                                        <th scope="col">Người già đang ở / giữ chỗ</th>
                                        <th scope="col">Quản lý</th>
                                    </tr>
                                </thead>
                                <tbody>
                                    <c:forEach items="${beds}" var="bed">
                                        <c:set var="btone" value="${bed.maintenanceReported ? 'amber' : bed.status == 'AVAILABLE' ? 'success' : bed.status == 'RESERVED' ? 'amber' : bed.status == 'OCCUPIED' ? 'teal' : 'neutral'}"/>
                                        <tr data-inv-row
                                            data-building="${fn:escapeXml(bed.building)}"
                                            data-tier="${fn:escapeXml(bed.quality)}"
                                            data-status="${fn:escapeXml(bed.status)}"
                                            data-maintenance-reported="${bed.maintenanceReported}"
                                            data-search="${fn:escapeXml(fn:toLowerCase(bed.building))} ${bed.floor} ${fn:escapeXml(fn:toLowerCase(bed.room))} ${fn:escapeXml(fn:toLowerCase(bed.bed))} ${fn:escapeXml(fn:toLowerCase(bed.bedCode))} ${fn:escapeXml(fn:toLowerCase(bed.roomTypeVi))} ${fn:escapeXml(fn:toLowerCase(bed.occupantName))}">
                                            <td><code class="adm-bed-id-code"><c:out value="${bed.bedCode}"/></code></td>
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
                                                        <c:when test="${bed.maintenanceReported}">${bed.status == 'OCCUPIED' ? 'Đang sử dụng · Chờ sửa chữa' : bed.status == 'RESERVED' ? 'Đang giữ chỗ · Chờ sửa chữa' : 'Chờ sửa chữa'}</c:when>
                                                        <c:otherwise>${bed.status == 'AVAILABLE' ? (not empty bed.heldTransferId ? 'Đề xuất đổi' : 'Còn trống') : bed.status == 'RESERVED' ? 'Đang giữ chỗ' : bed.status == 'OCCUPIED' ? 'Đang sử dụng' : bed.status == 'MAINTENANCE' ? 'Bảo trì' : bed.status}
                                                        </c:otherwise>
                                                    </c:choose>
                                                </span>
                                            </td>
                                            <td>
                                                <c:choose>
                                                    <c:when test="${not empty bed.occupantName}">
                                                        <a class="adm-cell-name" href="${pageContext.request.contextPath}/admissions/${bed.requestId}"><c:out value="${bed.occupantName}"/></a>
                                                        <span class="adm-room-sub-line">Hồ sơ <c:out value="${bed.admissionCode}" default="HS-${bed.requestId}"/><c:if test="${not empty bed.occupantGender}"> · <c:out value="${bed.occupantGender}"/></c:if><c:if test="${not empty bed.plannedEndVi}"> · đến ${bed.plannedEndVi}</c:if></span>
                                                    </c:when>
                                                    <c:otherwise><span class="adm-next-none">—</span></c:otherwise>
                                                </c:choose>
                                            </td>
                                            <td>
                                                <button type="button" class="button button-outline button-small" data-manage-room="${bed.roomId}">Sửa phòng / Giường</button>
                                            </td>
                                        </tr>
                                    </c:forEach>
                                </tbody>
                            </table>
                        </div>
                        <nav class="pagination" id="inv-pagination" aria-label="Phân trang phòng và giường" hidden>
                            <p id="inv-page-summary"></p>
                            <div class="pagination-controls">
                                <button type="button" class="button button-outline button-compact" id="inv-previous">← Trước</button>
                                <span class="pagination-current" id="inv-page-number" aria-live="polite"></span>
                                <button type="button" class="button button-outline button-compact" id="inv-next">Tiếp →</button>
                            </div>
                        </nav>
                        <div class="adm-empty-card" id="inv-empty" style="display:none; margin-top:0;">Không có phòng hoặc giường nào khớp với bộ lọc hiện tại.</div>
                    </c:otherwise>
                </c:choose>
        </section>
            </c:otherwise>
        </c:choose>
    </main>

    <dialog class="modal workflow-card" id="add-bed-modal" aria-labelledby="add-bed-title">
        <div class="modal-head">
            <h2 id="add-bed-title">Thêm giường mới</h2>
            <button type="button" class="modal-close" id="close-add-bed-modal" aria-label="Đóng">×</button>
        </div>
        <p class="adm-action-lead" style="margin-top:.35rem;">Tòa (A, B) và Tầng (1–3) được cố định. Chọn vị trí rồi nhập số phòng, số giường và loại phòng.</p>
        <c:if test="${not empty error}">
            <p class="adm-callout adm-callout--error" role="alert"><c:out value="${error}"/></p>
        </c:if>
        <form class="workflow-action" style="margin-top:.9rem;" method="post">
            <input type="hidden" name="csrf" value="${csrf}">
            <div class="workflow-fields">
                <label>Tòa nhà (cố định)
                    <select id="modal-building" name="building" required>
                        <option value="">Chọn tòa nhà</option>
                        <c:forEach items="${fixedBuildings}" var="fb">
                            <option value="${fn:escapeXml(fb)}" ${param.building == fb ? 'selected' : ''}><c:out value="${fb}"/></option>
                        </c:forEach>
                    </select>
                </label>
                <label>Tầng (cố định)
                    <select id="modal-floor" name="floor" required>
                        <option value="">Chọn tầng</option>
                        <c:forEach items="${fixedFloors}" var="ff">
                            <option value="${ff}" ${param.floor == ff ? 'selected' : ''}>Tầng ${ff}</option>
                        </c:forEach>
                    </select>
                </label>
                <label>Số phòng<input id="modal-room" name="room" maxlength="20" placeholder="Ví dụ: A201 hoặc B112" value="<c:out value='${param.room}'/>" required></label>
                <label>Loại phòng<select id="modal-room-type" name="roomType" required>
                    <option value="">Chọn loại phòng</option>
                    <c:forEach items="${roomTypes}" var="room"><option value="${room.id}" data-cap="${room.capacity}" ${param.roomType == room.id ? 'selected' : ''}><c:out value="${room.labelVi}" default="${room.label}"/> (tối đa ${room.capacity} giường)</option></c:forEach>
                </select></label>
                <label>Số giường khởi tạo<input id="modal-bed-count" type="number" name="bedCount" min="1" max="4" value="${not empty param.bedCount ? param.bedCount : 1}" required></label>
                <label id="modal-bed-wrap">Tên giường<input id="modal-bed" name="bed" maxlength="20" placeholder="Mặc định: G1" value="<c:out value='${param.bed}'/>"></label>
                <label class="workflow-wide" id="modal-bed-code-wrap">Mã định danh giường<input id="modal-bed-code" name="bedCode" maxlength="40" placeholder="Ví dụ: A-A201-G1" value="<c:out value='${param.bedCode}'/>"></label>
            </div>
            <div class="adm-mrm-actions adm-mrm-actions--right" style="margin-top:.75rem;">
                <button class="button button-outline button-small" type="button" id="cancel-add-bed-modal">Hủy</button>
                <button class="button button-small" type="submit">Tạo phòng &amp; giường</button>
            </div>
        </form>
    </dialog>

    <c:if test="${activeTab != 'pricing' and not empty scale.buildings}">
        <c:forEach items="${scale.buildings}" var="bld">
            <c:forEach items="${bld.floors}" var="fl">
                <c:forEach items="${fl.rooms}" var="rm">
                    <c:set var="busyBedsCount" value="${rm.occupied + rm.reserved}"/>
                    <dialog class="modal workflow-card inv-room" id="manage-room-modal-${rm.roomId}" aria-labelledby="mrm-title-${rm.roomId}" aria-describedby="mrm-sub-${rm.roomId}">
                        <header class="tr-create-head">
                            <span class="tr-create-mark" aria-hidden="true"><svg class="adm-icon" viewBox="0 0 24 24"><path d="M4 21V4h12v17M16 9h4v12M8 8h4M8 12h4M8 16h4M2 21h20"/></svg></span>
                            <div>
                                <h2 id="mrm-title-${rm.roomId}">Phòng <c:out value="${rm.room}"/></h2>
                                <p id="mrm-sub-${rm.roomId}"><c:out value="${rm.building}"/> · Tầng ${rm.floor} ·
                                    <c:out value="${rm.roomTierLine}"/><c:if test="${not empty rm.roomBedLine}"> · <c:out value="${rm.roomBedLine}"/></c:if>
                                    · ${rm.total}/${rm.capacity} giường
                                </p>
                            </div>
                            <button type="button" class="modal-close" data-close-room-modal="${rm.roomId}" aria-label="Đóng"><svg class="adm-icon" viewBox="0 0 24 24" aria-hidden="true"><path d="m6 6 12 12M18 6 6 18"/></svg></button>
                        </header>
                        <div class="inv-room-body">
                            <c:if test="${not empty error and openRoomId == rm.roomId}">
                                <p class="adm-callout adm-callout--error" role="alert" style="margin-top:.65rem;"><c:out value="${error}"/></p>
                            </c:if>

                            <form class="adm-mrm-section" method="post">
                                <input type="hidden" name="csrf" value="${csrf}">
                                <input type="hidden" name="action" value="updateRoom">
                                <input type="hidden" name="roomId" value="${rm.roomId}">
                                <div style="display:flex; flex-wrap:wrap; align-items:center; justify-content:space-between; gap:.5rem;">
                                    <h3>Thông tin phòng</h3>
                                    <c:if test="${busyBedsCount > 0}">
                                        <p class="inv-room-lock"><svg class="adm-icon" viewBox="0 0 24 24" aria-hidden="true"><rect x="5" y="10" width="14" height="11" rx="2"/><path d="M8 10V6a4 4 0 0 1 8 0v4"/></svg>Đang sử dụng ${busyBedsCount} giường. Chỉ đổi hạng khi phòng trống.</p>
                                    </c:if>
                                </div>
                                <div class="adm-mrm-grid">
                                    <label class="adm-mrm-field">Số phòng
                                        <input name="roomNumber" maxlength="20" value="<c:out value='${rm.room}'/>" required>
                                    </label>
                                    <label class="adm-mrm-field">Loại phòng
                                        <select name="roomType" data-room-type-sel="${rm.roomId}" ${busyBedsCount > 0 ? 'disabled' : ''}>
                                            <c:forEach items="${roomTypes}" var="rt">
                                                <option value="${rt.id}" data-cap="${rt.capacity}" ${rt.id == rm.roomTypeId ? 'selected' : ''}>
                                                    <c:out value="${rt.labelVi}" default="${rt.label}"/> (<fmt:formatNumber value="${rt.price}"/> ₫)
                                                </option>
                                            </c:forEach>
                                        </select>
                                        <c:if test="${busyBedsCount > 0}">
                                            <input type="hidden" name="roomType" value="${rm.roomTypeId}">
                                        </c:if>
                                    </label>
                                    <div class="adm-mrm-field">
                                        <span>Số giường · Tối đa <span data-room-cap-lbl="${rm.roomId}">${rm.capacity}</span></span>
                                        <div class="adm-stepper">
                                            <button type="button" data-step-room="${rm.roomId}" data-step-delta="-1" aria-label="Giảm 1 giường">−</button>
                                            <input type="number" name="bedCount" min="${busyBedsCount}" max="${rm.capacity}"
                                                   value="${rm.total}" aria-label="Số giường phòng ${fn:escapeXml(rm.room)}" data-room-bed-count="${rm.roomId}" required>
                                            <button type="button" data-step-room="${rm.roomId}" data-step-delta="1" aria-label="Tăng 1 giường">+</button>
                                        </div>
                                    </div>
                                </div>
                                <label class="adm-mrm-check">
                                    <input type="checkbox" name="syncBedCodes" value="yes">
                                    Đổi mã giường theo số phòng mới
                                </label>
                                <div class="adm-mrm-actions">
                                    <c:choose>
                                        <c:when test="${busyBedsCount == 0}">
                                            <button class="button button-outline button-small adm-btn-danger-outline" type="submit"
                                                    name="action" value="removeRoom">Xóa phòng</button>
                                        </c:when>
                                        <c:otherwise><span></span></c:otherwise>
                                    </c:choose>
                                    <button class="button button-small" type="submit">Lưu thông tin phòng</button>
                                </div>
                            </form>

                            <div class="adm-mrm-section" style="background:#ffffff;">
                                <div style="display:flex; justify-content:space-between; align-items:center; gap:.5rem;">
                                    <h3>Giường trong phòng <span class="inv-bed-count">${rm.total}</span></h3>
                                </div>
                                <c:if test="${not empty rm.beds}">
                                    <div class="adm-bed-manage-list">
                                        <c:forEach items="${rm.beds}" var="rb">
                                            <c:set var="bedEditable" value="${(rb.status == 'AVAILABLE' or rb.status == 'MAINTENANCE') and empty rb.heldTransferId}"/>
                                            <form class="adm-bed-manage-row" method="post">
                                                <input type="hidden" name="csrf" value="${csrf}">
                                                <input type="hidden" name="roomId" value="${rm.roomId}">
                                                <input type="hidden" name="bedId" value="${rb.bedId}">
                                                <label class="adm-mrm-field" style="gap:.18rem;">
                                                    Mã định danh
                                                    <input name="bedCode" maxlength="40" value="<c:out value='${rb.bedCode}'/>" required style="font-family:ui-monospace,SFMono-Regular,Menlo,monospace;">
                                                </label>
                                                <label class="adm-mrm-field" style="gap:.18rem;">
                                                    Tên giường
                                                    <input name="bed" maxlength="20" value="<c:out value='${rb.bed}'/>" required>
                                                </label>
                                                <div style="padding-bottom:.28rem;">
                                                    <c:choose>
                                                        <c:when test="${rb.status == 'AVAILABLE' and not empty rb.heldTransferId}">
                                                            <span class="status-badge status-badge--amber">Đề xuất đổi <c:out value="${rb.heldTransferCode}" default="HS-${rb.heldTransferAdmissionId}"/></span>
                                                        </c:when>
                                                        <c:when test="${rb.status == 'AVAILABLE'}">
                                                            <span class="status-badge status-badge--success">Đang trống</span>
                                                        </c:when>
                                                        <c:when test="${rb.status == 'MAINTENANCE'}">
                                                            <span class="status-badge status-badge--neutral">Bảo trì</span>
                                                        </c:when>
                                                        <c:otherwise>
                                                            <span class="status-badge status-badge--${rb.status == 'RESERVED' ? 'amber' : 'teal'}">
                                                                ${rb.status == 'RESERVED' ? 'Giữ chỗ' : 'Đang ở'}: <c:out value="${rb.occupantName}" default="${rb.admissionCode}"/>
                                                            </span>
                                                        </c:otherwise>
                                                    </c:choose>
                                                </div>
                                                <div class="adm-bed-manage-btns">
                                                    <button type="submit" name="action" value="updateBed" class="button button-outline button-small">Lưu</button>
                                                    <c:if test="${bedEditable}">
                                                        <button type="submit" name="action" value="toggleMaintenance" class="button button-outline button-small">
                                                            ${rb.status == 'MAINTENANCE' ? 'Mở lại' : 'Bảo trì'}
                                                        </button>
                                                        <button type="submit" name="action" value="removeBed" class="button button-outline button-small adm-btn-danger-outline">Xóa</button>
                                                    </c:if>
                                                </div>
                                            </form>
                                        </c:forEach>
                                    </div>
                                </c:if>

                                <c:if test="${rm.total < rm.capacity}">
                                    <form class="adm-bed-manage-add" method="post">
                                        <input type="hidden" name="csrf" value="${csrf}">
                                        <input type="hidden" name="action" value="addBedToRoom">
                                        <input type="hidden" name="roomId" value="${rm.roomId}">
                                        <label style="margin:0; font-size:.76rem; font-weight:700;">
                                            Thêm giường mới (Tên giường)
                                            <input name="bed" maxlength="20" placeholder="Ví dụ: G${rm.total + 1}" required style="background:#fff;">
                                        </label>
                                        <label style="margin:0; font-size:.76rem; font-weight:700;">
                                            Mã định danh riêng (tùy chọn)
                                            <input name="bedCode" maxlength="40" placeholder="Để trống để tự tạo mã duy nhất" style="background:#fff;">
                                        </label>
                                        <button type="submit" class="button button-small">+ Thêm giường</button>
                                    </form>
                                </c:if>
                            </div>
                        </div>
                        <footer class="inv-room-footer"><span>Thông tin phòng và từng giường được lưu riêng.</span><button class="button button-outline" type="button" data-close-room-modal="${rm.roomId}">Đóng</button></footer>
                    </dialog>
                </c:forEach>
            </c:forEach>
        </c:forEach>
    </c:if>

    <%@ include file="admission-footer.jspf" %>
    <script>
        (function () {
            var addModal = document.getElementById('add-bed-modal');
            var openBtn = document.getElementById('open-add-bed-modal');
            var closeBtn = document.getElementById('close-add-bed-modal');
            var cancelBtn = document.getElementById('cancel-add-bed-modal');
            var modalRtSel = document.getElementById('modal-room-type');
            var modalCountEl = document.getElementById('modal-bed-count');
            var modalBedWrap = document.getElementById('modal-bed-wrap');
            var modalCodeWrap = document.getElementById('modal-bed-code-wrap');
            function syncAddModalFields(forceDefault) {
                if (modalRtSel && modalCountEl) {
                    var opt = modalRtSel.options[modalRtSel.selectedIndex];
                    var cap = Number((opt && opt.getAttribute('data-cap')) || 4);
                    modalCountEl.max = String(cap);
                    if (forceDefault) { modalCountEl.value = String(cap); }
                    if (Number(modalCountEl.value || 1) > cap) { modalCountEl.value = String(cap); }
                }
                var cnt = Number(modalCountEl ? modalCountEl.value : 1);
                if (modalBedWrap) { modalBedWrap.style.display = cnt <= 1 ? '' : 'none'; }
                if (modalCodeWrap) { modalCodeWrap.style.display = cnt <= 1 ? '' : 'none'; }
            }
            if (modalRtSel) { modalRtSel.addEventListener('change', function () { syncAddModalFields(true); }); }
            if (modalCountEl) { modalCountEl.addEventListener('input', function () { syncAddModalFields(false); }); }
            if (addModal && typeof addModal.showModal === 'function') {
                if (openBtn) {
                    openBtn.addEventListener('click', function () {
                        ['modal-building', 'modal-floor', 'modal-room', 'modal-bed', 'modal-bed-code', 'modal-room-type'].forEach(function (fid) {
                            var el = document.getElementById(fid);
                            if (el) { el.value = ''; }
                        });
                        if (modalCountEl) { modalCountEl.value = '1'; }
                        syncAddModalFields(false);
                        addModal.showModal();
                    });
                }
                document.querySelectorAll('[data-prefill-building]').forEach(function (btn) {
                    btn.addEventListener('click', function () {
                        var bEl = document.getElementById('modal-building');
                        var fEl = document.getElementById('modal-floor');
                        var rEl = document.getElementById('modal-room');
                        var bedEl = document.getElementById('modal-bed');
                        var codeEl = document.getElementById('modal-bed-code');
                        var rtEl = document.getElementById('modal-room-type');
                        if (bEl) { bEl.value = btn.getAttribute('data-prefill-building') || ''; }
                        if (fEl) { fEl.value = btn.getAttribute('data-prefill-floor') || ''; }
                        if (rEl) { rEl.value = btn.getAttribute('data-prefill-room') || ''; }
                        if (bedEl) { bedEl.value = ''; }
                        if (codeEl) { codeEl.value = ''; }
                        if (rtEl) { rtEl.value = btn.getAttribute('data-prefill-roomtype') || ''; }
                        syncAddModalFields(true);
                        addModal.showModal();
                    });
                });
                syncAddModalFields(false);
                if (closeBtn) { closeBtn.addEventListener('click', function () { addModal.close(); }); }
                if (cancelBtn) { cancelBtn.addEventListener('click', function () { addModal.close(); }); }
                addModal.addEventListener('click', function (e) { if (e.target === addModal) { addModal.close(); } });
                <c:if test="${not empty error and openAddModal and activeTab != 'pricing'}">addModal.showModal();</c:if>
            }
            document.querySelectorAll('[data-manage-room]').forEach(function (btn) {
                btn.addEventListener('click', function () {
                    var dlg = document.getElementById('manage-room-modal-' + btn.getAttribute('data-manage-room'));
                    if (dlg && typeof dlg.showModal === 'function') { dlg.showModal(); }
                });
            });
            document.querySelectorAll('[data-close-room-modal]').forEach(function (btn) {
                btn.addEventListener('click', function () {
                    var dlg = document.getElementById('manage-room-modal-' + btn.getAttribute('data-close-room-modal'));
                    if (dlg) { dlg.close(); }
                });
            });
            document.querySelectorAll('dialog.inv-room').forEach(function (dlg) {
                dlg.addEventListener('click', function (ev) { if (ev.target === dlg) dlg.close(); });
            });
            document.querySelectorAll('[data-room-type-sel]').forEach(function (sel) {
                sel.addEventListener('change', function () {
                    var roomId = sel.getAttribute('data-room-type-sel');
                    var opt = sel.options[sel.selectedIndex];
                    var cap = opt ? Number(opt.getAttribute('data-cap') || 1) : 1;
                    var capLbl = document.querySelector('[data-room-cap-lbl="' + roomId + '"]');
                    if (capLbl) { capLbl.textContent = String(cap); }
                    var countInput = document.querySelector('[data-room-bed-count="' + roomId + '"]');
                    if (countInput) {
                        countInput.max = String(cap);
                        if (Number(countInput.value) > cap) { countInput.value = String(cap); }
                    }
                });
            });
            document.querySelectorAll('[data-step-room]').forEach(function (btn) {
                btn.addEventListener('click', function () {
                    var roomId = btn.getAttribute('data-step-room');
                    var delta = Number(btn.getAttribute('data-step-delta') || 0);
                    var countInput = document.querySelector('[data-room-bed-count="' + roomId + '"]');
                    if (!countInput) { return; }
                    var min = Number(countInput.min || 0);
                    var max = Number(countInput.max || 99);
                    var next = Math.min(max, Math.max(min, Number(countInput.value || 0) + delta));
                    countInput.value = String(next);
                });
            });
            <c:if test="${not empty openRoomId}">
                (function () {
                    var errDlg = document.getElementById('manage-room-modal-${openRoomId}');
                    if (errDlg && typeof errDlg.showModal === 'function') { errDlg.showModal(); }
                })();
            </c:if>
            var qInput = document.getElementById('inv-q');
            var bSel = document.getElementById('inv-building');
            var tSel = document.getElementById('inv-tier');
            var sSel = document.getElementById('inv-status');
            var resetBtn = document.getElementById('inv-reset');
            var countEl = document.getElementById('inv-count');
            var emptyEl = document.getElementById('inv-empty');
            var pager = document.getElementById('inv-pagination');
            var pageSummary = document.getElementById('inv-page-summary');
            var pageNumber = document.getElementById('inv-page-number');
            var previousBtn = document.getElementById('inv-previous');
            var nextBtn = document.getElementById('inv-next');
            var toggleAllBtn = document.getElementById('scale-toggle-all');
            var scaleGrid = document.getElementById('inv-scale-grid');
            var tableWrap = document.getElementById('inv-table-wrap');
            var viewBtns = Array.prototype.slice.call(document.querySelectorAll('[data-inv-view]'));
            var statusPills = Array.prototype.slice.call(document.querySelectorAll('[data-status-pill]'));
            var buildingCards = Array.prototype.slice.call(document.querySelectorAll('[data-scale-building]'));
            var scaleRooms = Array.prototype.slice.call(document.querySelectorAll('[data-scale-room]'));
            var rows = Array.prototype.slice.call(document.querySelectorAll('[data-inv-row]'));
            var page = 1;
            var pageSize = 10;
            var filteredRows = rows;

            viewBtns.forEach(function (vBtn) {
                vBtn.addEventListener('click', function () {
                    var mode = vBtn.getAttribute('data-inv-view');
                    viewBtns.forEach(function (b) { b.classList.toggle('is-active', b === vBtn); });
                    if (scaleGrid) { scaleGrid.style.display = mode === 'map' ? '' : 'none'; }
                    if (tableWrap) { tableWrap.style.display = mode === 'table' ? '' : 'none'; }
                    if (toggleAllBtn) { toggleAllBtn.style.display = mode === 'map' ? '' : 'none'; }
                    applyFilter();
                });
            });

            statusPills.forEach(function (pill) {
                pill.addEventListener('click', function () {
                    if (sSel) { sSel.value = pill.getAttribute('data-status-pill') || ''; }
                    updateFilter();
                });
            });

            if (toggleAllBtn && buildingCards.length) {
                toggleAllBtn.addEventListener('click', function () {
                    var anyClosed = buildingCards.some(function (card) { return !card.open; });
                    buildingCards.forEach(function (card) { card.open = anyClosed; });
                    toggleAllBtn.textContent = anyClosed ? 'Thu gọn tòa' : 'Mở tất cả tòa';
                });
            }

            function applyFilter() {
                var q = (qInput ? qInput.value : '').trim().toLowerCase();
                var b = bSel ? bSel.value : '';
                var t = tSel ? tSel.value : '';
                var s = sSel ? sSel.value : '';
                var filtering = !!(q || b || t || s);

                statusPills.forEach(function (pill) {
                    pill.classList.toggle('is-active', (pill.getAttribute('data-status-pill') || '') === s);
                });

                filteredRows = rows.filter(function (tr) {
                    return (!b || tr.getAttribute('data-building') === b)
                        && (!t || tr.getAttribute('data-tier') === t)
                        && (!s || tr.getAttribute('data-status') === s || (s === 'WAITING_REPAIR' && tr.getAttribute('data-maintenance-reported') === 'true'))
                        && (!q || (tr.getAttribute('data-search') || '').indexOf(q) !== -1);
                });
                var pages = Math.max(1, Math.ceil(filteredRows.length / pageSize));
                page = Math.min(page, pages);
                rows.forEach(function (tr) { tr.style.display = 'none'; });
                filteredRows.slice((page - 1) * pageSize, page * pageSize).forEach(function (tr) { tr.style.display = ''; });

                var shownRooms = 0;
                scaleRooms.forEach(function (card) {
                    var statuses = card.getAttribute('data-statuses') || '';
                    var ok = (!b || card.getAttribute('data-building') === b)
                        && (!t || card.getAttribute('data-tier') === t)
                        && (!s || statuses.indexOf('|' + s + '|') !== -1)
                        && (!q || (card.getAttribute('data-search') || '').indexOf(q) !== -1);
                    card.style.display = ok ? '' : 'none';
                    if (ok) { shownRooms++; }
                });

                buildingCards.forEach(function (building) {
                    var buildingName = building.getAttribute('data-scale-building') || '';
                    var matchesBuilding = !b || buildingName === b;
                    var floors = Array.prototype.slice.call(building.querySelectorAll('[data-scale-floor]'));
                    var visibleFloors = 0;
                    floors.forEach(function (floor) {
                        var rooms = Array.prototype.slice.call(floor.querySelectorAll('[data-scale-room]'));
                        var hasVisibleRoom = rooms.some(function (room) { return room.style.display !== 'none'; });
                        var showEmptyFloor = !q && !t && !s && matchesBuilding && rooms.length === 0;
                        var showFloor = hasVisibleRoom || showEmptyFloor;
                        floor.style.display = showFloor ? '' : 'none';
                        if (showFloor) { visibleFloors++; }
                    });
                    building.style.display = visibleFloors > 0 && matchesBuilding ? '' : 'none';
                    if (filtering && visibleFloors > 0 && matchesBuilding) { building.open = true; }
                });

                if (countEl) {
                    countEl.innerHTML = 'Hiển thị <strong>' + shownRooms + '</strong> phòng · <strong>' + filteredRows.length + '</strong> / ' + rows.length + ' giường';
                }
                if (emptyEl) {
                    emptyEl.style.display = filteredRows.length === 0 || (scaleRooms.length > 0 && shownRooms === 0) ? 'block' : 'none';
                }
                if (pager) {
                    pager.hidden = filteredRows.length <= pageSize;
                    var tableVisible = tableWrap && tableWrap.style.display !== 'none';
                    pager.style.display = !pager.hidden && tableVisible ? '' : 'none';
                    if (pageSummary) { pageSummary.textContent = 'Hiển thị ' + ((page - 1) * pageSize + 1) + '–' + Math.min(page * pageSize, filteredRows.length) + ' trong ' + filteredRows.length + ' giường'; }
                    if (pageNumber) { pageNumber.textContent = page + ' / ' + pages; }
                    if (previousBtn) { previousBtn.disabled = page <= 1; }
                    if (nextBtn) { nextBtn.disabled = page >= pages; }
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
