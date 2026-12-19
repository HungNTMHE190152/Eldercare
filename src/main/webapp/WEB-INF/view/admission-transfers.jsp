<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" session="false" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fmt" uri="jakarta.tags.fmt" %>
<%@ taglib prefix="fn" uri="jakarta.tags.functions" %>
<fmt:setLocale value="vi_VN"/>
<!doctype html>
<html lang="vi">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>Yêu cầu chuyển giường · Đổi phòng | ElderCare</title>
    <%@ include file="stylesheet.jspf" %>
</head>
<body class="adm-body" id="top">
    <%@ include file="admission-header.jspf" %>
    <main class="shell adm-main adm-transfers">
        <section class="adm-page-head">
            <div>
                <p class="eyebrow">Quản lý lưu trú</p>
                <h1>Yêu cầu chuyển phòng</h1>
                <p class="adm-page-sub">
                    <c:choose>
                        <c:when test="${role == 'STAFF'}">Đối chiếu bệnh án và chọn giường phù hợp để gửi quản lý duyệt.</c:when>
                        <c:when test="${role == 'MANAGER'}">Tạo đề xuất chuyển giường cho cư dân hoặc duyệt giường Nhân viên đề xuất để gia đình / người cao tuổi xác nhận.</c:when>
                        <c:otherwise>So sánh phòng và chi phí. Mọi lần đổi phòng đều cần gia đình xác nhận trước khi chuyển.</c:otherwise>
                    </c:choose>
                </p>
            </div>
            <div class="adm-head-actions">
                <c:if test="${not empty eligibleStays}">
                    <button type="button" class="button" id="toggle-create-transfer" aria-haspopup="dialog" aria-controls="create-transfer-modal">
                        <svg class="adm-icon" viewBox="0 0 24 24" aria-hidden="true"><path d="M12 5v14M5 12h14"/></svg>
                        Tạo yêu cầu chuyển phòng
                    </button>
                </c:if>
                <a class="button button-outline" href="${pageContext.request.contextPath}/admissions">← Danh sách hồ sơ</a>
            </div>
        </section>

        <div style="margin-top:1rem;">
            <nav class="adm-mode-tabs" aria-label="Điều hướng khu vực lưu trú và chuyển giường">
                <a class="adm-mode-btn" href="${pageContext.request.contextPath}/admissions">Hồ sơ lưu trú</a>
                <c:if test="${role == 'MANAGER'}">
                    <a class="adm-mode-btn" href="${pageContext.request.contextPath}/admissions/inventory">Sơ đồ Tòa · Tầng · Phòng</a>
                    <a class="adm-mode-btn" href="${pageContext.request.contextPath}/admissions/inventory?tab=pricing">Cài đặt giá loại phòng</a>
                </c:if>
                <a class="adm-mode-btn is-active" href="${pageContext.request.contextPath}/admissions/transfers">Yêu cầu chuyển giường<c:if test="${openTransferCount > 0}"> (${openTransferCount})</c:if></a>
            </nav>
        </div>

        <c:if test="${not empty notice}">
            <p class="adm-callout adm-callout--ok" role="status"><c:out value="${notice}"/></p>
        </c:if>
        <c:if test="${not empty error}">
            <p class="adm-callout adm-callout--error" role="alert"><c:out value="${error}"/></p>
        </c:if>

        <c:if test="${not empty eligibleStays}">
            <dialog class="modal workflow-card tr-create" id="create-transfer-modal" aria-labelledby="create-transfer-title" aria-describedby="tr-create-intro">
                <header class="tr-create-head">
                    <span class="tr-create-mark" aria-hidden="true">
                        <svg class="adm-icon" viewBox="0 0 24 24"><path d="M4 7h16l-4-4M20 17H4l4 4M20 7l-4 4M4 17l4-4"/></svg>
                    </span>
                    <div>
                        <h2 id="create-transfer-title">Tạo yêu cầu chuyển phòng</h2>
                        <p id="tr-create-intro">${role == 'MANAGER' ? 'Chọn cư dân, phòng/giường trống phù hợp; gia đình hoặc người cao tuổi chỉ cần xác nhận để chuyển.' : role == 'STAFF' ? 'Sau khi quản lý duyệt, gia đình hoặc người cao tuổi sẽ xem và xác nhận đề xuất.' : 'Nhân viên sẽ chọn giường phù hợp và gửi quản lý duyệt.'}</p>
                    </div>
                    <button type="button" class="modal-close" id="close-create-transfer" data-close-modal="create-transfer-modal" aria-label="Đóng">
                        <svg class="adm-icon" viewBox="0 0 24 24" aria-hidden="true"><path d="m6 6 12 12M18 6 6 18"/></svg>
                    </button>
                </header>
                <form class="workflow-action" method="post" action="${pageContext.request.contextPath}/admissions/transfers">
                    <div class="tr-create-body">
                        <c:if test="${openCreateTransferModal and not empty error}">
                            <p class="adm-callout adm-callout--error" role="alert"><c:out value="${error}"/></p>
                        </c:if>
                        <input type="hidden" name="csrf" value="${csrf}">
                        <input type="hidden" name="action" value="requestTransfer">
                        <div class="tr-create-fields">
                            <label>
                                <span>Cư dân đang lưu trú <b aria-hidden="true">*</b></span>
                                <span class="tr-create-select">
                                    <svg class="adm-icon" viewBox="0 0 24 24" aria-hidden="true"><circle cx="12" cy="8" r="4"/><path d="M4 21v-2a6 6 0 0 1 6-5h4a6 6 0 0 1 6 5v2"/></svg>
                                    <select name="admissionId" id="tr-create-admission" required autofocus>
                                        <c:if test="${fn:length(eligibleStays) > 1}">
                                            <option value="">Chọn cư dân</option>
                                        </c:if>
                                        <c:forEach items="${eligibleStays}" var="stay">
                                            <option value="${stay.admissionId}"
                                                    data-label="<c:out value='${stay.elderlyName}'/> · <c:out value='${stay.admissionCode}' default='HS-${stay.admissionId}'/>"
                                                    data-cur-price="${stay.currentRoomPrice.longValue()}"
                                                    data-cycle-days="${stay.cycleDays}" data-remaining-days="${stay.remainingDays}"
                                                    data-elderly-name="<c:out value='${stay.elderlyName}'/>"
                                                    data-elderly-gender="<c:out value='${stay.elderlyGender}'/>"
                                                    data-elderly-age="${stay.elderlyAge}"
                                                    data-elderly-history="<c:out value='${stay.elderlyHistory}'/>"
                                                    data-elderly-allergies="<c:out value='${stay.elderlyAllergies}'/>"
                                                    data-elderly-care="<c:out value='${stay.elderlyCare}'/>"
                                                    data-has-medical="${stay.hasMedicalFile}"
                                                    data-cur-room="<c:out value='${stay.currentRoomTypeName}'/> (<c:out value='${stay.currentBedLabel}'/>)"
                                                    ${param.admissionId == stay.admissionId or fn:length(eligibleStays) == 1 ? 'selected' : ''}>
                                                <c:out value="${stay.elderlyName}"/> · <c:out value="${stay.admissionCode}" default="HS-${stay.admissionId}"/> · <c:out value="${stay.currentBedLabel}"/>
                                            </option>
                                        </c:forEach>
                                    </select>
                                    <span class="tr-create-value" aria-hidden="true"></span>
                                </span>
                            </label>
                            <label>
                                <span>Loại phòng mới <b aria-hidden="true">*</b></span>
                                <span class="tr-create-select">
                                    <svg class="adm-icon" viewBox="0 0 24 24" aria-hidden="true"><path d="M3 18v-7a2 2 0 0 1 2-2h14a2 2 0 0 1 2 2v7M3 15h18M5 9V5h14v4M12 5v4"/></svg>
                                    <select name="targetRoomType" id="tr-create-roomtype" required>
                                        <option value="">Chọn loại phòng mới</option>
                                        <c:forEach items="${transferRoomTypes}" var="rt">
                                            <option value="${rt.id}"
                                                    data-price="${rt.price.longValue()}" data-available="${rt.availableBeds}"
                                                    data-label="<c:out value='${rt.displayName}'/>"
                                                    ${param.targetRoomType == rt.id ? 'selected' : ''}>
                                                <c:out value="${rt.displayName}"/> · <fmt:formatNumber value="${rt.price}"/> ₫/tháng · ${rt.availableBeds} giường trống
                                            </option>
                                        </c:forEach>
                                    </select>
                                    <span class="tr-create-value" aria-hidden="true"></span>
                                </span>
                            </label>
                        </div>
                        <div class="tr-estimate" aria-live="polite" aria-atomic="true">
                            <div id="tr-create-hint">
                                <svg class="adm-icon" viewBox="0 0 24 24" aria-hidden="true"><rect x="4" y="2" width="16" height="20" rx="3"/><path d="M8 6h8v3H8zM8 13h.1M12 13h.1M16 13h.1M8 17h.1M12 17h.1M16 17h.1"/></svg>
                                <span>Chọn cư dân để xem các loại phòng có giá tháng bằng hoặc cao hơn giá trong hợp đồng.</span>
                            </div>
                            <div id="tr-create-quote" hidden>
                                <div class="tr-estimate-prices">
                                    <div><span>Phòng hiện tại</span><strong id="tr-price-current"></strong><small id="tr-current-location"></small></div>
                                    <div><span>Phòng mới</span><strong id="tr-price-new"></strong><small id="tr-new-capacity"></small></div>
                                    <div><span>Phí chuyển dự kiến</span><strong id="tr-price-total"></strong><small id="tr-price-period"></small></div>
                                </div>
                                <p id="tr-price-detail"></p>
                            </div>
                        </div>

                        <c:if test="${role == 'STAFF' or role == 'MANAGER'}">
                            <div class="adm-med-compare" id="tr-staff-compare" style="display:none;">
                                <div class="adm-med-box adm-med-box--target">
                                    <div class="adm-med-box-head">
                                        <strong id="tr-staff-target-name">Bệnh án cư dân cần chuyển</strong>
                                        <a id="tr-staff-target-pdf" class="adm-row-action" href="#" target="_blank" rel="noopener" style="display:none;">Mở bệnh án ↗</a>
                                    </div>
                                    <div class="adm-med-row-item"><small>Phòng hiện tại</small><span id="tr-staff-target-meta"></span></div>
                                    <div class="adm-med-row-item"><small>Tiền sử bệnh</small><span id="tr-staff-target-history"></span></div>
                                    <div class="adm-med-row-item"><small>Dị ứng</small><span id="tr-staff-target-allergies"></span></div>
                                    <div class="adm-med-row-item"><small>Nhu cầu chăm sóc</small><span id="tr-staff-target-care"></span></div>
                                </div>
                                <div class="adm-med-box">
                                    <div class="adm-med-box-head">
                                        <strong>Chọn giường và đối chiếu bệnh án</strong>
                                    </div>
                                    <div class="adm-occ-room-list" id="tr-staff-rooms-container" aria-live="polite"></div>
                                </div>
                            </div>
                        </c:if>

                        <div class="tr-create-note">
                            <div>
                                <label for="tr-create-reason">${role == 'STAFF' or role == 'MANAGER' ? 'Lý do và đánh giá bệnh án' : 'Lý do chuyển phòng'} <b aria-hidden="true">*</b></label>
                                <small id="tr-note-count">0/500</small>
                            </div>
                            <textarea id="tr-create-reason" name="note" rows="3" maxlength="500" aria-describedby="tr-note-count"
                                      placeholder="${role == 'STAFF' or role == 'MANAGER' ? 'Nêu lý do chuyển phòng và mức độ phù hợp với cư dân cùng phòng.' : 'Ví dụ, gia đình muốn chuyển sang phòng đơn để người thân nghỉ ngơi yên tĩnh hơn.'}"
                                      required><c:out value="${param.note}"/></textarea>
                        </div>
                    </div>
                    <footer class="tr-create-actions">
                        <small><b aria-hidden="true">*</b> Thông tin bắt buộc</small>
                        <button type="button" class="button button-outline" data-close-modal="create-transfer-modal">Hủy</button>
                        <button class="button" type="submit" id="tr-create-submit">
                            ${role == 'MANAGER' ? 'Tạo & gửi xác nhận' : role == 'STAFF' ? 'Gửi quản lý duyệt' : 'Gửi yêu cầu'}
                            <svg class="adm-icon" viewBox="0 0 24 24" aria-hidden="true"><path d="m3 11 18-8-8 18-2-8-8-2Zm8 2L21 3"/></svg>
                        </button>
                    </footer>
                </form>
            </dialog>
        </c:if>

        <div class="adm-stat-grid" aria-label="Thống kê yêu cầu chuyển giường">
            <button type="button" aria-pressed="true" class="adm-stat-card is-active" data-tr-kpi="">
                <div>
                    <span class="adm-stat-label">Tổng yêu cầu</span>
                    <strong class="adm-stat-num">${trTotal}</strong>
                </div>
                <span class="adm-stat-icon" aria-hidden="true">
                    <svg class="adm-icon" viewBox="0 0 24 24"><path d="M7 16l-4-4 4-4M3 12h14M17 8l4 4-4 4M21 12H7"/></svg>
                </span>
            </button>
            <button type="button" aria-pressed="false" class="adm-stat-card adm-stat-card--amber" data-tr-kpi="PENDING">
                <div>
                    <span class="adm-stat-label">Chờ chọn giường</span>
                    <strong class="adm-stat-num">${trPending}</strong>
                </div>
                <span class="adm-stat-icon" aria-hidden="true">
                    <svg class="adm-icon" viewBox="0 0 24 24"><circle cx="12" cy="12" r="9"/><path d="M12 7v5l3 3"/></svg>
                </span>
            </button>
            <button type="button" aria-pressed="false" class="adm-stat-card adm-stat-card--danger" data-tr-kpi="UNDER_REVIEW">
                <div>
                    <span class="adm-stat-label">Chờ quản lý duyệt</span>
                    <strong class="adm-stat-num">${trUnderReview}</strong>
                </div>
                <span class="adm-stat-icon" aria-hidden="true">
                    <svg class="adm-icon" viewBox="0 0 24 24"><path d="M9 12l2 2 4-4"/><circle cx="12" cy="12" r="9"/></svg>
                </span>
            </button>
            <button type="button" aria-pressed="false" class="adm-stat-card adm-stat-card--amber" data-tr-kpi="AWAITING_FAMILY">
                <div>
                    <span class="adm-stat-label">Chờ gia đình / cư dân</span>
                    <strong class="adm-stat-num">${trAwaitingFamily}</strong>
                </div>
                <span class="adm-stat-icon" aria-hidden="true">
                    <svg class="adm-icon" viewBox="0 0 24 24"><path d="M3 10L12 3l9 7v11H3zM8 14l3 3 5-6"/></svg>
                </span>
            </button>
            <button type="button" aria-pressed="false" class="adm-stat-card adm-stat-card--success" data-tr-kpi="AWAITING_PAYMENT">
                <div>
                    <span class="adm-stat-label">Chờ thanh toán</span>
                    <strong class="adm-stat-num">${trAwaitingPayment}</strong>
                </div>
                <span class="adm-stat-icon" aria-hidden="true">
                    <svg class="adm-icon" viewBox="0 0 24 24"><rect x="3" y="5" width="18" height="14" rx="2"/><path d="M3 10h18M7 15h3"/></svg>
                </span>
            </button>
        </div>

        <section class="adm-tr-toolbar" aria-label="Lọc yêu cầu chuyển giường">
            <div class="adm-tr-filters">
                <div class="adm-search-box">
                    <svg class="adm-icon adm-icon--sm" viewBox="0 0 24 24" aria-hidden="true"><circle cx="11" cy="11" r="7"/><path d="M21 21l-4.35-4.35"/></svg>
                    <input type="search" id="tr-q" placeholder="Tìm cư dân, mã hồ sơ, phòng, bệnh lý hoặc lý do…" aria-label="Tìm nhanh yêu cầu chuyển giường">
                </div>
                <select class="adm-filter-select" id="tr-status" aria-label="Lọc theo trạng thái">
                    <option value="">Tất cả trạng thái</option>
                    <option value="PENDING">Chờ chọn giường (${trPending})</option>
                    <option value="UNDER_REVIEW">Chờ quản lý duyệt (${trUnderReview})</option>
                    <option value="AWAITING_FAMILY">Chờ gia đình / cư dân xác nhận (${trAwaitingFamily})</option>
                    <option value="AWAITING_PAYMENT">Chờ thanh toán (${trAwaitingPayment})</option>
                    <option value="APPROVED">Đã hoàn tất đổi phòng (${trApproved})</option>
                    <option value="REJECTED">Đã từ chối</option>
                    <option value="CANCELLED">Đã hủy</option>
                </select>
                <button type="button" class="button button-outline" id="tr-reset">
                    <svg class="adm-icon" viewBox="0 0 24 24" aria-hidden="true"><path d="M3 11a9 9 0 1 1 2 7M3 4v7h7"/></svg>Đặt lại</button>
            </div>
            <div class="adm-filter-meta">
                <span id="tr-count" role="status">Hiển thị <strong>${fn:length(transfers)}</strong> / ${fn:length(transfers)} yêu cầu</span>
            </div>
        </section>

        <c:choose>
            <c:when test="${empty transfers}">
                <div class="adm-empty-card">
                    Chưa có yêu cầu chuyển giường / đổi phòng nào.
                </div>
            </c:when>
            <c:otherwise>
                <div class="adm-tr-list">
                    <div class="adm-tr-columns" aria-hidden="true">
                        <span>Cư dân</span>
                        <span>Phòng ban đầu</span>
                        <span></span>
                        <span>Phòng đề xuất</span>
                        <span>Chênh lệch/tháng</span>
                        <span>Trạng thái &amp; thao tác</span>
                    </div>
                    <c:forEach items="${transfers}" var="tr">
                        <c:set var="trTone" value="${tr.status == 'APPROVED' ? 'success' : (tr.status == 'REJECTED' or tr.status == 'CANCELLED') ? 'danger' : tr.status == 'UNDER_REVIEW' ? 'teal' : 'amber'}"/>
                        <c:set var="delta" value="${tr.targetMonthlyPrice - tr.currentRoomPrice}"/>
                        <c:set var="canAccept" value="${not tr.priceBlocked and role == 'FAMILY' and tr.status == 'AWAITING_FAMILY' and not tr.offerExpired}"/>
                        <c:set var="canReviewModal" value="${(role == 'STAFF' and tr.status == 'PENDING') or (role == 'MANAGER' and tr.status == 'UNDER_REVIEW')}"/>
                        <article class="adm-tr-row-card" aria-labelledby="tr-person-${tr.id}" data-tr-row
                                 data-status="${fn:escapeXml(tr.status)}"
                                 data-search="${fn:escapeXml(fn:toLowerCase(tr.admissionCode))} ${tr.id} ${tr.admissionId} #${tr.admissionId} ${fn:escapeXml(fn:toLowerCase(tr.elderlyName))} ${fn:escapeXml(fn:toLowerCase(tr.elderlyHistory))} ${fn:escapeXml(fn:toLowerCase(tr.targetRoomTypeName))} ${fn:escapeXml(fn:toLowerCase(tr.currentBedLabel))} ${fn:escapeXml(fn:toLowerCase(tr.targetBedLabel))} ${fn:escapeXml(fn:toLowerCase(tr.reason))}">
                            <div class="adm-tr-row-person">
                                <span class="adm-tr-avatar" aria-hidden="true"><c:out value="${fn:toUpperCase(fn:substring(fn:trim(tr.elderlyName), 0, 1))}"/></span>
                                <div>
                                    <a class="adm-tr-name" id="tr-person-${tr.id}" href="${pageContext.request.contextPath}/admissions/${tr.admissionId}"><c:out value="${tr.elderlyName}"/></a>
                                    <div class="adm-tr-meta">
                                        <span class="adm-tr-code"><c:out value="${tr.admissionCode}" default="HS-${tr.admissionId}"/></span>
                                        <span><c:out value="${tr.elderlyGender}"/><c:if test="${not empty tr.elderlyAge}"> · ${tr.elderlyAge} tuổi</c:if></span>
                                    </div>
                                    <div class="adm-tr-time">
                                        <svg class="adm-icon" viewBox="0 0 24 24" aria-hidden="true"><circle cx="12" cy="12" r="9"/><path d="M12 7v5l3 2"/></svg>
                                        <c:out value="${tr.requestedAtVi}"/>
                                    </div>
                                </div>
                            </div>
                            <div class="adm-tr-room adm-tr-origin">
                                <span class="adm-tr-field">${tr.status == 'APPROVED' ? 'Phòng cũ' : 'Phòng hiện tại'}</span>
                                <strong><c:out value="${tr.currentRoomTypeName}"/></strong>
                                <span class="adm-tr-location"><c:out value="${empty tr.currentBedLabel ? 'Chưa ghi nhận giường' : tr.currentBedLabel}"/></span>
                                <span class="adm-tr-price"><b><fmt:formatNumber value="${tr.currentRoomPrice}"/> ₫</b> / tháng</span>
                            </div>
                            <span class="adm-tr-direction" aria-hidden="true">
                                <svg class="adm-icon" viewBox="0 0 24 24"><path d="M4 12h16m-6-6 6 6-6 6"/></svg>
                            </span>
                            <div class="adm-tr-room adm-tr-target">
                                <span class="adm-tr-field">${tr.status == 'APPROVED' ? 'Phòng mới' : 'Phòng đề xuất'}</span>
                                <strong><c:out value="${tr.targetRoomTypeName}"/></strong>
                                <span class="adm-tr-location"><c:out value="${empty tr.targetBedLabel ? 'Chưa chọn giường' : tr.targetBedLabel}"/></span>
                                <span class="adm-tr-price"><b><fmt:formatNumber value="${tr.targetMonthlyPrice}"/> ₫</b> / tháng</span>
                            </div>
                            <div class="adm-tr-delta">
                                <span class="adm-tr-field">Chênh lệch/tháng</span>
                                <c:choose>
                                    <c:when test="${empty tr.targetMonthlyPrice or empty tr.currentRoomPrice}">Chưa có giá</c:when>
                                    <c:when test="${delta == 0}"><strong>Không đổi</strong></c:when>
                                    <c:otherwise>
                                        <strong class="${delta > 0 ? 'is-higher' : 'is-lower'}">${delta > 0 ? '+' : '−'}<fmt:formatNumber value="${delta > 0 ? delta : -delta}"/> ₫</strong>
                                    </c:otherwise>
                                </c:choose>
                            </div>
                            <div class="adm-tr-row-right">
                                <span class="status-badge status-badge--${trTone}">
                                    <c:out value="${tr.status == 'PENDING' ? 'Chờ chọn giường' : transferLabels[tr.status]}" default="${tr.status}"/>
                                </span>
                                <div class="adm-tr-row-actions">
                                    <c:if test="${tr.status == 'AWAITING_PAYMENT' and (role == 'FAMILY' or role == 'ELDERLY')}">
                                        <a class="button button-small" href="${pageContext.request.contextPath}/admissions/${tr.admissionId}/sepay">Thanh toán <fmt:formatNumber value="${tr.invoiceBalance}"/> ₫</a>
                                    </c:if>
                                    <button type="button" class="button ${canReviewModal or canAccept ? '' : 'button-outline'}" data-open-detail="${tr.id}" aria-haspopup="dialog" aria-controls="detail-modal-${tr.id}" aria-describedby="tr-person-${tr.id}">
                                        <c:choose>
                                            <c:when test="${tr.priceBlocked}">Xem chi tiết</c:when>
                                            <c:when test="${canAccept}">Xem và xác nhận</c:when>
                                            <c:when test="${role == 'STAFF' and tr.status == 'PENDING'}">Chọn giường</c:when>
                                            <c:when test="${role == 'MANAGER' and tr.status == 'UNDER_REVIEW'}">Xem và duyệt</c:when>
                                            <c:otherwise>Xem chi tiết</c:otherwise>
                                        </c:choose>
                                        <svg class="adm-icon" viewBox="0 0 24 24" aria-hidden="true"><path d="m9 6 6 6-6 6"/></svg>
                                    </button>
                                </div>
                            </div>
                        </article>
                    </c:forEach>
                </div>
                <div class="adm-empty-card" id="tr-empty" style="display:none; margin-top:.85rem;">Không có yêu cầu chuyển giường nào khớp bộ lọc.</div>

                <c:forEach items="${transfers}" var="tr">
                    <c:set var="trTone" value="${tr.status == 'APPROVED' ? 'success' : (tr.status == 'REJECTED' or tr.status == 'CANCELLED') ? 'danger' : tr.status == 'UNDER_REVIEW' ? 'teal' : 'amber'}"/>
                    <c:set var="trStopped" value="${tr.status == 'REJECTED' or tr.status == 'CANCELLED'}"/>
                    <c:set var="isUpgrade" value="${tr.targetMonthlyPrice > tr.currentRoomPrice}"/>
                    <c:set var="allergyNorm" value="${fn:trim(fn:toLowerCase(tr.elderlyAllergies))}"/>
                    <c:set var="hasAllergyAlert" value="${not empty allergyNorm and allergyNorm != 'không' and allergyNorm != 'không dị ứng' and allergyNorm != 'không ghi nhận' and allergyNorm != 'khong' and allergyNorm != '-'}"/>
                    <c:set var="openStaffModal" value="${role == 'STAFF' and tr.status == 'PENDING'}"/>
                    <c:set var="openMgrModal" value="${role == 'MANAGER' and tr.status == 'UNDER_REVIEW'}"/>
                    <c:set var="canReviewModal" value="${openStaffModal or openMgrModal}"/>
                    <dialog class="modal workflow-card adm-modal-wide" id="detail-modal-${tr.id}" aria-labelledby="det-title-${tr.id}">
                        <div class="modal-head">
                            <div>
                                <div style="display:flex; flex-wrap:wrap; align-items:center; gap:.55rem;">
                                    <h2 id="det-title-${tr.id}" style="font-size:1.4rem;">
                                        ${openStaffModal ? 'Chi tiết & Đề xuất giường' : openMgrModal ? 'Chi tiết & Phê duyệt đổi phòng' : 'Chi tiết yêu cầu đổi phòng'} · Hồ sơ <c:out value="${tr.admissionCode}" default="HS-${tr.admissionId}"/>
                                    </h2>
                                    <span class="status-badge status-badge--${trTone}">
                                        <c:out value="${transferLabels[tr.status]}" default="${tr.status}"/>
                                    </span>
                                </div>
                                <p class="adm-action-lead" style="margin:.25rem 0 0;">
                                    <strong><c:out value="${tr.elderlyName}"/></strong> (<c:out value="${tr.elderlyGender}"/><c:if test="${not empty tr.elderlyAge}">, ${tr.elderlyAge} tuổi</c:if>)
                                    · Gửi lúc ${tr.requestedAtVi}<c:if test="${not empty tr.familyClean}"> · Người đăng ký: <c:out value="${tr.familyClean}"/></c:if>
                                </p>
                            </div>
                            <button type="button" class="modal-close" data-close-modal="detail-modal-${tr.id}" aria-label="Đóng">×</button>
                        </div>

                        <div class="adm-tr-steps" style="margin-top:.75rem;" aria-label="Tiến độ xử lý yêu cầu">
                            <div class="adm-tr-step is-done">
                                <span class="adm-tr-step-dot">1</span>
                                <span>Gửi yêu cầu</span>
                            </div>
                            <div class="adm-tr-step ${tr.status == 'PENDING' ? 'is-active' : (trStopped and empty tr.targetBedLabel) ? 'is-stop' : 'is-done'}">
                                <span class="adm-tr-step-dot">2</span>
                                <span>Nhân viên chọn giường</span>
                            </div>
                            <div class="adm-tr-step ${tr.status == 'UNDER_REVIEW' ? 'is-active' : (not empty tr.holdUntil or tr.status == 'AWAITING_PAYMENT' or tr.status == 'APPROVED') ? 'is-done' : (trStopped and not empty tr.targetBedLabel) ? 'is-stop' : ''}">
                                <span class="adm-tr-step-dot">3</span>
                                <span>Quản lý duyệt</span>
                            </div>
                            <div class="adm-tr-step ${tr.status == 'AWAITING_FAMILY' ? 'is-active' : not empty tr.acceptedAt ? 'is-done' : (trStopped and not empty tr.holdUntil) ? 'is-stop' : ''}">
                                <span class="adm-tr-step-dot">4</span>
                                <span>Gia đình / cư dân xác nhận</span>
                            </div>
                            <div class="adm-tr-step ${tr.status == 'AWAITING_PAYMENT' ? 'is-active' : tr.status == 'APPROVED' ? 'is-done' : ''}">
                                <span class="adm-tr-step-dot">5</span>
                                <span>${isUpgrade ? 'Thanh toán & hoàn tất' : 'Hoàn tất đổi phòng'}</span>
                            </div>
                        </div>

                        <div class="adm-quote-card ${isUpgrade ? 'adm-quote-card--warn' : 'adm-quote-card--ok'}" style="margin:.75rem 0 .6rem;">
                            <div class="adm-quote-head">
                                <span>${isUpgrade ? 'So sánh phòng & chi phí nâng cấp' : 'So sánh phòng muốn đổi'}</span>
                                <c:choose>
                                    <c:when test="${not empty tr.transferQuote}">
                                        <span>Chu kỳ hiện tại: đã ở ${tr.transferQuote.usedDays}/${tr.transferQuote.cycleDays} ngày · còn ${tr.transferQuote.remainingDays} ngày</span>
                                    </c:when>
                                    <c:when test="${not empty tr.invoiceCode}">
                                        <span>Hóa đơn <c:out value="${tr.invoiceShortCode}" default="${tr.invoiceCode}"/></span>
                                    </c:when>
                                </c:choose>
                            </div>
                            <div class="adm-quote-vs">
                                <div class="adm-quote-side">
                                    <small>${tr.status == 'APPROVED' ? 'Phòng cũ (trước đổi)' : 'Phòng hiện tại'}</small>
                                    <strong><c:out value="${tr.currentRoomTypeName}"/></strong>
                                    <c:if test="${not empty tr.currentBedLabel}"><span style="color:#475569; font-weight:600;"><c:out value="${tr.currentBedLabel}"/></span></c:if>
                                    <span><fmt:formatNumber value="${not empty tr.transferQuote ? tr.transferQuote.currentMonthly : tr.currentRoomPrice}"/> ₫ / tháng</span>
                                </div>
                                <div class="adm-quote-arrow" aria-hidden="true">→</div>
                                <div class="adm-quote-side adm-quote-side--new">
                                    <small>${tr.status == 'APPROVED' ? 'Phòng mới (đã chuyển)' : 'Phòng muốn đổi'}</small>
                                    <strong><c:out value="${tr.targetRoomTypeName}"/></strong>
                                    <c:if test="${not empty tr.targetBedLabel}"><span style="color:#15803d; font-weight:700;"><c:out value="${tr.targetBedLabel}"/></span></c:if>
                                    <span><fmt:formatNumber value="${not empty tr.transferQuote ? tr.transferQuote.targetMonthly : tr.targetMonthlyPrice}"/> ₫ / tháng</span>
                                </div>
                            </div>
                            <c:choose>
                                <c:when test="${tr.priceBlocked}">
                                    <p class="adm-callout adm-callout--error" role="alert">Giá phòng đề xuất thấp hơn giá trong hợp đồng. Vui lòng hủy hoặc từ chối yêu cầu này để chọn phòng khác.</p>
                                </c:when>
                                <c:when test="${not empty tr.invoiceCode}">
                                    <div class="adm-quote-rows">
                                        <c:if test="${tr.status == 'AWAITING_PAYMENT' and not empty tr.holdUntil}">
                                            <div class="adm-quote-row"><span>Giữ giường đến</span><strong><fmt:formatDate value="${tr.holdUntil}" pattern="HH:mm dd/MM/yyyy"/></strong></div>
                                        </c:if>
                                        <c:if test="${isUpgrade}">
                                            <div class="adm-quote-row"><span>Chênh lệch theo tháng</span><strong>+<fmt:formatNumber value="${tr.targetMonthlyPrice - tr.currentRoomPrice}"/> ₫ / tháng</strong></div>
                                        </c:if>
                                        <c:if test="${tr.offerTotal > 0}">
                                            <div class="adm-quote-row"><span>Tính bù ${tr.offerDays} ngày còn lại</span><strong><fmt:formatNumber value="${tr.offerFee}"/> ₫</strong></div>
                                            <div class="adm-quote-row"><span>Thuế VAT (10%)</span><strong><fmt:formatNumber value="${tr.offerVat}"/> ₫</strong></div>
                                        </c:if>
                                        <div class="adm-quote-row adm-quote-row--total">
                                            <span>${tr.invoiceBalance > 0 ? 'Cần thanh toán để hoàn tất đổi phòng' : 'Đã thanh toán đủ'}</span>
                                            <strong style="color:${tr.invoiceBalance > 0 ? '#b45309' : '#15803d'};"><fmt:formatNumber value="${tr.invoiceBalance > 0 ? tr.invoiceBalance : tr.invoiceTotal}"/> ₫</strong>
                                        </div>
                                    </div>
                                </c:when>
                                <c:when test="${tr.status == 'AWAITING_FAMILY'}">
                                    <div class="adm-quote-rows">
                                        <div class="adm-quote-row"><span>Hạn xác nhận và thanh toán (nếu có)</span><strong><fmt:formatDate value="${tr.holdUntil}" pattern="HH:mm dd/MM/yyyy"/></strong></div>
                                        <div class="adm-quote-row"><span>Chênh lệch mỗi tháng</span><strong><fmt:formatNumber value="${tr.targetMonthlyPrice - tr.currentRoomPrice}"/> ₫</strong></div>
                                        <c:if test="${tr.offerTotal > 0}">
                                            <div class="adm-quote-row"><span>Phí nâng hạng cho ${tr.offerDays} ngày</span><strong><fmt:formatNumber value="${tr.offerFee}"/> ₫</strong></div>
                                            <div class="adm-quote-row"><span>Thuế VAT (10%)</span><strong><fmt:formatNumber value="${tr.offerVat}"/> ₫</strong></div>
                                        </c:if>
                                        <div class="adm-quote-row adm-quote-row--total"><span>Tổng cần trả sau khi đồng ý</span><strong><fmt:formatNumber value="${tr.offerTotal}"/> ₫</strong></div>
                                    </div>
                                </c:when>
                                <c:when test="${not empty tr.transferQuote and tr.transferQuote.totalDue > 0}">
                                    <div class="adm-quote-rows">
                                        <div class="adm-quote-row"><span>Chênh lệch mỗi tháng</span><strong>+<fmt:formatNumber value="${tr.transferQuote.monthlyDiff}"/> ₫ / tháng</strong></div>
                                        <div class="adm-quote-row"><span>Tính bù ${tr.transferQuote.remainingDays}/${tr.transferQuote.cycleDays} ngày còn lại</span><strong><fmt:formatNumber value="${tr.transferQuote.proratedRoomFee}"/> ₫</strong></div>
                                        <div class="adm-quote-row"><span>Thuế VAT (10%)</span><strong><fmt:formatNumber value="${tr.transferQuote.vatFee}"/> ₫</strong></div>
                                        <div class="adm-quote-row adm-quote-row--total"><span>Tổng dự kiến sau khi gia đình đồng ý</span><strong><fmt:formatNumber value="${tr.transferQuote.totalDue}"/> ₫</strong></div>
                                    </div>
                                </c:when>
                                <c:when test="${not trStopped}">
                                    <div class="adm-quote-rows">
                                        <div class="adm-quote-row adm-quote-row--total">
                                            <span>Chi phí phát sinh thêm</span>
                                            <strong style="color:#15803d;">0 ₫</strong>
                                        </div>
                                    </div>
                                </c:when>
                                <c:when test="${isUpgrade}">
                                    <div class="adm-quote-rows">
                                        <div class="adm-quote-row"><span>Chênh lệch giá tháng (nâng cấp)</span><strong>+<fmt:formatNumber value="${tr.targetMonthlyPrice - tr.currentRoomPrice}"/> ₫ / tháng (chưa phát hành hóa đơn)</strong></div>
                                    </div>
                                </c:when>
                            </c:choose>
                        </div>

                        <c:if test="${tr.status == 'AWAITING_FAMILY'}">
                            <c:choose>
                                <c:when test="${tr.offerExpired}">
                                    <p role="alert">Đã hết hạn giữ giường. Cư dân vẫn ở phòng hiện tại.</p>
                                </c:when>
                                <c:when test="${role == 'FAMILY' or role == 'ELDERLY'}">
                                    <form method="post" action="${pageContext.request.contextPath}/admissions/transfers">
                                        <input type="hidden" name="csrf" value="${csrf}">
                                        <input type="hidden" name="admissionId" value="${tr.admissionId}">
                                        <input type="hidden" name="transferId" value="${tr.id}">
                                        <c:if test="${not tr.priceBlocked}">
                                            <p>${tr.offerTotal > 0 ? 'Sau khi xác nhận đồng ý, hệ thống sẽ phát hành hóa đơn. Cư dân chỉ chuyển phòng khi đã thanh toán đủ.' : 'Hệ thống sẽ chuyển phòng và lập phụ lục ngay khi đồng ý.'} Nếu từ chối, cư dân vẫn ở phòng hiện tại.</p>
                                            <label class="adm-check-card">
                                                <input type="checkbox" name="agreed" value="yes" required>
                                                <span>Tôi đồng ý chuyển sang <c:out value="${tr.targetBedLabel}"/> với giá <fmt:formatNumber value="${tr.targetMonthlyPrice}"/> ₫/tháng và phí phát sinh <fmt:formatNumber value="${tr.offerTotal}"/> ₫.</span>
                                            </label>
                                        </c:if>
                                        <div class="adm-btn-row">
                                            <c:if test="${not tr.priceBlocked}">
                                                <button class="button" type="submit" name="action" value="acceptTransfer">${tr.offerTotal > 0 ? 'Đồng ý và thanh toán' : 'Đồng ý chuyển phòng'}</button>
                                            </c:if>
                                            <button class="button button-outline adm-btn-danger-outline" type="submit" name="action" value="declineTransfer" formnovalidate>Từ chối đề xuất</button>
                                        </div>
                                    </form>
                                </c:when>
                                <c:when test="${not tr.priceBlocked}"><p>Đang giữ giường mới để gia đình hoặc người cao tuổi xác nhận. Cư dân vẫn ở phòng hiện tại.</p></c:when>
                            </c:choose>
                        </c:if>

                        <c:choose>
                            <c:when test="${canReviewModal}">
                                <form class="workflow-action" style="margin-top:.35rem;" method="post" action="${pageContext.request.contextPath}/admissions/transfers">
                                    <input type="hidden" name="csrf" value="${csrf}">
                                    <input type="hidden" name="admissionId" value="${tr.admissionId}">
                                    <input type="hidden" name="transferId" value="${tr.id}">

                                    <div class="adm-med-compare">
                                        <div class="adm-med-box adm-med-box--target">
                                            <div class="adm-med-box-head">
                                                <strong>1. Bệnh án cư dân cần chuyển</strong>
                                                <c:if test="${tr.hasMedicalFile}">
                                                    <a class="adm-row-action" href="${pageContext.request.contextPath}/admissions/${tr.admissionId}/medical" target="_blank" rel="noopener">Mở file bệnh án ↗</a>
                                                </c:if>
                                            </div>
                                            <div class="adm-med-row-item"><small>Tiền sử bệnh</small><span><c:out value="${tr.elderlyHistory}"/></span></div>
                                            <div class="adm-med-row-item ${hasAllergyAlert ? 'adm-med-row-item--alert' : ''}">
                                                <small>Dị ứng</small><span><c:out value="${tr.elderlyAllergies}"/></span>
                                            </div>
                                            <div class="adm-med-row-item"><small>Nhu cầu chăm sóc</small><span><c:out value="${tr.elderlyCare}"/></span></div>
                                            <div class="adm-med-row-item"><small>Lý do xin đổi phòng</small><span><c:out value="${tr.reason}"/></span></div>
                                        </div>

                                        <div class="adm-med-box">
                                            <div class="adm-med-box-head">
                                                <strong>${role == 'MANAGER' and not empty tr.targetBedId ? '2. Giường Nhân viên đề xuất & Người cùng phòng' : '2. Chọn giường trống & Đối chiếu người cùng phòng'}</strong>
                                            </div>

                                            <c:choose>
                                                <c:when test="${tr.priceBlocked}">
                                                    <p>Không thể chọn giường cho yêu cầu này.</p>
                                                </c:when>
                                                <c:when test="${role == 'MANAGER' and not empty tr.targetBedId}">
                                                    <div class="adm-occ-room-card" style="border-color:#15803d; background:#f4fbf6;">
                                                        <div class="adm-occ-room-head">
                                                            <strong>Đề xuất: <c:out value="${tr.targetBedLabel}"/></strong>
                                                            <label class="adm-occ-bed-label">
                                                                <input type="radio" name="bed" value="${tr.targetBedId}" checked> Chọn giường này
                                                            </label>
                                                        </div>
                                                        <c:if test="${not empty tr.reviewNote}">
                                                            <div style="font-size:.82rem; color:#166534;"><strong>Nhận xét Nhân viên:</strong> <c:out value="${tr.reviewNote}"/></div>
                                                        </c:if>
                                                        <c:choose>
                                                            <c:when test="${empty tr.proposedRoomOccupants}">
                                                                <div class="adm-occ-empty">Phòng đề xuất trống hoàn toàn — chưa có cư dân ở cùng.</div>
                                                            </c:when>
                                                            <c:otherwise>
                                                                <c:forEach items="${tr.proposedRoomOccupants}" var="occ">
                                                                    <div class="adm-occ-person">
                                                                        <div class="adm-occ-person-head">
                                                                            <span>Giường <c:out value="${occ.bedNumber}"/> · <c:out value="${occ.elderlyName}"/> (<c:out value="${occ.gender}"/><c:if test="${not empty occ.elderlyAge}">, ${occ.elderlyAge}t</c:if>)</span>
                                                                            <c:if test="${occ.hasMedicalFile}">
                                                                                <a href="${pageContext.request.contextPath}/admissions/${occ.admissionId}/medical" target="_blank" rel="noopener">File bệnh án ↗</a>
                                                                            </c:if>
                                                                        </div>
                                                                        <span><strong>Tiền sử:</strong> <c:out value="${occ.history}"/></span>
                                                                        <span><strong>Dị ứng:</strong> <c:out value="${occ.allergies}"/> · <strong>Chăm sóc:</strong> <c:out value="${occ.care}"/></span>
                                                                    </div>
                                                                </c:forEach>
                                                            </c:otherwise>
                                                        </c:choose>
                                                    </div>

                                                    <c:if test="${not empty tr.availableBedRooms}">
                                                        <details class="adm-alt-beds">
                                                            <summary>
                                                                <span>Hoặc chọn giường trống khác (${fn:length(tr.availableBeds)} giường trống)</span>
                                                                <span>Mở rộng ▾</span>
                                                            </summary>
                                                            <div class="adm-occ-room-list" style="max-height:15rem;">
                                                                <c:forEach items="${tr.availableBedRooms}" var="rm">
                                                                    <div class="adm-occ-room-card">
                                                                        <div class="adm-occ-room-head">
                                                                            <strong>Phòng <c:out value="${rm.roomNumber}"/> (<c:out value="${rm.building}"/> · Tầng ${rm.floor})</strong>
                                                                            <span class="adm-room-sub-line" style="display:inline;">Còn ${fn:length(rm.beds)}/${rm.roomCapacity} giường</span>
                                                                        </div>
                                                                        <c:choose>
                                                                            <c:when test="${empty rm.occupantsDetail}">
                                                                                <div class="adm-occ-empty">Phòng trống hoàn toàn — chưa có cư dân ở cùng.</div>
                                                                            </c:when>
                                                                            <c:otherwise>
                                                                                <c:forEach items="${rm.occupantsDetail}" var="occ">
                                                                                    <div class="adm-occ-person">
                                                                                        <div class="adm-occ-person-head">
                                                                                            <span>Giường <c:out value="${occ.bedNumber}"/> · <c:out value="${occ.elderlyName}"/> (<c:out value="${occ.gender}"/><c:if test="${not empty occ.elderlyAge}">, ${occ.elderlyAge}t</c:if>)</span>
                                                                                            <c:if test="${occ.hasMedicalFile}">
                                                                                                <a href="${pageContext.request.contextPath}/admissions/${occ.admissionId}/medical" target="_blank" rel="noopener">Bệnh án ↗</a>
                                                                                            </c:if>
                                                                                        </div>
                                                                                        <span><strong>Bệnh án:</strong> <c:out value="${occ.history}"/></span>
                                                                                        <span><strong>Dị ứng:</strong> <c:out value="${occ.allergies}"/> · <strong>Chăm sóc:</strong> <c:out value="${occ.care}"/></span>
                                                                                    </div>
                                                                                </c:forEach>
                                                                            </c:otherwise>
                                                                        </c:choose>
                                                                        <div class="adm-occ-bed-radios">
                                                                            <c:forEach items="${rm.beds}" var="bed">
                                                                                <c:if test="${bed.id != tr.targetBedId}">
                                                                                    <label class="adm-occ-bed-label">
                                                                                        <input type="radio" name="bed" value="${bed.id}"> Chọn Giường <c:out value="${bed.bedNumber}"/>
                                                                                    </label>
                                                                                </c:if>
                                                                            </c:forEach>
                                                                        </div>
                                                                    </div>
                                                                </c:forEach>
                                                            </div>
                                                        </details>
                                                    </c:if>
                                                </c:when>
                                                <c:otherwise>
                                                    <c:choose>
                                                        <c:when test="${empty tr.availableBedRooms}">
                                                            <p class="adm-callout adm-callout--warn" style="margin:0;">Hiện không còn giường trống phù hợp loại phòng này.</p>
                                                        </c:when>
                                                        <c:otherwise>
                                                            <div class="adm-occ-room-list">
                                                                <c:forEach items="${tr.availableBedRooms}" var="rm" varStatus="rmLoop">
                                                                    <div class="adm-occ-room-card">
                                                                        <div class="adm-occ-room-head">
                                                                            <strong>Phòng <c:out value="${rm.roomNumber}"/> (<c:out value="${rm.building}"/> · Tầng ${rm.floor})</strong>
                                                                            <span class="adm-room-sub-line" style="display:inline;">Còn ${fn:length(rm.beds)}/${rm.roomCapacity} giường</span>
                                                                        </div>
                                                                        <c:choose>
                                                                            <c:when test="${empty rm.occupantsDetail}">
                                                                                <div class="adm-occ-empty">Phòng trống hoàn toàn — chưa có cư dân ở cùng.</div>
                                                                            </c:when>
                                                                            <c:otherwise>
                                                                                <c:forEach items="${rm.occupantsDetail}" var="occ">
                                                                                    <div class="adm-occ-person">
                                                                                        <div class="adm-occ-person-head">
                                                                                            <span>Giường <c:out value="${occ.bedNumber}"/> · <c:out value="${occ.elderlyName}"/> (<c:out value="${occ.gender}"/><c:if test="${not empty occ.elderlyAge}">, ${occ.elderlyAge}t</c:if>)</span>
                                                                                            <c:if test="${occ.hasMedicalFile}">
                                                                                                <a href="${pageContext.request.contextPath}/admissions/${occ.admissionId}/medical" target="_blank" rel="noopener">Bệnh án ↗</a>
                                                                                            </c:if>
                                                                                        </div>
                                                                                        <span><strong>Tiền sử:</strong> <c:out value="${occ.history}"/></span>
                                                                                        <span><strong>Dị ứng:</strong> <c:out value="${occ.allergies}"/> · <strong>Chăm sóc:</strong> <c:out value="${occ.care}"/></span>
                                                                                    </div>
                                                                                </c:forEach>
                                                                            </c:otherwise>
                                                                        </c:choose>
                                                                        <div class="adm-occ-bed-radios">
                                                                            <c:forEach items="${rm.beds}" var="bed" varStatus="bedLoop">
                                                                                <label class="adm-occ-bed-label">
                                                                                    <input type="radio" name="bed" value="${bed.id}" ${rmLoop.first and bedLoop.first ? 'checked' : ''} required>
                                                                                    Chọn Giường <c:out value="${bed.bedNumber}"/>
                                                                                </label>
                                                                            </c:forEach>
                                                                        </div>
                                                                    </div>
                                                                </c:forEach>
                                                            </div>
                                                        </c:otherwise>
                                                    </c:choose>
                                                </c:otherwise>
                                            </c:choose>
                                        </div>
                                    </div>

                                    <label>
                                        ${role == 'STAFF' ? 'Nhận xét mức độ phù hợp bệnh án gửi Quản lý (hoặc lý do từ chối)' : 'Ghi chú duyệt / lý do từ chối'}
                                        <textarea name="note" maxlength="500" placeholder="${role == 'STAFF' ? 'Ví dụ: Bệnh án phù hợp, không dị ứng chéo với cư dân cùng phòng...' : 'Ghi chú duyệt hoặc lý do từ chối...'}" ${role == 'STAFF' ? 'required' : ''}></textarea>
                                    </label>
                                    <c:if test="${not tr.priceBlocked and (not empty tr.availableBeds or (role == 'MANAGER' and not empty tr.targetBedId))}">
                                        <label class="adm-check-card">
                                            <input type="checkbox" name="agreed" value="yes">
                                            ${role == 'STAFF'
                                                ? 'Xác nhận đã đối chiếu bệnh án cư dân và người cùng phòng phù hợp để gửi Quản lý duyệt'
                                                : 'Xác nhận giữ giường và gửi đề xuất cho gia đình xem xét'}
                                        </label>
                                    </c:if>
                                    <div class="adm-btn-row">
                                        <c:choose>
                                            <c:when test="${role == 'STAFF' and not empty tr.availableBeds}">
                                                <button class="button" name="action" value="proposeTransferBed">Gửi Quản lý duyệt</button>
                                            </c:when>
                                            <c:when test="${not tr.priceBlocked and role == 'MANAGER' and (not empty tr.availableBeds or not empty tr.targetBedId)}">
                                                <button class="button" name="action" value="approveTransfer">Duyệt và gửi gia đình</button>
                                            </c:when>
                                        </c:choose>
                                        <button class="button button-outline adm-btn-danger-outline" name="action" value="rejectTransfer" formnovalidate>Từ chối</button>
                                        <button type="button" class="button button-outline" data-close-modal="detail-modal-${tr.id}">Đóng</button>
                                    </div>
                                </form>
                            </c:when>
                            <c:otherwise>
                                <div class="adm-med-compare" style="margin-top:.5rem;">
                                    <div class="adm-med-box adm-med-box--target">
                                        <div class="adm-med-box-head">
                                            <strong>Bệnh án &amp; Lý do đổi phòng</strong>
                                            <c:if test="${tr.hasMedicalFile}">
                                                <a class="adm-row-action" href="${pageContext.request.contextPath}/admissions/${tr.admissionId}/medical" target="_blank" rel="noopener">Mở file bệnh án ↗</a>
                                            </c:if>
                                        </div>
                                        <div class="adm-med-row-item"><small>Tiền sử bệnh</small><span><c:out value="${tr.elderlyHistory}"/></span></div>
                                        <div class="adm-med-row-item ${hasAllergyAlert ? 'adm-med-row-item--alert' : ''}">
                                            <small>Dị ứng</small><span><c:out value="${tr.elderlyAllergies}"/></span>
                                        </div>
                                        <div class="adm-med-row-item"><small>Nhu cầu chăm sóc</small><span><c:out value="${tr.elderlyCare}"/></span></div>
                                        <div class="adm-med-row-item"><small>Lý do đổi phòng</small><span><c:out value="${tr.reason}"/></span></div>
                                    </div>
                                    <div class="adm-med-box">
                                        <div class="adm-med-box-head">
                                            <strong>Thông tin giường &amp; Kết quả xử lý</strong>
                                        </div>
                                        <div class="adm-med-row-item">
                                            <small>${tr.status == 'APPROVED' ? 'Giường mới đã chuyển vào' : 'Giường được xếp / đề xuất'}</small>
                                            <span>
                                                <c:choose>
                                                    <c:when test="${not empty tr.targetBedLabel}"><c:out value="${tr.targetBedLabel}"/></c:when>
                                                    <c:otherwise>Chưa xếp giường cụ thể</c:otherwise>
                                                </c:choose>
                                            </span>
                                        </div>
                                        <c:if test="${not empty tr.reviewNote and not fn:startsWith(tr.reviewNote, 'Giữ ')}">
                                            <div class="adm-med-row-item"><small>Phản hồi xử lý</small><span><c:out value="${tr.reviewNote}"/></span></div>
                                        </c:if>
                                        <c:choose>
                                            <c:when test="${not empty tr.proposedRoomOccupants}">
                                                <div class="adm-med-row-item">
                                                    <small>Cư dân cùng phòng (${fn:length(tr.proposedRoomOccupants)})</small>
                                                    <div style="display:grid; gap:.35rem; margin-top:.2rem;">
                                                        <c:forEach items="${tr.proposedRoomOccupants}" var="occ">
                                                            <div class="adm-occ-person">
                                                                <div class="adm-occ-person-head">
                                                                    <span>Giường <c:out value="${occ.bedNumber}"/> · <c:out value="${occ.elderlyName}"/> (<c:out value="${occ.gender}"/><c:if test="${not empty occ.elderlyAge}">, ${occ.elderlyAge}t</c:if>)</span>
                                                                </div>
                                                                <c:if test="${role == 'STAFF' or role == 'MANAGER' or role == 'DOCTOR' or role == 'NURSE'}">
                                                                    <span><strong>Tiền sử:</strong> <c:out value="${occ.history}"/></span>
                                                                    <span><strong>Dị ứng:</strong> <c:out value="${occ.allergies}"/></span>
                                                                </c:if>
                                                            </div>
                                                        </c:forEach>
                                                    </div>
                                                </div>
                                            </c:when>
                                            <c:when test="${not empty tr.targetBedLabel and (role == 'STAFF' or role == 'MANAGER')}">
                                                <div class="adm-occ-empty">Không có cư dân khác ở cùng trong phòng này.</div>
                                            </c:when>
                                        </c:choose>
                                    </div>
                                </div>
                                <div class="adm-tr-foot" style="margin-top:.85rem;">
                                    <div class="adm-tr-foot-left">
                                        <a class="button button-outline button-small" href="${pageContext.request.contextPath}/admissions/${tr.admissionId}">Chi tiết hồ sơ <c:out value="${tr.admissionCode}" default="HS-${tr.admissionId}"/></a>
                                        <c:if test="${not empty tr.invoiceCode}">
                                            <a class="button button-outline button-small" href="${pageContext.request.contextPath}/billing/${tr.admissionId}/${tr.invoiceId}.pdf" target="_blank" rel="noopener">Hóa đơn PDF</a>
                                        </c:if>
                                        <c:if test="${(tr.status == 'AWAITING_FAMILY' and (role == 'STAFF' or role == 'MANAGER')) or (tr.status == 'PENDING' or tr.status == 'UNDER_REVIEW' or (tr.status == 'AWAITING_PAYMENT' and tr.invoiceVerified == 0)) and (role == 'FAMILY' or role == 'ELDERLY' or role == 'STAFF' or role == 'MANAGER')}">
                                            <form method="post" action="${pageContext.request.contextPath}/admissions/transfers" style="margin:0;">
                                                <input type="hidden" name="csrf" value="${csrf}">
                                                <input type="hidden" name="admissionId" value="${tr.admissionId}">
                                                <input type="hidden" name="transferId" value="${tr.id}">
                                                <button type="submit" name="action" value="cancelTransfer" class="button button-outline button-small adm-btn-danger-outline">${(tr.status == 'AWAITING_FAMILY' or tr.status == 'AWAITING_PAYMENT') and (role == 'STAFF' or role == 'MANAGER') ? 'Thu hồi giữ giường' : 'Hủy yêu cầu'}</button>
                                            </form>
                                        </c:if>
                                    </div>
                                    <div class="adm-tr-foot-right">
                                        <c:if test="${tr.status == 'AWAITING_PAYMENT' and (role == 'FAMILY' or role == 'ELDERLY')}">
                                            <a class="button button-small" href="${pageContext.request.contextPath}/admissions/${tr.admissionId}/sepay">Thanh toán SePay (<fmt:formatNumber value="${tr.invoiceBalance}"/> ₫) →</a>
                                        </c:if>
                                        <button type="button" class="button button-outline button-small" data-close-modal="detail-modal-${tr.id}">Đóng</button>
                                    </div>
                                </div>
                            </c:otherwise>
                        </c:choose>
                    </dialog>
                </c:forEach>
            </c:otherwise>
        </c:choose>
    </main>
    <%@ include file="admission-footer.jspf" %>
    <script>
        (function () {
            var toggleCreate = document.getElementById('toggle-create-transfer');
            var createModal = document.getElementById('create-transfer-modal');
            if (toggleCreate && createModal && typeof createModal.showModal === 'function') {
                toggleCreate.addEventListener('click', function () {
                    createModal.showModal();
                });
            }
            <c:if test="${openCreateTransferModal}">
                if (createModal && typeof createModal.showModal === 'function') {
                    createModal.showModal();
                }
            </c:if>

            var reason = document.getElementById('tr-create-reason');
            var submitRequest = document.getElementById('tr-create-submit');
            if (reason) {
                function updateNoteCount() {
                    document.getElementById('tr-note-count').textContent = reason.value.length + '/' + reason.maxLength;
                }
                reason.addEventListener('input', updateNoteCount);
                updateNoteCount();
            }
            var comparisonVersion = 0;
            var ctx = '${pageContext.request.contextPath}';
            var staySel = document.getElementById('tr-create-admission');
            var rtSel = document.getElementById('tr-create-roomtype');
            var quoteBox = document.getElementById('tr-create-quote');
            var compareBox = document.getElementById('tr-staff-compare');
            var targetNameEl = document.getElementById('tr-staff-target-name');
            var targetPdfEl = document.getElementById('tr-staff-target-pdf');
            var targetMetaEl = document.getElementById('tr-staff-target-meta');
            var targetHistoryEl = document.getElementById('tr-staff-target-history');
            var targetAllergiesEl = document.getElementById('tr-staff-target-allergies');
            var targetCareEl = document.getElementById('tr-staff-target-care');
            var roomsContainer = document.getElementById('tr-staff-rooms-container');

            function fmtVnd(n) { return Number(n || 0).toLocaleString('vi-VN'); }
            function esc(s) {
                var div = document.createElement('div');
                div.textContent = s == null ? '' : String(s);
                return div.innerHTML;
            }

            async function renderStaffComparison() {
                var currentVersion = ++comparisonVersion;
                if (!compareBox || !roomsContainer || !staySel || !rtSel) { return; }
                submitRequest.disabled = false;
                var sOpt = staySel.options[staySel.selectedIndex];
                var rOpt = rtSel.options[rtSel.selectedIndex];
                if (!sOpt || !sOpt.value) {
                    roomsContainer.replaceChildren();
                    compareBox.style.display = 'none';
                    return;
                }
                compareBox.style.display = '';
                var admId = sOpt.value;
                var name = sOpt.getAttribute('data-elderly-name') || '';
                var gender = sOpt.getAttribute('data-elderly-gender') || '';
                var age = sOpt.getAttribute('data-elderly-age') || '';
                targetNameEl.textContent = 'Bệnh án: ' + name + (age ? ' (' + gender + ', ' + age + ' tuổi)' : '');
                targetMetaEl.textContent = sOpt.getAttribute('data-cur-room') || '';
                targetHistoryEl.textContent = sOpt.getAttribute('data-elderly-history') || '';
                targetAllergiesEl.textContent = sOpt.getAttribute('data-elderly-allergies') || '';
                targetCareEl.textContent = sOpt.getAttribute('data-elderly-care') || '';
                if (targetPdfEl) {
                    if (sOpt.getAttribute('data-has-medical') === 'true') {
                        targetPdfEl.style.display = '';
                        targetPdfEl.href = ctx + '/admissions/' + admId + '/medical';
                    } else {
                        targetPdfEl.style.display = 'none';
                    }
                }

                if (!rOpt || !rOpt.value) {
                    roomsContainer.innerHTML = '<div class="adm-occ-person">Chọn loại phòng để xem giường trống và bệnh án của người cùng phòng.</div>';
                    return;
                }
                submitRequest.disabled = true;
                roomsContainer.textContent = 'Đang tìm giường phù hợp…';
                var rooms;
                try {
                    var params = new URLSearchParams({admissionId: admId, roomType: rOpt.value});
                    var response = await fetch(ctx + '/admissions/transfer-options?' + params, {cache: 'no-store'});
                    if (!response.ok) throw new Error();
                    rooms = await response.json();
                    if (currentVersion !== comparisonVersion) return;
                } catch (err) {
                    if (currentVersion !== comparisonVersion) return;
                    roomsContainer.textContent = 'Không tải được danh sách giường.';
                    var retry = document.createElement('button');
                    retry.type = 'button';
                    retry.className = 'button button-outline';
                    retry.textContent = 'Thử lại';
                    retry.addEventListener('click', renderStaffComparison);
                    roomsContainer.appendChild(retry);
                    return;
                }
                if (!rooms.length) {
                    roomsContainer.innerHTML = '<div class="adm-callout adm-callout--warn" style="margin:0;">Không còn phòng trống phù hợp cho loại phòng này.</div>';
                    return;
                }
                var html = [];
                rooms.forEach(function (rm, idx) {
                    html.push('<div class="adm-occ-room-card">');
                    html.push('<div class="adm-occ-room-head"><strong>Phòng ' + esc(rm.roomNumber) + ' (' + esc(rm.building) + ' · Tầng ' + esc(rm.floor) + ')</strong>'
                        + '<span class="adm-room-sub-line" style="display:inline;">Còn ' + esc(rm.beds.length) + '/' + esc(rm.roomCapacity) + ' giường</span></div>');
                    var occs = rm.occupantsDetail || [];
                    if (!occs.length) {
                        html.push('<div class="adm-occ-empty">Phòng chưa có cư dân.</div>');
                    } else {
                        occs.forEach(function (occ) {
                            var pdfLink = occ.hasMedicalFile ? '<a href="' + ctx + '/admissions/' + esc(occ.admissionId) + '/medical" target="_blank" rel="noopener">File bệnh án</a>' : '';
                            var ageText = occ.elderlyAge ? ', ' + esc(occ.elderlyAge) + 't' : '';
                            html.push('<div class="adm-occ-person">'
                                + '<div class="adm-occ-person-head"><span>Giường ' + esc(occ.bedNumber) + ' · ' + esc(occ.elderlyName) + ' (' + esc(occ.gender) + ageText + ')</span>' + pdfLink + '</div>'
                                + '<span><strong>Tiền sử:</strong> ' + esc(occ.history) + '</span>'
                                + '<span><strong>Dị ứng:</strong> ' + esc(occ.allergies) + ' · <strong>Chăm sóc:</strong> ' + esc(occ.care) + '</span>'
                                + '</div>');
                        });
                    }
                    html.push('<div class="adm-occ-bed-radios">');
                    rm.beds.forEach(function (bed, bIdx) {
                        var checkedAttr = (idx === 0 && bIdx === 0) ? ' checked' : '';
                        html.push('<label class="adm-occ-bed-label"><input type="radio" name="bed" value="' + esc(bed.id) + '" required' + checkedAttr + '> Giường ' + esc(bed.bedNumber) + '</label>');
                    });
                    html.push('</div></div>');
                });
                roomsContainer.innerHTML = html.join('');
                submitRequest.disabled = !roomsContainer.querySelector('input[name="bed"]');
            }

            function updateCreateQuote() {
                if (!staySel || !rtSel || !quoteBox) { return; }
                var sOpt = staySel.options[staySel.selectedIndex];
                var curPrice = sOpt && sOpt.value ? Number(sOpt.dataset.curPrice) : NaN;
                rtSel.disabled = !Number.isFinite(curPrice);
                var hasRoomType = false;
                Array.from(rtSel.options).forEach(function (option) {
                    if (!option.value) return;
                    var price = Number(option.dataset.price);
                    var blocked = rtSel.disabled || !Number.isFinite(price) || price < curPrice;
                    if (!blocked) hasRoomType = true;
                    if (blocked && option.selected) rtSel.value = '';
                    option.hidden = blocked;
                    option.disabled = blocked;
                });
                rtSel.options[0].textContent = rtSel.disabled ? 'Chọn cư dân trước'
                    : hasRoomType ? 'Chọn loại phòng mới' : 'Không có loại phòng đủ điều kiện về giá';
                var rOpt = rtSel.options[rtSel.selectedIndex];
                renderStaffComparison();
                // Keep prices and locations in the native menu, with a short label in each closed field.
                staySel.nextElementSibling.textContent = sOpt && sOpt.dataset.label || '';
                rtSel.nextElementSibling.textContent = rOpt && rOpt.dataset.label || '';
                var hint = document.getElementById('tr-create-hint');
                quoteBox.hidden = !sOpt || !sOpt.value || !rOpt || !rOpt.value;
                hint.hidden = !quoteBox.hidden;
                if (quoteBox.hidden) {
                    return;
                }
                var curRoomName = sOpt.getAttribute('data-cur-room') || 'Phòng hiện tại';
                var remDays = Number(sOpt.dataset.remainingDays);
                var cycleDays = Number(sOpt.dataset.cycleDays);
                var tgtPrice = Number(rOpt.getAttribute('data-price') || 0);
                var isUpgrade = tgtPrice > curPrice;
                var diff = Math.max(0, tgtPrice - curPrice);
                var prorated = isUpgrade ? Math.round(diff * remDays / cycleDays) : 0;
                var vat = isUpgrade ? Math.round(prorated * 0.1) : 0;
                var total = prorated + vat;
                document.getElementById('tr-price-current').textContent = fmtVnd(curPrice) + ' ₫/tháng';
                document.getElementById('tr-price-new').textContent = fmtVnd(tgtPrice) + ' ₫/tháng';
                document.getElementById('tr-current-location').textContent = curRoomName;
                document.getElementById('tr-new-capacity').textContent = rOpt.dataset.label + ' · ' + rOpt.dataset.available + ' giường trống';
                document.getElementById('tr-price-total').textContent = fmtVnd(total) + ' ₫';
                document.getElementById('tr-price-period').textContent = isUpgrade
                    ? remDays + ' ngày còn lại · Đã gồm VAT' : 'Không thu thêm phí';
                document.getElementById('tr-price-detail').textContent = isUpgrade
                    ? 'Chênh lệch ' + fmtVnd(diff) + ' ₫/tháng × ' + remDays + '/' + cycleDays + ' ngày = ' + fmtVnd(prorated)
                      + ' ₫. Thuế VAT (10%) là ' + fmtVnd(vat) + ' ₫.'
                    : 'Chuyển phòng ngay khi gia đình hoặc cư dân đồng ý.';
            }
            if (staySel) { staySel.addEventListener('change', updateCreateQuote); }
            if (rtSel) { rtSel.addEventListener('change', updateCreateQuote); }
            updateCreateQuote();

            document.querySelectorAll('[data-open-detail]').forEach(function (btn) {
                btn.addEventListener('click', function () {
                    var dlg = document.getElementById('detail-modal-' + btn.getAttribute('data-open-detail'));
                    if (dlg && typeof dlg.showModal === 'function') { dlg.showModal(); }
                });
            });
            const linkedTransfer = new URLSearchParams(window.location.search).get('transferId');
            if (linkedTransfer && /^[1-9][0-9]*$/.test(linkedTransfer)) {
                const dialog = document.getElementById('detail-modal-' + linkedTransfer);
                if (dialog && !dialog.open && typeof dialog.showModal === 'function') dialog.showModal();
            }
            document.querySelectorAll('[data-close-modal]').forEach(function (btn) {
                btn.addEventListener('click', function () {
                    var dlg = document.getElementById(btn.getAttribute('data-close-modal'));
                    if (dlg) { dlg.close(); }
                });
            });
            document.querySelectorAll('dialog.modal').forEach(function (dlg) {
                dlg.addEventListener('click', function (ev) {
                    if (ev.target === dlg) { dlg.close(); }
                });
            });

            var qInput = document.getElementById('tr-q');
            var sSel = document.getElementById('tr-status');
            var resetBtn = document.getElementById('tr-reset');
            var countEl = document.getElementById('tr-count');
            var emptyEl = document.getElementById('tr-empty');
            var kpiBtns = Array.prototype.slice.call(document.querySelectorAll('[data-tr-kpi]'));
            var list = document.querySelector('.adm-tr-list');
            var rows = Array.prototype.slice.call(document.querySelectorAll('[data-tr-row]'));
            if (!rows.length) { return; }

            function syncKpiActive(st) {
                kpiBtns.forEach(function (btn) {
                    var active = btn.getAttribute('data-tr-kpi') === st;
                    btn.classList.toggle('is-active', active);
                    btn.setAttribute('aria-pressed', String(active));
                });
            }

            function applyFilter() {
                var q = (qInput ? qInput.value : '').trim().toLowerCase();
                var st = sSel ? sSel.value : '';
                var shown = 0;
                rows.forEach(function (tr) {
                    var ok = (!st || tr.getAttribute('data-status') === st)
                        && (!q || (tr.getAttribute('data-search') || '').indexOf(q) !== -1);
                    tr.style.display = ok ? '' : 'none';
                    if (ok) { shown++; }
                });
                list.hidden = shown === 0;
                syncKpiActive(st);
                if (countEl) { countEl.innerHTML = 'Hiển thị <strong>' + shown + '</strong> / ' + rows.length + ' yêu cầu'; }
                if (emptyEl) { emptyEl.style.display = shown === 0 ? 'block' : 'none'; }
            }

            kpiBtns.forEach(function (btn) {
                btn.addEventListener('click', function () {
                    if (sSel) { sSel.value = btn.getAttribute('data-tr-kpi') || ''; }
                    applyFilter();
                });
            });
            if (qInput) { qInput.addEventListener('input', applyFilter); }
            if (sSel) { sSel.addEventListener('change', applyFilter); }
            if (resetBtn) {
                resetBtn.addEventListener('click', function () {
                    if (qInput) { qInput.value = ''; }
                    if (sSel) { sSel.value = ''; }
                    applyFilter();
                });
            }
        })();
    </script>
</body>
</html>
