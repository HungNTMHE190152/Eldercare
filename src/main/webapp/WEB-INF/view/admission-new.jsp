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
    <title>Đăng ký lưu trú | ElderCare</title>
    <%@ include file="stylesheet.jspf" %>
</head>
<body class="adm-body" id="top">
    <%@ include file="admission-header.jspf" %>
    <main class="shell adm-main">
        <section class="adm-page-head">
            <div>
                <p class="eyebrow">Dành cho người thân · Bước 1 / 5</p>
                <h1>Đăng ký lưu trú mới</h1>
                <p class="adm-page-sub">Điền thông tin cho 1 hoặc 2 người cao tuổi cùng lúc, tải giấy tờ xác minh và hồ sơ bệnh án (PDF hoặc ảnh), hệ thống tự ước tính chi phí bên phải.</p>
            </div>
            <div class="adm-head-actions">
                <a class="button button-outline" href="${pageContext.request.contextPath}/admissions">← Danh sách hồ sơ</a>
            </div>
        </section>

        <c:if test="${not empty error}">
            <p class="adm-callout adm-callout--error" role="alert"><strong>Không thể gửi hồ sơ</strong><c:out value="${error}"/></p>
        </c:if>

        <c:set var="isDualMode" value="${param.personCount == '2'}"/>
        <form class="workflow-form" method="post" enctype="multipart/form-data">
            <input type="hidden" name="csrf" id="adm-csrf" value="${csrf}">
            <input type="hidden" name="personCount" id="person-count-input" value="${isDualMode ? '2' : '1'}">
            <input type="hidden" name="vitals1" id="vitals-1" value="<c:out value='${param.vitals1}'/>">
            <input type="hidden" name="vitals2" id="vitals-2" value="<c:out value='${param.vitals2}'/>">
            <div style="margin-bottom:1rem;">
                <div class="adm-mode-tabs" role="tablist" aria-label="Số người đăng ký">
                    <button type="button" role="tab" class="adm-mode-btn ${!isDualMode ? 'is-active' : ''}" data-person-mode="1" aria-selected="${!isDualMode}">Đăng ký 1 người cao tuổi</button>
                    <button type="button" role="tab" class="adm-mode-btn ${isDualMode ? 'is-active' : ''}" data-person-mode="2" aria-selected="${isDualMode}">Đăng ký 2 người cùng lúc (ở chung / cùng đợt)</button>
                </div>
            </div>
            <div class="adm-workspace">
                <div class="adm-stack">
                    <fieldset class="workflow-card adm-form-card">
                        <div class="adm-card-head">
                            <legend><span class="adm-step-num">01</span> Thông tin người cao tuổi <span id="person1-title-suffix" ${isDualMode ? '' : 'hidden'}>(Người thứ 1)</span></legend>
                        </div>
                        <div class="workflow-fields">
                            <label>Họ và tên<input name="name" maxlength="150" placeholder="Ví dụ: Nguyễn Văn An" value="<c:out value='${param.name}'/>" required></label>
                            <label>Số CCCD người cao tuổi <small>(12 chữ số)</small><input id="elderly-cccd" name="elderlyCccd" inputmode="numeric" pattern="[0-9]{12}" maxlength="12" placeholder="Ví dụ: 001046012345" value="<c:out value='${param.elderlyCccd}'/>" required></label>
                            <label>Ngày sinh<input type="date" name="birth" max="${today}" value="<c:out value='${param.birth}'/>" required></label>
                            <label>Giới tính<select name="gender" required>
                                <option value="">Chọn giới tính</option>
                                <c:forEach items="${['Nam', 'Nữ', 'Khác']}" var="gender">
                                    <option value="${gender}" ${param.gender == gender ? 'selected' : ''}>${gender}</option>
                                </c:forEach>
                            </select></label>
                            <label class="workflow-wide">Địa chỉ hiện tại<input id="address-1" name="address" maxlength="500" placeholder="Số nhà, đường, quận/huyện, tỉnh/thành" value="<c:out value='${param.address}'/>" required></label>
                            <label>Tiền sử bệnh <small>(không bắt buộc)</small><textarea name="history" maxlength="4000" placeholder="Tăng huyết áp, tiểu đường, xương khớp..."><c:out value="${param.history}"/></textarea></label>
                            <label>Dị ứng thuốc / thực phẩm <small>(không bắt buộc)</small><textarea name="allergies" maxlength="2000" placeholder="Ghi rõ loại dị ứng nếu có"><c:out value="${param.allergies}"/></textarea></label>
                        </div>

                        <div data-dual-only ${isDualMode ? '' : 'hidden'} style="margin-top:1.15rem; padding-top:1.15rem; border-top:1px dashed var(--adm-border-strong);">
                            <div class="adm-card-head" style="margin-bottom:.75rem;">
                                <strong style="font-size:.98rem; color:var(--adm-accent);">Người cao tuổi thứ 2</strong>
                                <button type="button" class="button button-outline button-small" id="copy-address-btn">Dùng cùng địa chỉ người 1</button>
                            </div>
                            <div class="workflow-fields">
                                <label>Họ và tên <small>(Người 2)</small><input name="name2" maxlength="150" placeholder="Ví dụ: Trần Thị Hoa" value="<c:out value='${param.name2}'/>" required></label>
                                <label>Số CCCD <small>(Người 2 · 12 chữ số)</small><input id="elderly-cccd-2" name="elderlyCccd2" inputmode="numeric" pattern="[0-9]{12}" maxlength="12" placeholder="Ví dụ: 001048054321" value="<c:out value='${param.elderlyCccd2}'/>" required></label>
                                <label>Ngày sinh <small>(Người 2)</small><input type="date" name="birth2" max="${today}" value="<c:out value='${param.birth2}'/>" required></label>
                                <label>Giới tính <small>(Người 2)</small><select name="gender2" required>
                                    <option value="">Chọn giới tính</option>
                                    <c:forEach items="${['Nam', 'Nữ', 'Khác']}" var="gender">
                                        <option value="${gender}" ${param.gender2 == gender ? 'selected' : ''}>${gender}</option>
                                    </c:forEach>
                                </select></label>
                                <label class="workflow-wide">Địa chỉ hiện tại <small>(Người 2)</small><input id="address-2" name="address2" maxlength="500" placeholder="Số nhà, đường, quận/huyện, tỉnh/thành" value="<c:out value='${param.address2}'/>" required></label>
                                <label>Tiền sử bệnh <small>(Người 2 · không bắt buộc)</small><textarea name="history2" maxlength="4000" placeholder="Tăng huyết áp, tiểu đường, xương khớp..."><c:out value="${param.history2}"/></textarea></label>
                                <label>Dị ứng thuốc / thực phẩm <small>(Người 2 · không bắt buộc)</small><textarea name="allergies2" maxlength="2000" placeholder="Ghi rõ loại dị ứng nếu có"><c:out value="${param.allergies2}"/></textarea></label>
                            </div>
                        </div>
                    </fieldset>

                    <fieldset class="workflow-card adm-form-card">
                        <div class="adm-card-head">
                            <legend><span class="adm-step-num">02</span> Đại diện gia đình &amp; Hồ sơ PDF / Ảnh</legend>
                        </div>
                        <div class="workflow-fields">
                            <label>Số CCCD người thân <small>(12 chữ số)</small><input id="family-cccd" name="familyCccd" inputmode="numeric" pattern="[0-9]{12}" maxlength="12" placeholder="Ví dụ: 001182067890" value="<c:out value='${empty param.familyCccd ? defaultFamilyCccd : param.familyCccd}'/>" required></label>
                            <label><span id="rel1-label">${isDualMode ? 'Quan hệ với người thứ 1' : 'Mối quan hệ với người cao tuổi'}</span><input name="relationship" maxlength="50" placeholder="Ví dụ: Con ruột, Con dâu, Cháu nội" value="<c:out value='${param.relationship}'/>" required></label>
                            <label data-dual-only ${isDualMode ? '' : 'hidden'}>Quan hệ với người thứ 2<input name="relationship2" maxlength="50" placeholder="Ví dụ: Con ruột, Mẹ ruột..." value="<c:out value='${param.relationship2}'/>" required></label>
                            <label class="workflow-wide">Căn cứ đại diện <small>(không bắt buộc)</small><input name="authority" maxlength="255" placeholder="Ví dụ: CCCD &amp; Giấy khai sinh / Sổ hộ khẩu" value="<c:out value='${param.authority}'/>"></label>
                            <label class="adm-file-box">
                                <span>Giấy tờ xác minh quan hệ <small>(bắt buộc · PDF hoặc ảnh ≤ 5 MB)</small></span>
                                <input type="file" name="proof" accept="application/pdf,image/jpeg,image/png,image/webp,.pdf,.jpg,.jpeg,.png,.webp" required>
                                <span class="adm-file-meta" data-file-meta>Nhận PDF hoặc ảnh JPG, PNG, WEBP tối đa 5 MB.</span>
                            </label>
                            <label class="adm-file-box">
                                <span>Hồ sơ y tế / bệnh án <small>(bắt buộc · PDF hoặc ảnh ≤ 5 MB)</small></span>
                                <input type="file" id="medical-file-1" name="medical" accept="application/pdf,image/jpeg,image/png,image/webp,.pdf,.jpg,.jpeg,.png,.webp" required>
                                <span class="adm-file-meta" data-file-meta>Tải Giấy khám sức khỏe (Mẫu 03 / PDF / ảnh) để hệ thống tự điền thông tin y tế cho bác sĩ.</span>
                                <span style="display:flex; flex-wrap:wrap; align-items:center; gap:.5rem; margin-top:.35rem;">
                                    <button type="button" class="button button-outline button-small" id="btn-extract-1">Trích xuất tự động vào form</button>
                                    <span id="extract-status-1" class="adm-field-sub"></span>
                                </span>
                                <span id="vitals-preview-1" class="adm-callout adm-callout--ok" style="display:none; margin-top:.45rem; font-size:.82rem;"></span>
                            </label>
                            <label class="adm-file-box" data-dual-only ${isDualMode ? '' : 'hidden'}>
                                <span>Giấy tờ xác minh (Người 2) <small>(bỏ trống nếu dùng chung tệp trên)</small></span>
                                <input type="file" name="proof2" accept="application/pdf,image/jpeg,image/png,image/webp,.pdf,.jpg,.jpeg,.png,.webp">
                                <span class="adm-file-meta" data-file-meta>Tùy chọn nếu khác hộ khẩu / giấy tờ riêng.</span>
                            </label>
                            <label class="adm-file-box" data-dual-only ${isDualMode ? '' : 'hidden'}>
                                <span>Hồ sơ y tế / bệnh án (Người 2) <small>(bắt buộc · PDF hoặc ảnh ≤ 5 MB)</small></span>
                                <input type="file" id="medical-file-2" name="medical2" accept="application/pdf,image/jpeg,image/png,image/webp,.pdf,.jpg,.jpeg,.png,.webp" required>
                                <span class="adm-file-meta" data-file-meta>Tải Giấy khám sức khỏe người 2 để tự điền thông tin y tế.</span>
                                <span style="display:flex; flex-wrap:wrap; align-items:center; gap:.5rem; margin-top:.35rem;">
                                    <button type="button" class="button button-outline button-small" id="btn-extract-2">Trích xuất cho Người 2</button>
                                    <span id="extract-status-2" class="adm-field-sub"></span>
                                </span>
                                <span id="vitals-preview-2" class="adm-callout adm-callout--ok" style="display:none; margin-top:.45rem; font-size:.82rem;"></span>
                            </label>
                        </div>
                    </fieldset>

                    <fieldset class="workflow-card adm-form-card">
                        <div class="adm-card-head">
                            <legend><span class="adm-step-num">03</span> Nhu cầu lưu trú &amp; Dịch vụ kèm theo</legend>
                        </div>
                        <div class="workflow-fields">
                            <label>Ngày bắt đầu lưu trú<input type="date" id="admission-starts" name="starts" min="${today}" value="<c:out value='${empty param.starts ? today : param.starts}'/>" required></label>
                            <label>Thời hạn lưu trú
                                <select id="admission-duration" name="durationMonths" required>
                                    <option value="">Chọn thời hạn</option>
                                    <c:forEach items="${stayTerms}" var="term">
                                        <option value="${term}" ${param.durationMonths == term ? 'selected' : ''}>${term == 12 ? '1 năm (12 tháng)' : term.toString().concat(' tháng')}</option>
                                    </c:forEach>
                                </select>
                                <span id="duration-end-hint" class="adm-field-sub" style="display:none; margin-top:.3rem;"></span>
                            </label>
                            <div class="workflow-wide">
                                <c:set var="activeTier" value="${not empty roomTiers ? roomTiers[0].key : 'STANDARD'}"/>
                                <c:if test="${not empty param.roomType}">
                                    <c:forEach items="${roomTypes}" var="rtCheck">
                                        <c:if test="${param.roomType == rtCheck.id}"><c:set var="activeTier" value="${rtCheck.qualityKey}"/></c:if>
                                    </c:forEach>
                                </c:if>
                                <span class="adm-form-label">1. Chọn hạng phòng <small>(3 phân hạng tiện nghi)</small></span>
                                <div class="adm-tier-tabs" role="tablist" aria-label="Phân hạng phòng">
                                    <c:forEach items="${roomTiers}" var="tier">
                                        <button type="button" role="tab"
                                                class="adm-tier-tab ${tier.key == activeTier ? 'is-active' : ''}"
                                                aria-selected="${tier.key == activeTier ? 'true' : 'false'}"
                                                data-tier-tab="${tier.key}">
                                            <span class="adm-tier-top">
                                                <strong><c:out value="${tier.title}"/></strong>
                                                <span class="adm-room-tier"><c:out value="${tier.badge}"/></span>
                                            </span>
                                            <span class="adm-tier-sub"><c:out value="${tier.summary}"/></span>
                                            <span class="adm-tier-foot">
                                                <span class="adm-tier-from">Từ <strong><fmt:formatNumber value="${tier.minPrice}"/> ₫</strong></span>
                                                <span class="adm-tier-count ${tier.availableBeds > 0 ? 'is-open' : 'is-full'}">
                                                    <c:choose>
                                                        <c:when test="${tier.availableBeds > 0}">Còn ${tier.availableBeds} giường</c:when>
                                                        <c:otherwise>Hết giường</c:otherwise>
                                                    </c:choose>
                                                </span>
                                            </span>
                                        </button>
                                    </c:forEach>
                                </div>

                                <span class="adm-form-label" style="margin-top:.95rem;">2. Chọn loại số giường <small>(tổng số giường tính trên tất cả các phòng vật lý cùng loại)</small></span>
                                <c:forEach items="${roomTiers}" var="tier">
                                    <div class="adm-tier-panel" data-tier-panel="${tier.key}" ${tier.key == activeTier ? '' : 'hidden'}>
                                        <div class="adm-room-grid" role="radiogroup" aria-label="Loại phòng thuộc ${tier.title}">
                                            <c:forEach items="${tier.options}" var="room" varStatus="optLoop">
                                                <label class="adm-room-card ${room.availableBeds == 0 ? 'is-full' : ''}">
                                                    <input type="radio" name="roomType" value="${room.id}"
                                                           data-price="${room.price}" data-avail="${room.availableBeds}"
                                                           data-total="${room.totalBeds}" data-cap="${room.capacityBeds}" data-tier="${tier.key}"
                                                           data-label="${fn:escapeXml(room.labelVi)}"
                                                           ${not empty param.roomType and param.roomType == room.id ? 'checked' : ''}
                                                           ${tier.key == activeTier and optLoop.first ? 'required' : ''}>
                                                    <span class="adm-room-main">
                                                        <span class="adm-room-head">
                                                            <strong class="adm-room-title"><c:out value="${room.capacityTitle}"/></strong>
                                                            <span class="adm-room-tier">${room.capacityBeds} giường/phòng</span>
                                                        </span>
                                                        <c:if test="${not empty room.description}">
                                                            <span class="adm-room-desc"><c:out value="${room.description}"/></span>
                                                        </c:if>
                                                        <span class="adm-room-tags">
                                                            <span class="adm-room-chip">
                                                                <svg class="adm-icon-xs" viewBox="0 0 24 24" aria-hidden="true"><path d="M3 21h18M5 21V7l8-4v18M19 21V11l-6-4M9 9v.01M9 12v.01M9 15v.01"/></svg>
                                                                ${room.roomCount} phòng
                                                            </span>
                                                            <c:choose>
                                                                <c:when test="${room.availableBeds > 0}">
                                                                    <span class="adm-room-avail is-open"><span class="adm-dot"></span>Còn ${room.availableBeds} / ${room.totalBeds} giường</span>
                                                                </c:when>
                                                                <c:otherwise>
                                                                    <span class="adm-room-avail is-full"><span class="adm-dot"></span>Hết giường (0 / ${room.totalBeds})</span>
                                                                </c:otherwise>
                                                            </c:choose>
                                                        </span>
                                                    </span>
                                                    <span class="adm-room-price">
                                                        <strong><fmt:formatNumber value="${room.price}"/> ₫</strong>
                                                        <small>/ tháng</small>
                                                    </span>
                                                </label>
                                            </c:forEach>
                                        </div>
                                    </div>
                                </c:forEach>
                                <span id="room-avail-hint" class="adm-callout adm-callout--warn" style="margin-top:.55rem; display:none; font-weight:500;"></span>
                            </div>
                            <div class="workflow-wide" data-dual-only ${isDualMode ? '' : 'hidden'}>
                                <label class="adm-check-card">
                                    <input type="checkbox" id="dual-share-room" name="shareRoom" value="yes" ${empty param.personCount or param.shareRoom == 'yes' ? 'checked' : ''}>
                                    Xếp 2 người ở chung cùng 1 phòng (ví dụ 2 ông bà — chọn loại phòng từ 2 giường trở lên)
                                </label>
                                <span id="dual-room-cap-hint" class="adm-callout adm-callout--error" style="margin-top:.45rem; display:none;"></span>
                            </div>
                            <c:if test="${not empty companionCandidates}">
                                <label class="workflow-wide" data-single-only ${isDualMode ? 'hidden' : ''}>Đề xuất ở chung phòng với người thân <small>(tùy chọn — ví dụ 2 ông bà ở chung 1 phòng)</small>
                                    <select id="admission-companion" name="companionId">
                                        <option value="" data-room-type="" data-room-name="">Không — đăng ký ở độc lập</option>
                                        <c:forEach items="${companionCandidates}" var="cand">
                                            <option value="${cand.id}" data-room-type="${cand.roomTypeId}" data-room-name="${fn:escapeXml(cand.roomTypeName)}" ${not empty param.companionId and param.companionId == cand.id ? 'selected' : ''}>#<c:out value="${cand.id}"/> · <c:out value="${cand.elderly}"/> · <c:out value="${cand.roomTypeName}"/><c:choose><c:when test="${not empty cand.room}"> (Phòng <c:out value="${cand.room}"/>)</c:when><c:otherwise> (chưa xếp phòng)</c:otherwise></c:choose></option>
                                        </c:forEach>
                                    </select>
                                    <span id="companion-hint" class="adm-field-sub" style="display:none; margin-top:.3rem;"></span>
                                </label>
                            </c:if>
                            <label class="workflow-wide">Nhu cầu chăm sóc hoặc yêu cầu đặc biệt <small>(không bắt buộc)</small><textarea name="care" maxlength="4000" placeholder="Chế độ ăn, hỗ trợ vận động, theo dõi thuốc hàng ngày..."><c:out value="${param.care}"/></textarea></label>
                            <label class="workflow-wide" data-dual-only ${isDualMode ? '' : 'hidden'}>Nhu cầu chăm sóc riêng cho người thứ 2 <small>(để trống nếu giống người 1)</small><textarea name="care2" maxlength="4000" placeholder="Ghi thêm nếu người thứ 2 có yêu cầu chăm sóc riêng..."><c:out value="${param.care2}"/></textarea></label>
                        </div>
                        <h2 class="workflow-subheading" style="font-size:.96rem;">Dịch vụ kèm theo</h2>
                        <div class="adm-service-grid">
                            <c:forEach items="${services}" var="service">
                                <c:set var="selected" value="${false}"/>
                                <c:forEach items="${paramValues.service}" var="choice">
                                    <c:if test="${not empty choice and choice == service.id}"><c:set var="selected" value="${true}"/></c:if>
                                </c:forEach>
                                <label class="adm-service-card">
                                    <input type="checkbox" name="service" value="${service.id}" data-price="${service.price}" ${selected ? 'checked' : ''}>
                                    <span class="adm-service-body">
                                        <span class="adm-service-title"><c:out value="${service.labelVi}" default="${service.label}"/></span>
                                        <c:if test="${not empty service.description}"><span class="adm-service-desc"><c:out value="${service.description}"/></span></c:if>
                                        <small>+<fmt:formatNumber value="${service.price}"/> ₫/tháng</small>
                                    </span>
                                </label>
                            </c:forEach>
                        </div>
                    </fieldset>
                </div>
                <aside class="adm-sticky">
                    <section class="adm-card adm-action-card">
                        <div class="adm-card-head">
                            <h2>Tóm tắt &amp; Ước tính chi phí</h2>
                        </div>
                        <div class="fee-preview" aria-live="polite">
                            <div><span>Số người đăng ký</span><strong id="fee-people-count">${isDualMode ? '2 người' : '1 người'}</strong></div>
                            <div><span>Loại phòng đã chọn</span><strong id="fee-room-name" style="text-align:right; font-size:.86rem;">Chưa chọn</strong></div>
                            <div><span>Thời gian dự kiến</span><strong id="fee-duration" style="text-align:right; font-size:.86rem;">Chưa chọn thời hạn</strong></div>
                            <div><span>Dịch vụ đã chọn</span><strong id="fee-service-count">0 dịch vụ</strong></div>
                            <div><span>Phí phòng dự kiến</span><strong id="fee-room">0 ₫</strong></div>
                            <div><span>Phí dịch vụ kèm theo</span><strong id="fee-care">0 ₫</strong></div>
                            <div><span>Tạm tính (chưa VAT)</span><strong id="fee-subtotal">0 ₫</strong></div>
                            <div><span>Thuế VAT (10%)</span><strong id="fee-vat">0 ₫</strong></div>
                            <div><span id="fee-total-label">Tổng ước tính / tháng</span><strong id="fee-total">0 ₫</strong></div>
                        </div>
                        <p class="workflow-hint" style="margin-top:.85rem;">Sau khi gửi, Nhân viên tiếp nhận sẽ kiểm tra giấy tờ và duyệt hồ sơ trước khi chọn phòng.</p>
                        <div style="margin-top:1rem;">
                            <button class="button adm-btn-full" type="submit">
                                <svg class="adm-icon" viewBox="0 0 24 24" aria-hidden="true"><path d="M22 2L11 13M22 2l-7 20-4-9-9-4 20-7z"/></svg>
                                Gửi yêu cầu lưu trú
                            </button>
                        </div>
                    </section>
                </aside>
            </div>
        </form>
    </main>
    <%@ include file="admission-footer.jspf" %>
    <script>
        (function () {
            var roomRadios = Array.prototype.slice.call(document.querySelectorAll('input[name="roomType"]'));
            var tierTabs = Array.prototype.slice.call(document.querySelectorAll('[data-tier-tab]'));
            var tierPanels = Array.prototype.slice.call(document.querySelectorAll('[data-tier-panel]'));
            var startsInput = document.getElementById('admission-starts');
            var durationSelect = document.getElementById('admission-duration');
            var durationHint = document.getElementById('duration-end-hint');
            var serviceBoxes = document.querySelectorAll('input[name="service"]');
            var personCountInput = document.getElementById('person-count-input');
            var modeButtons = Array.prototype.slice.call(document.querySelectorAll('[data-person-mode]'));
            var dualBlocks = Array.prototype.slice.call(document.querySelectorAll('[data-dual-only]'));
            var singleBlocks = Array.prototype.slice.call(document.querySelectorAll('[data-single-only]'));
            var shareRoomBox = document.getElementById('dual-share-room');
            var dualRoomCapHint = document.getElementById('dual-room-cap-hint');
            var person1Suffix = document.getElementById('person1-title-suffix');
            var rel1Label = document.getElementById('rel1-label');
            var elderlyCccd2 = document.getElementById('elderly-cccd-2');
            var copyAddressBtn = document.getElementById('copy-address-btn');
            var fmt = new Intl.NumberFormat('vi-VN');

            function isDual() {
                return personCountInput && personCountInput.value === '2';
            }

            function activateTier(tierKey) {
                tierTabs.forEach(function (tab) {
                    var active = tab.getAttribute('data-tier-tab') === tierKey;
                    tab.classList.toggle('is-active', active);
                    tab.setAttribute('aria-selected', active ? 'true' : 'false');
                });
                tierPanels.forEach(function (panel) {
                    var active = panel.getAttribute('data-tier-panel') === tierKey;
                    panel.hidden = !active;
                });
                roomRadios.forEach(function (r) { r.required = false; });
                var activePanel = document.querySelector('[data-tier-panel="' + tierKey + '"]');
                if (activePanel) {
                    var firstRadio = activePanel.querySelector('input[name="roomType"]');
                    if (firstRadio) { firstRadio.required = true; }
                }
            }

            tierTabs.forEach(function (tab) {
                tab.addEventListener('click', function () {
                    activateTier(tab.getAttribute('data-tier-tab'));
                });
            });

            function selectedRoomInput() {
                for (var i = 0; i < roomRadios.length; i++) {
                    if (roomRadios[i].checked) { return roomRadios[i]; }
                }
                return null;
            }

            function selectRoomByValue(val) {
                for (var i = 0; i < roomRadios.length; i++) {
                    if (roomRadios[i].value === String(val)) {
                        var tierKey = roomRadios[i].getAttribute('data-tier');
                        if (tierKey) { activateTier(tierKey); }
                        roomRadios[i].checked = true;
                        return true;
                    }
                }
                return false;
            }

            function updateFees() {
                var picked = selectedRoomInput();
                var roomFee = picked ? Number(picked.getAttribute('data-price') || 0) : 0;
                var roomNameEl = document.getElementById('fee-room-name');
                if (roomNameEl) {
                    roomNameEl.textContent = picked ? (picked.getAttribute('data-label') || 'Đã chọn') : 'Chưa chọn';
                }
                var availEl = document.getElementById('room-avail-hint');
                if (availEl) {
                    if (picked && Number(picked.getAttribute('data-avail')) === 0) {
                        var total = Number(picked.getAttribute('data-total') || 0);
                        availEl.style.display = 'block';
                        availEl.textContent = 'Loại phòng này hiện hết giường trống (0 / ' + total + ' giường). Phòng cố định chỉ trống lại khi có cư dân xuất viện — bạn vẫn có thể gửi hồ sơ chờ hoặc chọn loại phòng còn giường ở trên.';
                    } else {
                        availEl.style.display = 'none';
                    }
                }
                var careFee = 0;
                var count = 0;
                serviceBoxes.forEach(function (box) {
                    if (box.checked) {
                        careFee += Number(box.getAttribute('data-price') || 0);
                        count += 1;
                    }
                });
                var people = isDual() ? 2 : 1;
                var subtotalPerPerson = roomFee + careFee;
                var roomTotal = roomFee * people;
                var careTotal = careFee * people;
                var subtotal = subtotalPerPerson * people;
                var vatFee = Math.round(subtotal * 0.1);
                document.getElementById('fee-people-count').textContent = people + ' người';
                document.getElementById('fee-service-count').textContent = count + ' dịch vụ';
                document.getElementById('fee-room').textContent = fmt.format(roomTotal) + ' ₫';
                document.getElementById('fee-care').textContent = fmt.format(careTotal) + ' ₫';
                document.getElementById('fee-subtotal').textContent = fmt.format(subtotal) + ' ₫';
                document.getElementById('fee-vat').textContent = fmt.format(vatFee) + ' ₫';
                document.getElementById('fee-total').textContent = fmt.format(subtotal + vatFee) + ' ₫';
                var totalLabel = document.getElementById('fee-total-label');
                if (totalLabel) {
                    totalLabel.textContent = people === 2 ? 'Tổng ước tính / tháng (2 người)' : 'Tổng ước tính / tháng';
                }
                if (dualRoomCapHint) {
                    var pickedCap = picked ? Number(picked.getAttribute('data-cap') || 1) : 2;
                    if (isDual() && shareRoomBox && shareRoomBox.checked && picked && pickedCap < 2) {
                        dualRoomCapHint.style.display = 'block';
                        dualRoomCapHint.textContent = 'Loại phòng 1 giường không thể ở chung 2 người. Hãy chọn Phòng đôi (2 giường), Phòng 3 hoặc Phòng 4 giường (hoặc bỏ tick ở chung).';
                        picked.setCustomValidity('Ở chung 2 người cần chọn loại phòng từ 2 giường trở lên.');
                    } else {
                        dualRoomCapHint.style.display = 'none';
                        dualRoomCapHint.textContent = '';
                        roomRadios.forEach(function (r) { r.setCustomValidity(''); });
                    }
                }

                var durEl = document.getElementById('fee-duration');
                var months = durationSelect ? parseInt(durationSelect.value, 10) : 0;
                if (startsInput.value && months > 0) {
                    var startParts = startsInput.value.split('-');
                    var sy = parseInt(startParts[0], 10);
                    var sm = parseInt(startParts[1], 10) - 1;
                    var sd = parseInt(startParts[2], 10);
                    var totalM = sm + months;
                    var ty = sy + Math.floor(totalM / 12);
                    var tm = totalM % 12;
                    var lastDay = new Date(ty, tm + 1, 0).getDate();
                    var td = Math.min(sd, lastDay);
                    var startVi = String(sd).padStart(2, '0') + '/' + String(sm + 1).padStart(2, '0') + '/' + sy;
                    var endVi = String(td).padStart(2, '0') + '/' + String(tm + 1).padStart(2, '0') + '/' + ty;
                    var termLabel = months === 12 ? '1 năm' : (months + ' tháng');
                    durEl.textContent = termLabel + ' (' + startVi + ' → ' + endVi + ')';
                    if (durationHint) {
                        durationHint.style.display = 'block';
                        durationHint.textContent = 'Dự kiến kết thúc: ' + endVi;
                    }
                } else {
                    durEl.textContent = 'Chưa chọn thời hạn';
                    if (durationHint) {
                        durationHint.style.display = 'none';
                        durationHint.textContent = '';
                    }
                }
            }

            roomRadios.forEach(function (radio) { radio.addEventListener('change', updateFees); });
            startsInput.addEventListener('change', updateFees);
            if (durationSelect) { durationSelect.addEventListener('change', updateFees); }
            if (shareRoomBox) { shareRoomBox.addEventListener('change', updateFees); }
            serviceBoxes.forEach(function (box) { box.addEventListener('change', updateFees); });

            function syncPersonMode(mode) {
                if (personCountInput) { personCountInput.value = mode; }
                var dual = mode === '2';
                modeButtons.forEach(function (btn) {
                    var active = btn.getAttribute('data-person-mode') === mode;
                    btn.classList.toggle('is-active', active);
                    btn.setAttribute('aria-selected', active ? 'true' : 'false');
                });
                if (person1Suffix) { person1Suffix.hidden = !dual; }
                if (rel1Label) { rel1Label.textContent = dual ? 'Quan hệ với người thứ 1' : 'Mối quan hệ với người cao tuổi'; }
                dualBlocks.forEach(function (block) {
                    block.hidden = !dual;
                    block.querySelectorAll('input, select, textarea').forEach(function (el) {
                        el.disabled = !dual;
                    });
                });
                singleBlocks.forEach(function (block) {
                    block.hidden = dual;
                    block.querySelectorAll('input, select, textarea').forEach(function (el) {
                        el.disabled = dual;
                    });
                });
                validateCccdPair();
                updateFees();
            }
            modeButtons.forEach(function (btn) {
                btn.addEventListener('click', function () {
                    syncPersonMode(btn.getAttribute('data-person-mode'));
                });
            });
            if (copyAddressBtn) {
                copyAddressBtn.addEventListener('click', function () {
                    var a1 = document.getElementById('address-1');
                    var a2 = document.getElementById('address-2');
                    if (a1 && a2) { a2.value = a1.value; }
                });
            }

            var companionSelect = document.getElementById('admission-companion');
            var companionHint = document.getElementById('companion-hint');
            function syncCompanionRoom(autoSelect) {
                if (!companionSelect || !companionHint) { return; }
                var opt = companionSelect.options[companionSelect.selectedIndex];
                if (!opt || !opt.value) {
                    companionHint.style.display = 'none';
                    return;
                }
                var compRoomType = opt.getAttribute('data-room-type');
                var compRoomName = opt.getAttribute('data-room-name');
                var current = selectedRoomInput();
                if (autoSelect && compRoomType && !current) {
                    if (selectRoomByValue(compRoomType)) {
                        updateFees();
                        current = selectedRoomInput();
                    }
                }
                companionHint.style.display = 'block';
                if (compRoomType && current && current.value !== compRoomType) {
                    companionHint.style.color = '#b45309';
                    companionHint.textContent = 'Lưu ý: hồ sơ người thân đang chọn hạng "' + compRoomName + '". Nên chọn cùng hạng phòng để nhân viên xếp chung 1 phòng.';
                } else {
                    companionHint.style.color = '#15803d';
                    companionHint.textContent = 'Nhân viên tiếp nhận sẽ ưu tiên xếp giường trong cùng phòng với hồ sơ này khi duyệt phòng.';
                }
            }
            if (companionSelect) {
                companionSelect.addEventListener('change', function () { syncCompanionRoom(true); });
                roomRadios.forEach(function (radio) { radio.addEventListener('change', function () { syncCompanionRoom(false); }); });
                syncCompanionRoom(false);
            }

            var elderlyCccd = document.getElementById('elderly-cccd');
            var familyCccd = document.getElementById('family-cccd');
            function validateCccdPair() {
                if (!elderlyCccd || !familyCccd) { return; }
                elderlyCccd.value = elderlyCccd.value.replace(/\D+/g, '').slice(0, 12);
                familyCccd.value = familyCccd.value.replace(/\D+/g, '').slice(0, 12);
                if (elderlyCccd.value.length === 12 && elderlyCccd.value === familyCccd.value) {
                    familyCccd.setCustomValidity('Số CCCD của người thân và người cao tuổi không được trùng nhau.');
                } else {
                    familyCccd.setCustomValidity('');
                }
                if (elderlyCccd2) {
                    elderlyCccd2.value = elderlyCccd2.value.replace(/\D+/g, '').slice(0, 12);
                    if (isDual() && elderlyCccd2.value.length === 12 && elderlyCccd2.value === familyCccd.value) {
                        elderlyCccd2.setCustomValidity('Số CCCD của người cao tuổi thứ 2 và người thân không được trùng nhau.');
                    } else if (isDual() && elderlyCccd2.value.length === 12 && elderlyCccd2.value === elderlyCccd.value) {
                        elderlyCccd2.setCustomValidity('Số CCCD của hai người cao tuổi không được trùng nhau.');
                    } else {
                        elderlyCccd2.setCustomValidity('');
                    }
                }
            }
            if (elderlyCccd && familyCccd) {
                elderlyCccd.addEventListener('input', validateCccdPair);
                familyCccd.addEventListener('input', validateCccdPair);
            }
            if (elderlyCccd2) {
                elderlyCccd2.addEventListener('input', validateCccdPair);
            }
            syncPersonMode(personCountInput ? personCountInput.value : '1');

            var MAX_PDF_BYTES = 5 * 1024 * 1024;
            document.querySelectorAll('input[type="file"]').forEach(function (input) {
                input.addEventListener('change', function () {
                    var file = input.files && input.files[0];
                    var meta = input.parentElement ? input.parentElement.querySelector('[data-file-meta]') : null;
                    if (!file) {
                        input.setCustomValidity('');
                        if (meta) { meta.textContent = 'Chưa chọn tệp.'; meta.className = 'adm-file-meta'; }
                        return;
                    }
                    var mb = (file.size / (1024 * 1024)).toFixed(2);
                    if (file.size > MAX_PDF_BYTES) {
                        input.setCustomValidity('Tệp vượt quá giới hạn 5 MB (' + mb + ' MB). Vui lòng chọn tệp nhỏ hơn 5 MB.');
                        input.reportValidity();
                        if (meta) { meta.textContent = file.name + ' (' + mb + ' MB) — vượt giới hạn 5 MB!'; meta.className = 'adm-file-meta is-bad'; }
                    } else {
                        input.setCustomValidity('');
                        if (meta) { meta.textContent = 'Đã chọn: ' + file.name + ' (' + mb + ' MB)'; meta.className = 'adm-file-meta is-ok'; }
                    }
                });
            });

            document.querySelectorAll('input[name], select[name], textarea[name]').forEach(function (el) {
                el.addEventListener('input', function () { el.dataset.userEdited = '1'; });
                el.addEventListener('change', function () { if (el.type !== 'file') { el.dataset.userEdited = '1'; } });
            });

            function fillField(name, val, forceOverwrite) {
                if (!val) { return; }
                var el = document.querySelector('[name="' + name + '"]');
                if (!el) { return; }
                if (forceOverwrite || !el.dataset.userEdited || !el.value) {
                    el.value = val;
                }
            }

            function wireMedicalExtract(fileInputId, btnId, statusId, vitalsInputId, vitalsPreviewId, isSecond) {
                var fileEl = document.getElementById(fileInputId);
                var btnEl = document.getElementById(btnId);
                var statusEl = document.getElementById(statusId);
                var vitalsHidden = document.getElementById(vitalsInputId);
                var vitalsBox = document.getElementById(vitalsPreviewId);
                if (!fileEl || !btnEl || !statusEl) { return; }

                function runExtract(forceOverwrite) {
                    var file = fileEl.files && fileEl.files[0];
                    if (!file) {
                        statusEl.style.color = '#b45309';
                        statusEl.textContent = 'Hãy chọn tệp PDF hoặc ảnh trước.';
                        return;
                    }
                    if (file.size > MAX_PDF_BYTES) {
                        return;
                    }
                    var csrfEl = document.getElementById('adm-csrf');
                    var fd = new FormData();
                    fd.append('csrf', csrfEl ? csrfEl.value : '');
                    fd.append('file', file);

                    btnEl.disabled = true;
                    statusEl.style.color = '#475569';
                    statusEl.textContent = 'Đang đọc hồ sơ sức khỏe...';

                    fetch('${pageContext.request.contextPath}/admissions/extract-medical', {
                        method: 'POST',
                        body: fd,
                        credentials: 'same-origin'
                    }).then(function (resp) {
                        return resp.json().then(function (json) { return { ok: resp.ok, json: json }; });
                    }).then(function (res) {
                        if (!res.ok || !res.json.success) {
                            statusEl.style.color = '#b91c1c';
                            statusEl.textContent = (res.json && res.json.error) ? res.json.error : 'Không thể đọc tệp tự động.';
                            return;
                        }
                        var d = res.json.data || {};
                        var sfx = isSecond ? '2' : '';
                        fillField('name' + sfx, d.fullName, forceOverwrite);
                        fillField('elderlyCccd' + sfx, d.citizenId, forceOverwrite);
                        fillField('birth' + sfx, d.dateOfBirth, forceOverwrite);
                        fillField('gender' + sfx, d.gender, forceOverwrite);
                        fillField('address' + sfx, d.address, forceOverwrite);
                        fillField('history' + sfx, d.history, forceOverwrite);
                        fillField('allergies' + sfx, d.allergies, forceOverwrite);
                        fillField('care' + sfx, d.care, forceOverwrite);
                        validateCccdPair();

                        if (vitalsHidden && d.vitals) {
                            vitalsHidden.value = JSON.stringify(d.vitals);
                        }
                        if (vitalsBox) {
                            vitalsBox.textContent = '';
                            if (d.vitalsSummary) {
                                var titleStrong = document.createElement('strong');
                                titleStrong.textContent = 'Chỉ số sức khỏe sẽ lưu cho Bác sĩ';
                                vitalsBox.appendChild(titleStrong);
                                vitalsBox.appendChild(document.createTextNode(d.vitalsSummary));
                                vitalsBox.style.display = 'block';
                            } else {
                                vitalsBox.style.display = 'none';
                            }
                        }
                        statusEl.style.color = '#15803d';
                        statusEl.textContent = d.notice || 'Đã trích xuất xong.';
                    }).catch(function () {
                        statusEl.style.color = '#b91c1c';
                        statusEl.textContent = 'Lỗi kết nối khi trích xuất tệp.';
                    }).finally(function () {
                        btnEl.disabled = false;
                    });
                }

                btnEl.addEventListener('click', function () { runExtract(true); });
                fileEl.addEventListener('change', function () {
                    if (fileEl.files && fileEl.files[0] && fileEl.files[0].size <= MAX_PDF_BYTES) {
                        runExtract(false);
                    }
                });
            }

            wireMedicalExtract('medical-file-1', 'btn-extract-1', 'extract-status-1', 'vitals-1', 'vitals-preview-1', false);
            wireMedicalExtract('medical-file-2', 'btn-extract-2', 'extract-status-2', 'vitals-2', 'vitals-preview-2', true);
        })();
    </script>
</body>
</html>
