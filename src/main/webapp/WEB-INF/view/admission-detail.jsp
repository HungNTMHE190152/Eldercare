<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" session="false" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fmt" uri="jakarta.tags.fmt" %>
<%@ taglib prefix="fn" uri="jakarta.tags.functions" %>
<fmt:setLocale value="vi_VN"/>
<c:set var="status" value="${entry.status}"/>
<c:set var="stage" value="${entry.workflowStage}"/>
<c:set var="tone" value="${status == 'ADMITTED' ? 'success' : (status == 'REJECTED' or status == 'NEEDS_DOCUMENTS' or status == 'CONTRACT_CHANGES' or status == 'CANCELLED') ? 'danger' : (status == 'APPROVED' or status == 'ROOM_SELECTED' or status == 'CONFIRMED') ? 'teal' : 'amber'}"/>
<!doctype html>
<html lang="vi">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>Hồ sơ lưu trú · <c:out value="${entry.elderly}"/> | ElderCare</title>
    <%@ include file="stylesheet.jspf" %>
</head>
<body class="adm-body" id="top">
    <%@ include file="admission-header.jspf" %>
    <main class="shell adm-main">
        <div class="adm-print-header">
            <div>
                <strong>ELDERCARE CENTER</strong>
                <span>HỒ SƠ TIẾP NHẬN &amp; HỢP ĐỒNG LƯU TRÚ <c:out value="${entry.admissionCode}" default="HS-${entry.id}"/></span>
            </div>
            <div class="adm-print-meta">
                <span>Ngày in: ${entry.today}</span>
                <c:if test="${not empty entry.contract.shortCode}"><span>Mã HĐ: ${entry.contract.shortCode}</span></c:if>
            </div>
        </div>
        <section class="adm-hero-card">
            <div class="adm-breadcrumb">
                <a class="quiet-link" href="${pageContext.request.contextPath}/admissions">← Danh sách hồ sơ lưu trú</a>
                <a class="quiet-link" href="${pageContext.request.contextPath}/billing/${entry.id}">Hóa đơn, giao dịch và phụ lục</a>
                <span>Hồ sơ <strong><c:out value="${entry.admissionCode}" default="HS-${entry.id}"/></strong><c:if test="${not empty entry.requestedAt}"> · Gửi lúc <fmt:formatDate value="${entry.requestedAt}" pattern="dd/MM/yyyy HH:mm"/></c:if></span>
            </div>

            <div class="adm-hero-top">
                <div>
                    <h1><c:out value="${entry.elderly}"/></h1>
                    <div class="adm-hero-badges">
                        <c:choose>
                            <c:when test="${entry.discharged}">
                                <span class="status-badge status-badge--neutral">Đã xuất viện</span>
                            </c:when>
                            <c:otherwise>
                                <span class="status-badge status-badge--${tone}"><c:out value="${statuses[status]}" default="${status}"/></span>
                            </c:otherwise>
                        </c:choose>
                        <c:if test="${status != 'REJECTED' and status != 'CANCELLED'}">
                            <span class="adm-next-pill"><c:out value="${entry.nextStep}"/></span>
                        </c:if>
                    </div>
                </div>
                <div class="adm-doc-pills">
                    <c:if test="${not empty entry.proof}">
                        <a class="adm-doc-btn" href="${entry.id}/proof" target="_blank" rel="noopener"
                           data-pdf-preview="${entry.id}/proof" data-doc-image="${entry.proofIsImage}" data-pdf-title="Giấy tờ xác minh quan hệ">
                            <svg class="adm-icon adm-icon--sm" viewBox="0 0 24 24" aria-hidden="true"><path d="M1 12s4-7 11-7 11 7 11 7-4 7-11 7S1 12 1 12Z"/><circle cx="12" cy="12" r="3"/></svg>
                            Xem Giấy tờ xác minh
                        </a>
                    </c:if>
                    <c:if test="${not empty entry.medical}">
                        <a class="adm-doc-btn" href="${entry.id}/medical" target="_blank" rel="noopener"
                           data-pdf-preview="${entry.id}/medical" data-doc-image="${entry.medicalIsImage}" data-pdf-title="Hồ sơ y tế / bệnh án">
                            <svg class="adm-icon adm-icon--sm" viewBox="0 0 24 24" aria-hidden="true"><path d="M1 12s4-7 11-7 11 7 11 7-4 7-11 7S1 12 1 12Z"/><circle cx="12" cy="12" r="3"/></svg>
                            Xem Hồ sơ bệnh án
                        </a>
                    </c:if>
                    <c:if test="${not empty entry.contract}">
                        <a class="adm-doc-btn" href="${entry.id}/contract-pdf" target="_blank" rel="noopener"
                           data-pdf-preview="${entry.id}/contract-pdf" data-doc-image="false" data-pdf-title="Hợp đồng lưu trú (PDF)">
                            <svg class="adm-icon adm-icon--sm" viewBox="0 0 24 24" aria-hidden="true"><path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8Z"/><path d="M14 2v6h6M8 13h8M8 17h6"/></svg>
                            Hợp đồng (PDF)
                        </a>
                    </c:if>
                    <c:if test="${(status == 'CONFIRMED' or status == 'ADMITTED') and not empty entry.initialPayment and not entry.initialPayment.conflict}">
                        <a class="adm-doc-btn" href="${entry.id}/payment-pdf" target="_blank" rel="noopener"
                           data-pdf-preview="${entry.id}/payment-pdf" data-doc-image="false" data-pdf-title="Hóa đơn &amp; Biên nhận thanh toán (PDF)">
                            <svg class="adm-icon adm-icon--sm" viewBox="0 0 24 24" aria-hidden="true"><path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8Z"/><path d="M14 2v6h6M8 13h8M8 17h6"/></svg>
                            Hóa đơn &amp; Thanh toán (PDF)
                        </a>
                    </c:if>
                </div>
            </div>

            <ol class="workflow-stepper ${status == 'CANCELLED' ? 'workflow-stepper--muted' : ''}" aria-label="Tiến độ quy trình tiếp nhận">
                <li class="workflow-step ${status == 'REJECTED' ? 'is-rejected' : stage > 1 ? 'is-done' : stage == 1 ? 'is-current' : ''}">
                    <span class="workflow-step-index">${status == 'REJECTED' ? '✕' : stage > 1 ? '✓' : '1'}</span><span>Duyệt hồ sơ</span>
                </li>
                <li class="workflow-step ${status == 'REJECTED' ? '' : stage > 2 ? 'is-done' : stage == 2 ? 'is-current' : ''}">
                    <span class="workflow-step-index">${status != 'REJECTED' and stage > 2 ? '✓' : '2'}</span><span>Phòng &amp; Giường</span>
                </li>
                <li class="workflow-step ${status == 'REJECTED' ? '' : stage > 3 ? 'is-done' : stage == 3 ? 'is-current' : ''}">
                    <span class="workflow-step-index">${status != 'REJECTED' and stage > 3 ? '✓' : '3'}</span><span>Hợp đồng</span>
                </li>
                <li class="workflow-step ${status == 'REJECTED' ? '' : stage > 4 ? 'is-done' : stage == 4 ? 'is-current' : ''}">
                    <span class="workflow-step-index">${status != 'REJECTED' and stage > 4 ? '✓' : '4'}</span><span>Thanh toán</span>
                </li>
                <li class="workflow-step ${status == 'ADMITTED' ? 'is-done' : ''}">
                    <span class="workflow-step-index">${status == 'ADMITTED' ? '✓' : '5'}</span><span>Tiếp nhận</span>
                </li>
            </ol>
        </section>

        <c:if test="${not empty notice}">
            <p class="adm-callout adm-callout--ok" role="status"><c:out value="${notice}"/></p>
        </c:if>
        <c:if test="${not empty error}">
            <p class="adm-callout adm-callout--error" role="alert"><c:out value="${error}"/></p>
        </c:if>
        <c:if test="${not empty entry.reviewNote and (status == 'REJECTED' or status == 'NEEDS_DOCUMENTS' or status == 'CANCELLED')}">
            <c:choose>
                <c:when test="${status == 'REJECTED'}">
                    <p class="adm-callout adm-callout--error" role="alert"><strong>Lý do từ chối yêu cầu</strong><c:out value="${entry.reviewNote}"/></p>
                </c:when>
                <c:when test="${status == 'CANCELLED'}">
                    <p class="adm-callout adm-callout--error" role="alert"><strong>Lý do hủy hồ sơ</strong><c:out value="${entry.reviewNote}"/></p>
                </c:when>
                <c:otherwise>
                    <p class="adm-callout adm-callout--warn" role="alert"><strong>Yêu cầu bổ sung giấy tờ</strong><c:out value="${entry.reviewNote}"/></p>
                </c:otherwise>
            </c:choose>
        </c:if>

        <c:if test="${not empty entry.reservedUntilVi}">
            <c:choose>
                <c:when test="${entry.reservationExpired}">
                    <p class="adm-callout adm-callout--error" role="alert">
                        <strong>Quá hạn giữ giường 72 giờ (hạn ${entry.reservedUntilVi})</strong>
                        Đã hết thời hạn xác nhận và thanh toán. Hệ thống sẽ thu hồi giường trong lần kiểm tra tiếp theo. Khoản đã thu được đối soát tại Hóa đơn và phụ lục.
                    </p>
                </c:when>
                <c:otherwise>
                    <p class="adm-callout adm-callout--warn" role="status">
                        <strong>Đang giữ giường (hạn đến ${entry.reservedUntilVi})</strong>
                        Giường được giữ tối đa 72 giờ kể từ lúc chốt phòng. Vui lòng hoàn tất xác nhận hợp đồng và thanh toán trước thời hạn này.
                    </p>
                </c:otherwise>
            </c:choose>
        </c:if>
        <div class="adm-workspace">
            <article class="adm-dossier">
                <section class="adm-section">
                    <div class="adm-sec-head">
                        <h2>Thông tin người cao tuổi</h2>
                    </div>
                    <div class="adm-grid-3">
                        <div class="adm-field">
                            <span class="adm-field-label">Họ và tên</span>
                            <span class="adm-field-val"><c:out value="${entry.elderly}"/></span>
                        </div>
                        <div class="adm-field">
                            <span class="adm-field-label">Số CCCD</span>
                            <span class="adm-field-val adm-cccd-val"><c:out value="${entry.elderlyCccd}" default="—"/></span>
                        </div>
                        <div class="adm-field">
                            <span class="adm-field-label">Ngày sinh &amp; Giới tính</span>
                            <span class="adm-field-val"><c:out value="${entry.birthVi}" default="${entry.birth}"/> · <c:out value="${entry.gender}"/></span>
                        </div>
                        <div class="adm-field" style="grid-column: 1 / -1;">
                            <span class="adm-field-label">Địa chỉ thường trú / hiện tại</span>
                            <span class="adm-field-val adm-field-val--soft"><c:out value="${entry.address}" default="—"/></span>
                        </div>
                    </div>
                    <div class="adm-note-grid">
                        <div class="adm-note-item adm-note-item--wide">
                            <span class="adm-field-label">Tiền sử bệnh</span>
                            <c:choose>
                                <c:when test="${not empty entry.historyRows}">
                                    <div class="adm-med-list">
                                        <c:forEach items="${entry.historyRows}" var="row">
                                            <div class="adm-med-row">
                                                <c:choose>
                                                    <c:when test="${not empty row.label}">
                                                        <span class="adm-med-k"><c:out value="${row.label}"/></span>
                                                        <span class="adm-med-v"><c:out value="${row.value}"/></span>
                                                    </c:when>
                                                    <c:otherwise>
                                                        <span class="adm-med-v" style="grid-column: 1 / -1;"><c:out value="${row.value}"/></span>
                                                    </c:otherwise>
                                                </c:choose>
                                            </div>
                                        </c:forEach>
                                    </div>
                                </c:when>
                                <c:otherwise><span class="adm-val-empty">Không ghi nhận</span></c:otherwise>
                            </c:choose>
                        </div>
                        <div class="adm-note-item ${not empty entry.allergies ? 'adm-note-item--alert' : ''}">
                            <span class="adm-field-label">Dị ứng</span>
                            <c:choose>
                                <c:when test="${not empty entry.allergies}"><span class="adm-field-val adm-field-val--soft"><c:out value="${entry.allergies}"/></span></c:when>
                                <c:otherwise><span class="adm-val-empty">Không ghi nhận</span></c:otherwise>
                            </c:choose>
                        </div>
                        <div class="adm-note-item">
                            <span class="adm-field-label">Yêu cầu chăm sóc</span>
                            <c:choose>
                                <c:when test="${not empty entry.careRows}">
                                    <div class="adm-med-list adm-med-list--compact">
                                        <c:forEach items="${entry.careRows}" var="row">
                                            <div class="adm-med-row">
                                                <c:choose>
                                                    <c:when test="${not empty row.label}">
                                                        <span class="adm-med-k"><c:out value="${row.label}"/></span>
                                                        <span class="adm-med-v"><c:out value="${row.value}"/></span>
                                                    </c:when>
                                                    <c:otherwise>
                                                        <span class="adm-med-v" style="grid-column: 1 / -1;"><c:out value="${row.value}"/></span>
                                                    </c:otherwise>
                                                </c:choose>
                                            </div>
                                        </c:forEach>
                                    </div>
                                </c:when>
                                <c:otherwise><span class="adm-val-empty">Chăm sóc tiêu chuẩn</span></c:otherwise>
                            </c:choose>
                        </div>
                    </div>
                </section>
                <section class="adm-section">
                    <div class="adm-sec-head">
                        <h2>${entry.relationship == 'Bản thân' ? 'Người đăng ký (Tự đăng ký) &amp; Thẩm định' : 'Người thân đại diện &amp; Thẩm định'}</h2>
                        <span class="status-badge status-badge--${entry.verificationStatus == 'VERIFIED' ? 'success' : entry.verificationStatus == 'REJECTED' ? 'danger' : 'amber'}">
                            ${entry.verificationStatus == 'VERIFIED' ? 'Đã xác minh' : entry.verificationStatus == 'REJECTED' ? 'Yêu cầu bổ sung' : 'Chờ xác minh'}
                        </span>
                    </div>
                    <div class="adm-grid-3">
                        <div class="adm-field">
                            <span class="adm-field-label">${entry.relationship == 'Bản thân' ? 'Người đăng ký' : 'Người đại diện'}</span>
                            <span class="adm-field-val"><c:out value="${entry.familyClean}" default="${entry.family}"/></span>
                            <span class="adm-field-sub"><c:out value="${entry.relationship}"/></span>
                        </div>
                        <div class="adm-field">
                            <span class="adm-field-label">${entry.relationship == 'Bản thân' ? 'Số CCCD' : 'Số CCCD người thân'}</span>
                            <span class="adm-field-val adm-cccd-val"><c:out value="${entry.familyCccd}" default="—"/></span>
                            <c:if test="${not empty entry.authority}"><span class="adm-field-sub"><c:out value="${entry.authority}"/></span></c:if>
                        </div>
                        <div class="adm-field">
                            <span class="adm-field-label">Liên hệ</span>
                            <span class="adm-field-val"><c:out value="${entry.phone}" default="Chưa có SĐT"/></span>
                            <span class="adm-field-sub"><c:out value="${entry.email}"/></span>
                        </div>
                    </div>
                    <c:if test="${(role != 'FAMILY' and role != 'ELDERLY' and (not empty entry.verifiedByName or not empty entry.reviewedByName)) or (not empty entry.reviewNote and status != 'REJECTED' and status != 'NEEDS_DOCUMENTS')}">
                        <hr class="adm-subdivider">
                        <div class="adm-grid-3">
                            <c:if test="${role != 'FAMILY' and role != 'ELDERLY' and not empty entry.verifiedByName}">
                                <div class="adm-field">
                                    <span class="adm-field-label">Người xác minh</span>
                                    <span class="adm-field-val adm-field-val--soft"><c:out value="${entry.verifiedByName}"/></span>
                                </div>
                            </c:if>
                            <c:if test="${role != 'FAMILY' and role != 'ELDERLY' and not empty entry.reviewedByName}">
                                <div class="adm-field">
                                    <span class="adm-field-label">Người xét duyệt</span>
                                    <span class="adm-field-val adm-field-val--soft"><c:out value="${entry.reviewedByName}"/></span>
                                </div>
                            </c:if>
                            <c:if test="${not empty entry.reviewNote and status != 'REJECTED' and status != 'NEEDS_DOCUMENTS'}">
                                <div class="adm-field">
                                    <span class="adm-field-label">Ghi chú thẩm định</span>
                                    <span class="adm-field-val adm-field-val--soft"><c:out value="${entry.reviewNote}"/></span>
                                </div>
                            </c:if>
                        </div>
                    </c:if>
                </section>

                <section class="adm-section">
                    <div class="adm-sec-head">
                        <h2>Lưu trú &amp; Chi phí</h2>
                    </div>
                    <div class="adm-summary-strip">
                        <div class="adm-field">
                            <span class="adm-field-label">Loại phòng</span>
                            <span class="adm-field-val"><c:out value="${entry.roomTierLine}" default="${entry.roomTypeVi}"/></span>
                            <span class="adm-field-sub"><c:if test="${not empty entry.roomBedLine}"><c:out value="${entry.roomBedLine}"/> · </c:if><fmt:formatNumber value="${entry.roomMonthlyPrice}"/> ₫/tháng</span>
                        </div>
                        <div class="adm-field">
                            <span class="adm-field-label">Kỳ lưu trú dự kiến</span>
                            <span class="adm-field-val adm-nowrap">${entry.startsVi} → ${entry.endsVi}</span>
                            <c:if test="${not empty entry.stayDays}"><span class="adm-field-sub"><c:out value="${entry.stayDurationVi}" default="${entry.stayDays} ngày"/><c:if test="${not empty entry.stayDurationVi and not fn:endsWith(entry.stayDurationVi, 'ngày')}"> · ${entry.stayDays} ngày</c:if></span></c:if>
                        </div>
                        <div class="adm-field">
                            <span class="adm-field-label">Phòng &amp; giường</span>
                            <c:choose>
                                <c:when test="${not empty entry.bed}">
                                    <span class="adm-field-val">Phòng <c:out value="${entry.room}"/> · Giường <c:out value="${entry.bed}"/></span>
                                    <span class="adm-field-sub"><c:out value="${entry.building}"/> · Tầng ${entry.floor}</span>
                                </c:when>
                                <c:otherwise>
                                    <span class="adm-field-val adm-val-empty">Chưa xếp giường</span>
                                </c:otherwise>
                            </c:choose>
                        </div>
                    </div>
                    <c:if test="${not empty entry.companionRefId}">
                        <div class="adm-companion-bar">
                            <span>Đề xuất ở chung phòng với người thân:</span>
                            <a href="${pageContext.request.contextPath}/admissions/${entry.companionRefId}"><strong><c:out value="${entry.companionCode}" default="HS-${entry.companionRefId}"/> · <c:out value="${entry.companionElderly}"/></strong></a>
                            <span class="adm-field-sub">
                                <c:choose>
                                    <c:when test="${not empty entry.companionLocation}">(<c:out value="${entry.companionLocation}"/>)</c:when>
                                    <c:otherwise>(chưa xếp phòng)</c:otherwise>
                                </c:choose>
                            </span>
                        </div>
                    </c:if>
                    <div class="adm-ledger-box">
                        <span class="adm-field-label" style="margin-bottom:.35rem; display:block;">Chi phí hàng tháng theo kỳ hợp đồng</span>
                        <ul class="adm-ledger">
                            <li>
                                <span>Tiền phòng · <c:out value="${entry.roomTypeVi}" default="${entry.roomType}"/></span>
                                <strong><fmt:formatNumber value="${entry.roomMonthlyPrice}"/> ₫</strong>
                            </li>
                            <c:forEach items="${entry.services}" var="service">
                                <li>
                                    <span><c:out value="${service.labelVi}" default="${service.label}"/></span>
                                    <strong><fmt:formatNumber value="${service.price}"/> ₫</strong>
                                </li>
                            </c:forEach>
                            <li>
                                <span>Tạm tính (chưa VAT)</span>
                                <strong><fmt:formatNumber value="${entry.subtotalMonthly}"/> ₫</strong>
                            </li>
                            <li>
                                <span>Thuế VAT (10%)</span>
                                <strong><fmt:formatNumber value="${entry.vatMonthly}"/> ₫</strong>
                            </li>
                            <li class="adm-ledger-total">
                                <span>Tổng cộng / tháng (đã gồm VAT)</span>
                                <strong><fmt:formatNumber value="${entry.totalWithVatMonthly}"/> ₫</strong>
                            </li>
                        </ul>
                    </div>
                </section>
                <c:if test="${not empty entry.contract}">
                    <section class="adm-section">
                        <div class="adm-sec-head">
                            <h2>Hợp đồng lưu trú (PDF)</h2>
                            <span class="adm-id-chip" title="${fn:escapeXml(entry.contract.code)}"><c:out value="${entry.contract.shortCode}" default="${entry.contract.code}"/></span>
                        </div>
                        <div class="adm-pdf-toolbar">
                            <div class="adm-inline-meta" style="margin:0;">
                                <c:if test="${not empty entry.contract.startDateVi}">
                                    <span>Hiệu lực: <strong>${entry.contract.startDateVi} → ${entry.contract.endDateVi}</strong></span>
                                </c:if>
                                <span>Phí: <strong><fmt:formatNumber value="${entry.contract.totalWithVat}"/> ₫/tháng</strong></span>
                                <c:if test="${not empty entry.contract.confirmedAt}">
                                    <span>Xác nhận: <strong><fmt:formatDate value="${entry.contract.confirmedAt}" pattern="HH:mm · dd/MM/yyyy"/></strong></span>
                                </c:if>
                            </div>
                            <div class="adm-pdf-btn-group">
                                <a class="adm-doc-btn" href="${entry.id}/contract-pdf" target="_blank" rel="noopener"
                                   data-pdf-preview="${entry.id}/contract-pdf" data-doc-image="false" data-pdf-title="Hợp đồng lưu trú (PDF)">Xem hợp đồng (PDF)</a>
                                <a class="adm-doc-btn" href="${entry.id}/contract-pdf?download=1">Tải PDF</a>
                            </div>
                        </div>
                        <c:if test="${role != 'FAMILY' and role != 'ELDERLY' and not empty entry.contract.note}">
                            <p class="adm-callout adm-callout--warn" style="margin-top:.85rem;"><strong>Ghi chú duyệt hợp đồng</strong><c:out value="${entry.contract.note}"/></p>
                        </c:if>
                    </section>
                </c:if>
                <c:if test="${(status == 'CONFIRMED' or status == 'ADMITTED') and not empty entry.initialPayment and not entry.initialPayment.conflict}">
                    <section class="adm-section">
                        <div class="adm-sec-head">
                            <h2>Hóa đơn &amp; Biên nhận thanh toán (PDF)</h2>
                            <span class="status-badge status-badge--${entry.initialPayment.paid ? 'success' : 'amber'}">${entry.initialPayment.paid ? 'Đã thu đủ' : 'Chưa thu đủ'}</span>
                        </div>
                        <div class="adm-pdf-toolbar">
                            <div class="adm-inline-meta" style="margin:0;">
                                <span>Mã HĐơn: <strong><c:out value="${entry.initialPayment.shortCode}" default="${entry.initialPayment.code}"/></strong></span>
                                <c:if test="${not empty entry.initialPayment.paymentCode}">
                                    <span>Mã SePay: <code class="sepay-code-pill"><c:out value="${entry.initialPayment.paymentCode}"/></code></span>
                                </c:if>
                                <span>Tổng: <strong><fmt:formatNumber value="${entry.initialPayment.total}"/> ₫</strong></span>
                            </div>
                            <div class="adm-pdf-btn-group">
                                <a class="adm-doc-btn" href="${entry.id}/payment-pdf" target="_blank" rel="noopener"
                                   data-pdf-preview="${entry.id}/payment-pdf" data-doc-image="false" data-pdf-title="Hóa đơn &amp; Biên nhận thanh toán (PDF)">Xem hóa đơn (PDF)</a>
                                <a class="adm-doc-btn" href="${entry.id}/payment-pdf?download=1">Tải PDF</a>
                            </div>
                        </div>
                    </section>
                </c:if>
            </article>

            <aside class="adm-sticky">
                <c:choose>
                    <c:when test="${(role == 'FAMILY' or role == 'ELDERLY') and status == 'NEEDS_DOCUMENTS'}">
                        <form class="workflow-card adm-card adm-action-card adm-action-card--amber workflow-action" style="margin-top:0;" method="post" enctype="multipart/form-data">
                            <div class="adm-card-head" style="margin-bottom:0;">
                                <h2>Bổ sung giấy tờ</h2>
                                <span class="status-badge status-badge--danger">Cần cập nhật</span>
                            </div>
                            <p class="adm-action-lead">Tải lại tệp PDF hoặc ảnh rõ nét hơn để Nhân viên tiếp nhận kiểm tra và duyệt lại hồ sơ.</p>
                            <input type="hidden" name="csrf" value="${csrf}">
                            <label class="adm-file-box">
                                <span>${role == 'ELDERLY' or entry.relationship == 'Bản thân' ? 'Giấy tờ tùy thân mới' : 'Giấy tờ xác minh mới'} <small>(bắt buộc · PDF hoặc ảnh ≤ 5 MB)</small></span>
                                <input type="file" name="proof" accept="application/pdf,image/jpeg,image/png,image/webp,.pdf,.jpg,.jpeg,.png,.webp" required>
                                <span class="adm-file-meta" data-file-meta>Chọn tệp PDF hoặc ảnh mới.</span>
                            </label>
                            <label class="adm-file-box">
                                <span>Hồ sơ y tế mới <small>(không bắt buộc · PDF hoặc ảnh ≤ 5 MB)</small></span>
                                <input type="file" name="medical" accept="application/pdf,image/jpeg,image/png,image/webp,.pdf,.jpg,.jpeg,.png,.webp">
                                <span class="adm-file-meta" data-file-meta>Bỏ qua nếu giữ nguyên bản cũ.</span>
                            </label>
                            <button class="button adm-btn-full" name="action" value="supplement">Gửi lại để duyệt</button>
                        </form>
                    </c:when>

                    <c:when test="${role == 'STAFF' and status == 'PENDING'}">
                        <form class="workflow-card adm-card adm-action-card workflow-action" style="margin-top:0;" method="post">
                            <div class="adm-card-head" style="margin-bottom:0;">
                                <h2>Kiểm tra &amp; Duyệt hồ sơ</h2>
                                <span class="status-badge status-badge--amber">Lượt Nhân viên</span>
                            </div>
                            <c:choose>
                                <c:when test="${empty entry.beds}">
                                    <p class="adm-callout adm-callout--warn" style="margin-top:0;">
                                        <strong>Hiện hết giường loại <c:out value="${entry.roomTypeVi}" default="${entry.roomType}"/> (0 trống)</strong>
                                        <c:choose>
                                            <c:when test="${not empty entry.nextFreeDateVi}">Dự kiến có giường trống sớm nhất ngày ${entry.nextFreeDateVi}. Cân nhắc từ chối hoặc hẹn gia đình chọn loại phòng khác.</c:when>
                                            <c:otherwise>Hiện chưa có giường trống loại phòng này. Cân nhắc từ chối kèm lý do để gia đình chọn loại phòng khác.</c:otherwise>
                                        </c:choose>
                                    </p>
                                </c:when>
                                <c:otherwise>
                                    <p class="adm-callout adm-callout--ok" style="margin-top:0;">Hiện có <strong>${fn:length(entry.beds)} giường trống</strong> phù hợp loại phòng <c:out value="${entry.roomTypeVi}" default="${entry.roomType}"/>.</p>
                                </c:otherwise>
                            </c:choose>
                            <p class="adm-action-lead">Kiểm tra giấy tờ xác minh và hồ sơ bệnh án ở đầu trang rồi duyệt ngay cho bước giữ giường, yêu cầu bổ sung hoặc từ chối.</p>
                            <input type="hidden" name="csrf" value="${csrf}">
                            <label>Ghi chú <small>(bắt buộc khi yêu cầu bổ sung hoặc từ chối)</small><textarea name="note" maxlength="500" placeholder="Ví dụ: Hồ sơ đầy đủ / Cần bản rõ nét hơn..."><c:out value="${param.note}"/></textarea></label>
                            <div class="adm-btn-row">
                                <button class="button" name="action" value="verify">Duyệt tiếp nhận hồ sơ</button>
                                <button class="button button-outline" name="action" value="requestDocuments">Yêu cầu bổ sung</button>
                                <button class="button button-outline adm-btn-danger-outline" name="action" value="reject">Từ chối hồ sơ</button>
                            </div>
                        </form>
                    </c:when>

                    <c:when test="${role == 'MANAGER' and status == 'UNDER_REVIEW'}">
                        <form class="workflow-card adm-card adm-action-card workflow-action" style="margin-top:0;" method="post">
                            <div class="adm-card-head" style="margin-bottom:0;">
                                <h2>Xét duyệt yêu cầu lưu trú</h2>
                                <span class="status-badge status-badge--amber">Lượt Quản lý</span>
                            </div>
                            <c:choose>
                                <c:when test="${empty entry.beds}">
                                    <p class="adm-callout adm-callout--warn" style="margin-top:0;">
                                        <strong>Hiện hết giường loại <c:out value="${entry.roomTypeVi}" default="${entry.roomType}"/> (0 trống)</strong>
                                        <c:choose>
                                            <c:when test="${not empty entry.nextFreeDateVi}">Dự kiến có giường trống sớm nhất ngày ${entry.nextFreeDateVi} khi cư dân kết thúc lưu trú. Cân nhắc từ chối hoặc hẹn lại.</c:when>
                                            <c:otherwise>Hiện chưa có giường trống loại phòng này. Cân nhắc từ chối kèm lý do để gia đình chọn loại phòng khác.</c:otherwise>
                                        </c:choose>
                                    </p>
                                </c:when>
                                <c:otherwise>
                                    <p class="adm-callout adm-callout--ok" style="margin-top:0;">Hiện có <strong>${fn:length(entry.beds)} giường trống</strong> phù hợp loại phòng <c:out value="${entry.roomTypeVi}" default="${entry.roomType}"/>.</p>
                                </c:otherwise>
                            </c:choose>
                            <input type="hidden" name="csrf" value="${csrf}">
                            <label>Ghi chú cho người thân <small>(bắt buộc khi từ chối)</small><textarea name="note" maxlength="500" placeholder="Ghi chú duyệt hoặc lý do từ chối (vd: Hết giường loại phòng này)..."><c:out value="${param.note}"/></textarea></label>
                            <div class="adm-btn-row">
                                <button class="button" name="action" value="approve">Duyệt yêu cầu</button>
                                <button class="button button-outline adm-btn-danger-outline" name="action" value="reject">Từ chối yêu cầu</button>
                            </div>
                        </form>
                    </c:when>

                    <c:when test="${role == 'MANAGER' and status == 'APPROVED'}">
                        <section class="adm-card adm-action-card">
                            <div class="adm-card-head">
                                <h2>Tình trạng giường trống cho loại phòng đã duyệt</h2>
                            </div>
                            <c:choose>
                                <c:when test="${empty entry.beds}">
                                    <p class="adm-callout adm-callout--warn" style="margin-top:0;">
                                        <strong>Hiện có 0 giường trống cho loại phòng <c:out value="${entry.roomTypeVi}" default="${entry.roomType}"/></strong>
                                        Do quỹ phòng cố định, chỉ xếp được giường khi có cư dân xuất viện hoặc hồ sơ khác hủy giữ chỗ.<c:if test="${not empty entry.nextFreeDateVi}"> Dự kiến sớm nhất: <strong>${entry.nextFreeDateVi}</strong>.</c:if>
                                    </p>
                                </c:when>
                                <c:otherwise>
                                    <p class="adm-callout adm-callout--ok" style="margin-top:0;">Hiện có <strong>${fn:length(entry.beds)} giường trống</strong> phù hợp loại phòng <c:out value="${entry.roomTypeVi}" default="${entry.roomType}"/>. Chờ Nhân viên tiếp nhận giữ giường.</p>
                                </c:otherwise>
                            </c:choose>
                        </section>
                    </c:when>

                    <c:when test="${role == 'STAFF' and status == 'APPROVED'}">
                        <section class="workflow-card adm-card adm-action-card">
                            <div class="adm-card-head">
                                <h2>Chọn phòng và giữ giường</h2>
                                <span class="status-badge status-badge--${empty entry.beds ? 'danger' : 'teal'}">${fn:length(entry.bedRooms)} phòng · ${fn:length(entry.beds)} giường trống</span>
                            </div>
                            <c:choose>
                                <c:when test="${empty entry.beds}">
                                    <p class="adm-callout adm-callout--warn" style="margin-top:0;">
                                        <strong>Hiện chưa có giường trống cho loại phòng này</strong>
                                        Chờ cư dân hiện tại xuất viện hoặc thông báo gia đình hủy để đăng ký lại loại phòng khác.<c:if test="${not empty entry.nextFreeDateVi}"> Dự kiến trống sớm nhất: <strong>${entry.nextFreeDateVi}</strong>.</c:if>
                                    </p>
                                </c:when>
                                <c:otherwise>
                                    <form method="post" class="workflow-action-form">
                                        <input type="hidden" name="csrf" value="${csrf}">
                                        <p class="adm-field-sub" style="margin:0 0 .5rem;">Hệ thống tự ẩn các phòng ghép đang có cư dân ngoài gia đình khác giới (<c:out value="${entry.gender}"/>). Giường sau khi giữ có hiệu lực 72 giờ.</p>
                                        <div class="adm-room-group-list" id="bed-picker-grid">
                                            <c:forEach items="${entry.bedRooms}" var="rm">
                                                <c:set var="isFamilyMatch" value="${rm.isCompanionRoom > 0 or rm.sameFamilyCount > 0}"/>
                                                <div class="adm-room-group ${isFamilyMatch ? 'adm-room-group--family' : ''}">
                                                    <div class="adm-room-group-head">
                                                        <strong>Phòng <c:out value="${rm.roomNumber}"/></strong>
                                                        <span class="adm-room-group-loc"><c:out value="${rm.building}"/> · Tầng ${rm.floor} · Trống ${fn:length(rm.beds)}/${rm.roomCapacity}</span>
                                                    </div>
                                                    <c:choose>
                                                        <c:when test="${rm.isCompanionRoom > 0}">
                                                            <span class="adm-bed-tag adm-bed-tag--family">★ Phòng người thân đi cùng · <c:out value="${rm.occupants}"/></span>
                                                        </c:when>
                                                        <c:when test="${rm.sameFamilyCount > 0}">
                                                            <span class="adm-bed-tag adm-bed-tag--family">★ Cùng gia đình · <c:out value="${rm.occupants}"/></span>
                                                        </c:when>
                                                        <c:when test="${not empty rm.occupants}">
                                                            <span class="adm-bed-tag">Đang có: <c:out value="${rm.occupants}"/></span>
                                                        </c:when>
                                                        <c:otherwise>
                                                            <span class="adm-bed-tag">Phòng trống hoàn toàn</span>
                                                        </c:otherwise>
                                                    </c:choose>
                                                    <div class="adm-bed-pill-row">
                                                        <c:forEach items="${rm.beds}" var="bed">
                                                            <button type="button" class="adm-bed-pill" data-bed-pick="${bed.id}">Giường <c:out value="${bed.bedNumber}"/></button>
                                                        </c:forEach>
                                                    </div>
                                                </div>
                                            </c:forEach>
                                        </div>
                                        <label>Giường còn trống<select name="bed" id="bed-select" required>
                                            <option value="">Chọn phòng và giường</option>
                                            <c:forEach items="${entry.beds}" var="bed"><option value="${bed.id}"><c:if test="${bed.isCompanionRoom > 0}">[Phòng người thân đi cùng] </c:if><c:if test="${bed.isCompanionRoom == 0 and bed.sameFamilyCount > 0}">[Cùng gia đình] </c:if><c:out value="${bed.label}"/><c:if test="${not empty bed.occupants}"> — Đang có: <c:out value="${bed.occupants}"/></c:if></option></c:forEach>
                                        </select></label>
                                        <label class="adm-check-card"><input type="checkbox" name="agreed" value="yes" required> Đã thống nhất phòng và giường với gia đình</label>
                                        <button class="button adm-btn-full" name="action" value="reserve">Giữ giường đã chọn</button>
                                    </form>
                                </c:otherwise>
                            </c:choose>
                        </section>
                    </c:when>

                    <c:when test="${role == 'STAFF' and (status == 'ROOM_SELECTED' or status == 'CONTRACT_CHANGES')}">
                        <form class="workflow-card adm-card adm-action-card workflow-action" style="margin-top:0;" method="post">
                            <div class="adm-card-head" style="margin-bottom:0;">
                                <h2>${status == 'ROOM_SELECTED' ? 'Hợp đồng lưu trú (PDF)' : 'Chỉnh sửa hợp đồng'}</h2>
                                <span class="status-badge status-badge--${status == 'CONTRACT_CHANGES' ? 'danger' : 'teal'}">${status == 'CONTRACT_CHANGES' ? 'Cần sửa' : 'Lượt Nhân viên'}</span>
                            </div>
                            <ul class="adm-ledger">
                                <li><span>Phí phòng</span><strong><fmt:formatNumber value="${entry.roomMonthlyPrice}"/> ₫</strong></li>
                                <li><span>Phí dịch vụ</span><strong><fmt:formatNumber value="${entry.careMonthlyPrice}"/> ₫</strong></li>
                                <li><span>Tạm tính</span><strong><fmt:formatNumber value="${entry.subtotalMonthly}"/> ₫</strong></li>
                                <li><span>Thuế VAT (10%)</span><strong><fmt:formatNumber value="${entry.vatMonthly}"/> ₫</strong></li>
                                <li class="adm-ledger-total"><span>Tổng / tháng (gồm VAT)</span><strong><fmt:formatNumber value="${entry.totalWithVatMonthly}"/> ₫</strong></li>
                            </ul>
                            <p class="adm-action-lead" style="margin:0;">Thông tin cư dân, gia đình, phòng/giường và chi phí được tự động điền vào bản PDF chuẩn.</p>
                            <div class="adm-pdf-btn-group">
                                <a class="adm-doc-btn" href="${entry.id}/contract-pdf" target="_blank" rel="noopener"
                                   data-pdf-preview="${entry.id}/contract-pdf" data-doc-image="false" data-pdf-title="Hợp đồng lưu trú (PDF)">Xem hợp đồng (PDF)</a>
                                <a class="adm-doc-btn" href="${entry.id}/contract-pdf?download=1">Tải PDF</a>
                            </div>
                            <input type="hidden" name="csrf" value="${csrf}">
                            <details class="adm-alt-beds" ${status == 'CONTRACT_CHANGES' ? 'open' : ''}>
                                <summary>${status == 'CONTRACT_CHANGES' ? 'Chỉnh sửa nội dung điều khoản' : 'Thêm ghi chú / điều khoản riêng (không bắt buộc)'}</summary>
                                <label style="margin-top:.35rem;">
                                    ${status == 'CONTRACT_CHANGES' ? 'Nội dung điều khoản hợp đồng' : 'Điều khoản bổ sung'}
                                    <textarea id="contract-terms-input" name="note" rows="${status == 'CONTRACT_CHANGES' ? '6' : '3'}" maxlength="12000"
                                              placeholder="Để trống nếu giữ nguyên điều khoản chuẩn tự điền..."><c:out value="${status == 'CONTRACT_CHANGES' ? (empty param.note ? entry.contract.terms : param.note) : param.note}"/></textarea>
                                </label>
                            </details>
                            <button class="button adm-btn-full" name="action" value="draft">Gửi hợp đồng cho quản lý</button>
                        </form>
                    </c:when>

                    <c:when test="${role == 'MANAGER' and status == 'WAITING_CONTRACT_APPROVAL'}">
                        <form class="workflow-card adm-card adm-action-card workflow-action" style="margin-top:0;" method="post">
                            <div class="adm-card-head" style="margin-bottom:0;">
                                <h2>Duyệt hợp đồng</h2>
                                <span class="status-badge status-badge--amber">Lượt Quản lý</span>
                            </div>
                            <p class="adm-action-lead">Kiểm tra nội dung hợp đồng bên trái, sau đó phê duyệt gửi gia đình hoặc trả lại sửa.</p>
                            <input type="hidden" name="csrf" value="${csrf}">
                            <label>Ghi chú <small>(bắt buộc khi yêu cầu chỉnh sửa)</small><textarea name="note" maxlength="500" placeholder="Ghi chú duyệt hoặc nội dung cần chỉnh sửa..."><c:out value="${param.note}"/></textarea></label>
                            <div class="adm-btn-row">
                                <button class="button" name="action" value="approveContract">Duyệt và gửi người thân</button>
                                <button class="button button-outline adm-btn-danger-outline" name="action" value="reviseContract">Yêu cầu chỉnh sửa</button>
                            </div>
                        </form>
                    </c:when>

                    <c:when test="${(role == 'FAMILY' or role == 'ELDERLY') and status == 'WAITING_CONFIRMATION'}">
                        <form class="workflow-card adm-card adm-action-card workflow-action" style="margin-top:0;" method="post">
                            <div class="adm-card-head" style="margin-bottom:0;">
                                <h2>Xác nhận hợp đồng</h2>
                                <span class="status-badge status-badge--amber">${role == 'ELDERLY' ? 'Lượt Cư dân' : 'Lượt Người thân'}</span>
                            </div>
                            <p class="adm-action-lead">Sau khi xác nhận, hệ thống tự phát hành hóa đơn tháng đầu để thanh toán qua SePay hoặc tại quầy.</p>
                            <input type="hidden" name="csrf" value="${csrf}">
                            <label class="adm-check-card"><input type="checkbox" name="agreed" value="yes" required> Tôi đã đọc và đồng ý điều khoản hợp đồng bên trái</label>
                            <button class="button adm-btn-full" name="action" value="confirm">Xác nhận hợp đồng lưu trú</button>
                        </form>
                    </c:when>

                    <c:when test="${role == 'STAFF' and status == 'CONFIRMED'}">
                        <form class="workflow-card adm-card adm-action-card workflow-action" style="margin-top:0;" method="post">
                            <div class="adm-card-head" style="margin-bottom:0;">
                                <h2>Check-in người cao tuổi</h2>
                                <span class="status-badge status-badge--teal">Bước cuối</span>
                            </div>
                            <c:set var="canCheckIn" value="${entry.initialPayment.paid and entry.canCheckInDate}"/>
                            <ul class="adm-checklist">
                                <li class="${entry.initialPayment.paid ? 'is-pass' : 'is-wait'}">
                                    <span>${entry.initialPayment.paid ? '✓' : '…'}</span>
                                    <span>${entry.initialPayment.paid ? 'Đã thanh toán đủ hóa đơn đầu kỳ' : 'Chờ thanh toán hóa đơn đầu kỳ'}</span>
                                </li>
                                <li class="${entry.canCheckInDate ? 'is-pass' : 'is-wait'}">
                                    <span>${entry.canCheckInDate ? '✓' : '…'}</span>
                                    <span>${entry.canCheckInDate ? 'Trong thời gian hiệu lực hợp đồng' : 'Ngoài kỳ lưu trú ('}${entry.canCheckInDate ? '' : entry.startsVi}${entry.canCheckInDate ? '' : ' → '}${entry.canCheckInDate ? '' : entry.endsVi}${entry.canCheckInDate ? '' : ')'}</span>
                                </li>
                            </ul>
                            <input type="hidden" name="csrf" value="${csrf}">
                            <label class="adm-check-card"><input type="checkbox" name="agreed" value="yes" required ${canCheckIn ? '' : 'disabled'}> Xác nhận người cao tuổi đã đến trung tâm</label>
                            <button class="button adm-btn-full" name="action" value="checkIn" ${canCheckIn ? '' : 'disabled'}>Hoàn tất tiếp nhận</button>
                        </form>
                    </c:when>

                    <c:when test="${status != 'ADMITTED'}">
                        <section class="adm-card adm-waiting-card">
                            <div class="adm-card-head">
                                <h2>Trạng thái xử lý</h2>
                                <span class="status-badge status-badge--${tone}"><c:out value="${statuses[status]}" default="${status}"/></span>
                            </div>
                            <p class="adm-action-lead" style="margin:0;">
                                <c:choose>
                                    <c:when test="${status == 'REJECTED'}">Hồ sơ này đã bị từ chối và kết thúc quy trình.</c:when>
                                    <c:when test="${status == 'CANCELLED'}">Hồ sơ đã bị hủy; giường đang giữ (nếu có) đã được trả về trạng thái còn trống.</c:when>
                                    <c:otherwise>Bước tiếp theo đang chờ xử lý: <strong><c:out value="${entry.nextStep}"/></strong>.</c:otherwise>
                                </c:choose>
                            </p>
                        </section>
                    </c:when>
                </c:choose>

                <c:if test="${entry.discharged}">
                    <section class="adm-card" style="background:#f8fafc;">
                        <div class="adm-card-head">
                            <h2>Thông tin xuất viện</h2>
                            <span class="status-badge status-badge--neutral">Đã xuất viện</span>
                        </div>
                        <ul class="adm-ledger">
                            <c:if test="${not empty entry.stay.checkedOutAt}">
                                <li><span>Thời điểm xuất viện</span><strong><fmt:formatDate value="${entry.stay.checkedOutAt}" pattern="HH:mm · dd/MM/yyyy"/></strong></li>
                            </c:if>
                            <li><span>Trạng thái giường</span><strong>Đã trả về còn trống</strong></li>
                        </ul>
                        <c:if test="${not empty entry.stay.endReason}">
                            <p class="adm-field-sub" style="margin-top:.65rem;">Lý do: <c:out value="${entry.stay.endReason}"/></p>
                        </c:if>
                    </section>
                </c:if>

                <c:choose>
                    <c:when test="${not empty entry.examination}">
                        <section class="adm-exam-card">
                            <div class="adm-card-head" style="border-bottom-color:#dcfce7; margin-bottom:.65rem;">
                                <h2>Lịch khám ban đầu</h2>
                                <span class="status-badge status-badge--success">Đã đặt lịch</span>
                            </div>
                            <p class="adm-exam-time"><fmt:formatDate value="${entry.examination.at}" pattern="HH:mm · dd/MM/yyyy"/></p>
                            <p class="adm-field-sub" style="margin-top:.3rem;">Lịch khám sức khỏe đầu vào cho cư dân.</p>
                        </section>
                    </c:when>
                    <c:when test="${status == 'ADMITTED' and not entry.discharged}">
                        <section class="adm-card adm-waiting-card">
                            <div class="adm-card-head" style="margin-bottom:.55rem;">
                                <h2>Lịch khám ban đầu</h2>
                                <span class="status-badge status-badge--amber">Chờ sắp xếp</span>
                            </div>
                            <p class="adm-action-lead" style="margin:0;">Quản lý đã nhận thông báo để sắp xếp lịch khám sức khỏe ban đầu.</p>
                            <c:if test="${role == 'MANAGER'}">
                                <div style="margin-top:.85rem;">
                                    <a class="button adm-btn-full" href="${pageContext.request.contextPath}/care/exams">Sắp xếp lịch khám →</a>
                                </div>
                            </c:if>
                        </section>
                    </c:when>
                </c:choose>

                <c:if test="${status == 'CONFIRMED' or status == 'ADMITTED'}">
                    <section class="adm-card">
                        <div class="adm-card-head">
                            <h2>Thanh toán ban đầu</h2>
                            <c:if test="${not empty entry.initialPayment and not entry.initialPayment.conflict}">
                                <span class="status-badge status-badge--${entry.initialPayment.paid ? 'success' : 'amber'}">${entry.initialPayment.paid ? 'Đã thu đủ' : 'Chưa thu đủ'}</span>
                            </c:if>
                        </div>
                        <c:choose>
                            <c:when test="${entry.initialPayment.conflict}">
                                <p class="adm-callout adm-callout--error" style="margin-top:0;">Có nhiều hóa đơn trong tháng tiếp nhận. Thu ngân cần kiểm tra lại.</p>
                            </c:when>
                            <c:when test="${empty entry.initialPayment}">
                                <p class="adm-callout adm-callout--warn" style="margin-top:0;">Chưa có hóa đơn ban đầu. Thu ngân sẽ phát hành hóa đơn.</p>
                            </c:when>
                            <c:otherwise>
                                <ul class="adm-ledger">
                                    <li>
                                        <span>Mã hóa đơn</span>
                                        <strong title="${fn:escapeXml(entry.initialPayment.code)}"><c:out value="${entry.initialPayment.shortCode}" default="${entry.initialPayment.code}"/></strong>
                                    </li>
                                    <c:if test="${not empty entry.initialPayment.paymentCode}">
                                        <li>
                                            <span>Mã SePay</span>
                                            <code class="sepay-code-pill"><c:out value="${entry.initialPayment.paymentCode}"/></code>
                                        </li>
                                    </c:if>
                                    <c:if test="${not empty entry.initialPayment.vatFee and entry.initialPayment.vatFee > 0}">
                                        <li><span>Tạm tính (phòng + dịch vụ)</span><strong><fmt:formatNumber value="${entry.initialPayment.roomFee + entry.initialPayment.careFee}"/> ₫</strong></li>
                                        <li><span>Thuế VAT (10%)</span><strong><fmt:formatNumber value="${entry.initialPayment.vatFee}"/> ₫</strong></li>
                                    </c:if>
                                    <li><span>Phải thanh toán (gồm VAT)</span><strong><fmt:formatNumber value="${entry.initialPayment.total}"/> ₫</strong></li>
                                    <li><span>Đã xác minh</span><strong><fmt:formatNumber value="${entry.initialPayment.verified}"/> ₫</strong></li>
                                    <li class="adm-ledger-total ${entry.initialPayment.balance > 0 ? 'adm-ledger-warn' : ''}">
                                        <span>Còn thiếu</span>
                                        <strong><fmt:formatNumber value="${entry.initialPayment.balance > 0 ? entry.initialPayment.balance : 0}"/> ₫</strong>
                                    </li>
                                </ul>
                                <div class="adm-btn-row" style="margin-top:.85rem;">
                                    <a class="button button-outline" href="${entry.id}/payment-pdf" target="_blank" rel="noopener"
                                       data-pdf-preview="${entry.id}/payment-pdf" data-doc-image="false" data-pdf-title="Hóa đơn &amp; Biên nhận thanh toán (PDF)">Xem Hóa đơn PDF</a>
                                    <a class="button button-outline" href="${entry.id}/payment-pdf?download=1">Tải PDF</a>
                                </div>
                                <c:if test="${(role == 'FAMILY' or role == 'ELDERLY') and entry.initialPayment.collectible and not entry.initialPayment.paid}">
                                    <div style="margin-top:.65rem;">
                                        <a class="button adm-btn-full" href="${pageContext.request.contextPath}/admissions/${entry.id}/sepay">Thanh toán online qua SePay</a>
                                    </div>
                                </c:if>
                            </c:otherwise>
                        </c:choose>
                    </section>
                </c:if>

                <c:if test="${status == 'ADMITTED' and (entry.canRequestTransfer or not empty entry.openTransfer)}">
                    <section class="adm-card">
                        <div class="adm-card-head">
                            <h2>Chuyển giường &amp; Đổi phòng</h2>
                            <c:if test="${not empty entry.openTransfer}">
                                <span class="status-badge status-badge--${entry.openTransfer.status == 'AWAITING_PAYMENT' ? 'danger' : 'amber'}">
                                    ${entry.openTransfer.status == 'AWAITING_FAMILY' ? 'Chờ gia đình / cư dân xác nhận' : entry.openTransfer.status == 'AWAITING_PAYMENT' ? 'Chờ thanh toán' : 'Đang xử lý'}
                                </span>
                            </c:if>
                        </div>
                        <p class="adm-action-lead" style="margin-top:0;">
                            ${not empty entry.openTransfer
                                ? 'Xem giường mới, xác nhận đề xuất và theo dõi thanh toán tại mục Yêu cầu chuyển giường.'
                                : 'Gửi yêu cầu đổi sang loại phòng khác hoặc xem tình trạng giữ giường tại tab riêng.'}
                        </p>
                        <a class="button ${not empty entry.openTransfer ? '' : 'button-outline'} adm-btn-full" href="${pageContext.request.contextPath}/admissions/transfers">
                            Mở tab Yêu cầu chuyển giường →
                        </a>
                    </section>
                </c:if>

                <c:if test="${entry.canCheckOut}">
                    <a class="button button-outline" href="${pageContext.request.contextPath}/residents/stay/${entry.id}">Thủ tục xuất viện và bàn giao</a>
                </c:if>

                <c:if test="${entry.canReleaseBed}">
                    <details class="adm-card adm-collapsible" ${entry.reservationExpired ? 'open' : ''}>
                        <summary>${entry.reservationExpired ? 'Nhả giường quá hạn giữ chỗ' : 'Nhả giường đang giữ để xếp lại phòng'}</summary>
                        <form class="workflow-action" style="margin-top:.9rem;" method="post">
                            <p class="adm-action-lead" style="margin:0;">Trả giường về trạng thái còn trống (hủy dự thảo hợp đồng/hóa đơn chưa đóng tiền) và đưa hồ sơ về bước chờ chọn phòng.</p>
                            <input type="hidden" name="csrf" value="${csrf}">
                            <label>Lý do nhả giường<textarea name="note" maxlength="500" placeholder="Ví dụ: Quá hạn giữ giường 72 giờ chưa hoàn tất thủ tục / Gia đình đề nghị đổi phòng khác..." required></textarea></label>
                            <label class="adm-check-card"><input type="checkbox" name="agreed" value="yes" required> Xác nhận nhả giường và thông báo cho gia đình</label>
                            <button class="button button-outline adm-btn-danger-outline adm-btn-full" name="action" value="releaseBed">Xác nhận nhả giường</button>
                        </form>
                    </details>
                </c:if>

                <c:if test="${entry.canCancel}">
                    <details class="adm-card adm-collapsible adm-collapsible--danger">
                        <summary>Hủy hồ sơ lưu trú</summary>
                        <form class="workflow-action" style="margin-top:.9rem;" method="post">
                            <p class="adm-action-lead" style="margin:0;">Hủy yêu cầu này trước khi check-in. Nếu đã giữ giường, giường sẽ tự động trả về trạng thái còn trống.</p>
                            <input type="hidden" name="csrf" value="${csrf}">
                            <label>Lý do hủy hồ sơ<textarea name="note" maxlength="500" placeholder="Ví dụ: Gia đình thay đổi kế hoạch / Đổi loại phòng khác..." required></textarea></label>
                            <label class="adm-check-card"><input type="checkbox" name="agreed" value="yes" required> Xác nhận hủy hồ sơ lưu trú này</label>
                            <button class="button button-outline adm-btn-danger-outline adm-btn-full" name="action" value="cancel">Xác nhận hủy hồ sơ</button>
                        </form>
                    </details>
                </c:if>
            </aside>
        </div>
        <div class="adm-print-signatures">
            <div>
                <strong>Đại diện gia đình</strong>
                <span>(Ký và ghi rõ họ tên)</span>
                <p><c:out value="${entry.familyClean}" default="${entry.family}"/></p>
            </div>
            <div>
                <strong>Đại diện ElderCare Center</strong>
                <span>(Ký, đóng dấu và ghi rõ họ tên)</span>
                <p>&nbsp;</p>
            </div>
        </div>
    </main>
    <%@ include file="adm-pdf-modal.jspf" %>
    <%@ include file="admission-footer.jspf" %>
    <script>
        (function () {
            var MAX_PDF_BYTES = 5 * 1024 * 1024;
            document.querySelectorAll('input[type="file"]').forEach(function (fileInput) {
                fileInput.addEventListener('change', function () {
                    var file = fileInput.files && fileInput.files[0];
                    var meta = fileInput.parentElement ? fileInput.parentElement.querySelector('[data-file-meta]') : null;
                    if (!file) {
                        fileInput.setCustomValidity('');
                        if (meta) { meta.textContent = 'Chưa chọn tệp.'; meta.className = 'adm-file-meta'; }
                        return;
                    }
                    var mb = (file.size / (1024 * 1024)).toFixed(2);
                    if (file.size > MAX_PDF_BYTES) {
                        fileInput.setCustomValidity('Tệp vượt quá giới hạn 5 MB (' + mb + ' MB). Vui lòng chọn tệp nhỏ hơn 5 MB.');
                        fileInput.reportValidity();
                        if (meta) { meta.textContent = file.name + ' (' + mb + ' MB) — vượt giới hạn 5 MB!'; meta.className = 'adm-file-meta is-bad'; }
                    } else {
                        fileInput.setCustomValidity('');
                        if (meta) { meta.textContent = 'Đã chọn: ' + file.name + ' (' + mb + ' MB)'; meta.className = 'adm-file-meta is-ok'; }
                    }
                });
            });

            function wireBedPicker(selectId, attrName) {
                var selectEl = document.getElementById(selectId);
                var chips = document.querySelectorAll('[' + attrName + ']');
                if (!selectEl || !chips.length) { return; }
                function sync() {
                    chips.forEach(function (chip) {
                        var active = chip.getAttribute(attrName) === selectEl.value;
                        chip.classList.toggle('is-selected', active);
                        var group = chip.closest('.adm-room-group');
                        if (group) {
                            group.classList.toggle('is-selected', !!group.querySelector('[' + attrName + '].is-selected'));
                        }
                    });
                }
                chips.forEach(function (chip) {
                    chip.addEventListener('click', function () {
                        selectEl.value = chip.getAttribute(attrName);
                        sync();
                    });
                });
                selectEl.addEventListener('change', sync);
            }
            wireBedPicker('bed-select', 'data-bed-pick');
        })();
    </script>
</body>
</html>
