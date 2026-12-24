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
                <p class="eyebrow">${selfRegistration ? 'Cư dân tự đăng ký · Bước 1 / 5' : 'Dành cho người thân · Bước 1 / 5'}</p>
                <h1>${selfRegistration ? 'Tự đăng ký lưu trú mới' : 'Đăng ký lưu trú mới'}</h1>
                <p class="adm-page-sub">${selfRegistration ? 'Điền thông tin cá nhân, đính kèm giấy tờ tùy thân và bệnh án. Kiểm tra chi phí dự kiến trước khi gửi.' : 'Điền thông tin người cao tuổi, đính kèm giấy tờ và bệnh án. Kiểm tra chi phí dự kiến trước khi gửi.'}</p>
            </div>
            <div class="adm-head-actions">
                <a class="button button-outline" href="${pageContext.request.contextPath}/admissions">← Danh sách hồ sơ</a>
            </div>
        </section>

        <c:if test="${not empty error}">
            <p class="adm-callout adm-callout--error" role="alert"><strong>Không thể gửi hồ sơ</strong><c:out value="${error}"/></p>
        </c:if>

        <form class="workflow-form" method="post" enctype="multipart/form-data">
            <input type="hidden" name="csrf" id="adm-csrf" value="${csrf}">
            <input type="hidden" name="personCount" value="1">
            <div class="adm-workspace">
                <div class="adm-stack">
                    <fieldset class="workflow-card adm-form-card">
                        <div class="adm-card-head">
                            <legend><span class="adm-step-num">01</span> Thông tin người cao tuổi</legend>
                        </div>
                        <div class="workflow-fields">
                            <label><span>Họ và tên</span><input id="elderly-name" name="name" minlength="2" maxlength="150" placeholder="Ví dụ: Nguyễn Văn An" value="<c:out value='${empty param.name and selfRegistration ? defaultName : param.name}'/>" required></label>
                            <label><span>${selfRegistration ? 'Số CCCD của bạn' : 'Số CCCD người cao tuổi'} <small>(12 chữ số)</small></span><input id="elderly-cccd" name="elderlyCccd" inputmode="numeric" pattern="[0-9]{12}" maxlength="12" placeholder="Ví dụ: 001046012345" value="<c:out value='${empty param.elderlyCccd and selfRegistration ? defaultFamilyCccd : param.elderlyCccd}'/>" required></label>
                            <label><span>Ngày sinh <small>(${minAge}–${maxAge} tuổi)</small></span><input type="date" id="elderly-birth" name="birth" min="${minBirth}" max="${maxBirth}" value="<c:out value='${param.birth}'/>" required></label>
                            <label><span>Giới tính</span><select name="gender" required>
                                <option value="">Chọn giới tính</option>
                                <c:forEach items="${['Nam', 'Nữ', 'Khác']}" var="gender">
                                    <option value="${gender}" ${param.gender == gender ? 'selected' : ''}>${gender}</option>
                                </c:forEach>
                            </select></label>
                            <label class="workflow-wide"><span>Địa chỉ hiện tại</span><input id="elderly-address" name="address" minlength="5" maxlength="500" placeholder="Số nhà, đường, quận/huyện, tỉnh/thành" value="<c:out value='${param.address}'/>" required></label>
                            <label><span>Tiền sử bệnh <small>(không bắt buộc)</small></span><textarea name="history" maxlength="4000" placeholder="Tăng huyết áp, tiểu đường, xương khớp..."><c:out value="${param.history}"/></textarea></label>
                            <label><span>Dị ứng thuốc / thực phẩm <small>(không bắt buộc)</small></span><textarea name="allergies" maxlength="2000" placeholder="Ghi rõ loại dị ứng nếu có"><c:out value="${param.allergies}"/></textarea></label>
                            <label class="workflow-wide"><span>Nhu cầu chăm sóc hoặc yêu cầu đặc biệt <small>(không bắt buộc)</small></span><textarea name="care" maxlength="4000" placeholder="Chế độ ăn, hỗ trợ vận động, theo dõi thuốc hàng ngày..."><c:out value="${param.care}"/></textarea></label>
                            <div class="workflow-wide" style="margin-top:.35rem; padding-top:.85rem; border-top:1px solid #f1f5f9;">
                                <span class="adm-form-label" style="margin-bottom:.55rem;">Giấy tờ &amp; Hồ sơ y tế của người cao tuổi</span>
                                <div class="workflow-fields">
                                    <label class="adm-file-box">
                                        <span>${selfRegistration ? 'Giấy tờ tùy thân (CCCD / Hộ chiếu)' : 'Giấy tờ xác minh quan hệ'} <small>(bắt buộc · PDF/Ảnh ≤ 5 MB)</small></span>
                                        <input type="file" name="proof" accept="application/pdf,image/jpeg,image/png,image/webp,.pdf,.jpg,.jpeg,.png,.webp" required>
                                        <span class="adm-file-meta" data-file-meta>Nhận PDF hoặc ảnh JPG, PNG, WEBP tối đa 5 MB.</span>
                                    </label>
                                    <label class="adm-file-box">
                                        <span>Hồ sơ y tế / bệnh án <small>(bắt buộc · hỗ trợ quét tự động)</small></span>
                                        <input type="file" id="medical-file-1" name="medical" accept="application/pdf,image/jpeg,image/png,image/webp,.pdf,.jpg,.jpeg,.png,.webp" required>
                                        <span class="adm-file-meta" data-file-meta>Chọn PDF hoặc ảnh để xem thông tin nhận diện được trước khi điền.</span>
                                        <span style="display:flex; flex-wrap:wrap; align-items:center; gap:.5rem; margin-top:.2rem;">
                                            <button type="button" class="button button-outline button-small" id="btn-extract-1" style="display:none;">Quét lại</button>
                                        </span>
                                    </label>
                                </div>
                            </div>
                            <section class="workflow-wide adm-ocr" hidden id="ocr-preview" aria-label="Đối chiếu bệnh án">
                                <div class="adm-ocr-head">
                                    <strong>Đối chiếu bệnh án</strong>
                                    <a id="ocr-original" target="_blank" rel="noopener noreferrer" hidden>Xem bản gốc ↗</a>
                                </div>
                                <p id="extract-status-1" role="status" aria-live="polite"></p>
                                <dl id="ocr-fields"></dl>
                                <p id="vitals-preview-1" hidden></p>
                                <button type="button" class="button button-small" id="ocr-apply" hidden>Điền các ô trống</button>
                            </section>
                        </div>
                    </fieldset>

                    <fieldset class="workflow-card adm-form-card">
                        <div class="adm-card-head">
                            <legend><span class="adm-step-num">02</span> ${selfRegistration ? 'Thông tin đăng ký &amp; Liên hệ' : 'Người thân đại diện'}</legend>
                        </div>
                        <c:choose>
                            <c:when test="${selfRegistration}">
                                <div class="workflow-fields">
                                    <label class="workflow-wide"><span>Hình thức đăng ký</span><input value="Cư dân tự đăng ký trực tiếp (Bản thân)" readonly></label>
                                    <label class="workflow-wide"><span>Thông tin liên hệ người bảo lãnh / ghi chú thêm <small>(không bắt buộc)</small></span><input name="authority" maxlength="255" placeholder="Ví dụ: Tự đại diện ký hợp đồng / Người liên hệ khẩn cấp..." value="<c:out value='${param.authority}'/>"></label>
                                </div>
                            </c:when>
                            <c:otherwise>
                                <div class="workflow-fields">
                                    <label><span>Số CCCD người thân <small>(12 chữ số)</small></span><input id="family-cccd" name="familyCccd" inputmode="numeric" pattern="[0-9]{12}" maxlength="12" placeholder="Ví dụ: 001182067890" value="<c:out value='${empty param.familyCccd ? defaultFamilyCccd : param.familyCccd}'/>" required></label>
                                    <label><span>Mối quan hệ với người cao tuổi</span><input id="family-relationship" name="relationship" minlength="2" maxlength="50" placeholder="Ví dụ: Con ruột, Con dâu, Cháu nội" value="<c:out value='${param.relationship}'/>" required></label>
                                    <label class="workflow-wide"><span>Căn cứ đại diện <small>(không bắt buộc)</small></span><input name="authority" maxlength="255" placeholder="Ví dụ: CCCD &amp; Giấy khai sinh / Sổ hộ khẩu" value="<c:out value='${param.authority}'/>"></label>
                                </div>
                            </c:otherwise>
                        </c:choose>
                    </fieldset>

                    <fieldset class="workflow-card adm-form-card">
                        <div class="adm-card-head">
                            <legend><span class="adm-step-num">03</span> Thời hạn, Loại phòng &amp; Dịch vụ kèm theo</legend>
                        </div>
                        <div class="workflow-fields">
                            <label><span>Ngày bắt đầu lưu trú</span><input type="date" id="admission-starts" name="starts" min="${today}" max="${maxStarts}" value="<c:out value='${empty param.starts ? today : param.starts}'/>" required></label>
                            <label><span>Thời hạn lưu trú</span>
                                <select id="admission-duration" name="durationMonths" required>
                                    <option value="">Chọn thời hạn</option>
                                    <c:forEach items="${stayTerms}" var="term">
                                        <option value="${term}" ${param.durationMonths == term ? 'selected' : ''}>${term == 12 ? '1 năm (12 tháng)' : term.toString().concat(' tháng')}</option>
                                    </c:forEach>
                                </select>
                                <span id="duration-end-hint" class="adm-duration-hint" style="display:none;"></span>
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
                            <div><span>Loại phòng đã chọn</span><strong id="fee-room-name" style="text-align:right; font-size:.86rem;">Chưa chọn</strong></div>
                            <div><span>Thời gian dự kiến</span><strong id="fee-duration" style="text-align:right; font-size:.86rem;">Chưa chọn thời hạn</strong></div>
                            <div><span>Dịch vụ đã chọn</span><strong id="fee-service-count">0 dịch vụ</strong></div>
                            <div><span>Phí phòng dự kiến</span><strong id="fee-room">0 ₫</strong></div>
                            <div><span>Phí dịch vụ kèm theo</span><strong id="fee-care">0 ₫</strong></div>
                            <div><span>Tạm tính (chưa VAT)</span><strong id="fee-subtotal">0 ₫</strong></div>
                            <div><span>Thuế VAT (10%)</span><strong id="fee-vat">0 ₫</strong></div>
                            <div><span>Tổng ước tính / tháng</span><strong id="fee-total">0 ₫</strong></div>
                            <div><span id="fee-term-label">Ước tính cả hợp đồng</span><strong id="fee-term-total">—</strong></div>
                        </div>
                        <p class="workflow-hint" style="margin-top:.85rem;">Kỳ đầu thu trước khi nhận phòng. Mỗi tháng tiếp theo tính từ ngày tương ứng với ngày bắt đầu hợp đồng, hoặc ngày cuối tháng nếu tháng đó thiếu ngày.</p>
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
            var fmt = new Intl.NumberFormat('vi-VN');

            function activateTier(tierKey) {
                tierTabs.forEach(function (tab) {
                    var active = tab.getAttribute('data-tier-tab') === tierKey;
                    tab.classList.toggle('is-active', active);
                    tab.setAttribute('aria-selected', active ? 'true' : 'false');
                });
                tierPanels.forEach(function (panel) {
                    panel.hidden = panel.getAttribute('data-tier-panel') !== tierKey;
                });
                syncRoomRequired();
            }

            function syncRoomRequired() {
                var picked = selectedRoomInput();
                roomRadios.forEach(function (r) {
                    r.required = false;
                    r.setCustomValidity('');
                });
                if (!picked) {
                    var visiblePanel = document.querySelector('.adm-tier-panel:not([hidden])');
                    var firstRadio = visiblePanel ? visiblePanel.querySelector('input[name="roomType"]') : null;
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
                var subtotal = roomFee + careFee;
                var vatFee = Math.round(subtotal * 0.1);
                document.getElementById('fee-service-count').textContent = count + ' dịch vụ';
                document.getElementById('fee-room').textContent = fmt.format(roomFee) + ' ₫';
                document.getElementById('fee-care').textContent = fmt.format(careFee) + ' ₫';
                document.getElementById('fee-subtotal').textContent = fmt.format(subtotal) + ' ₫';
                document.getElementById('fee-vat').textContent = fmt.format(vatFee) + ' ₫';
                document.getElementById('fee-total').textContent = fmt.format(subtotal + vatFee) + ' ₫';

                var durEl = document.getElementById('fee-duration');
                var months = durationSelect ? parseInt(durationSelect.value, 10) : 0;
                document.getElementById('fee-term-label').textContent = months ? 'Ước tính ' + months + ' kỳ' : 'Ước tính cả hợp đồng';
                document.getElementById('fee-term-total').textContent = months && picked
                    ? fmt.format((subtotal + vatFee) * months) + ' ₫' : '—';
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
                        durationHint.style.display = 'inline-flex';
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

            roomRadios.forEach(function (radio) {
                radio.addEventListener('change', function () {
                    syncRoomRequired();
                    updateFees();
                });
            });
            startsInput.addEventListener('change', updateFees);
            if (durationSelect) { durationSelect.addEventListener('change', updateFees); }
            serviceBoxes.forEach(function (box) { box.addEventListener('change', updateFees); });

            var nameInput = document.getElementById('elderly-name');
            var birthInput = document.getElementById('elderly-birth');
            var addressInput = document.getElementById('elderly-address');
            var relInput = document.getElementById('family-relationship');
            var elderlyCccd = document.getElementById('elderly-cccd');
            var familyCccd = document.getElementById('family-cccd');
            var hasLetterRe = /\p{L}/u;
            var lettersSpacesOnlyRe = /^[\p{L}\s]+$/u;

            function validateNameField(el) {
                if (!el) { return; }
                var val = el.value.trim();
                if (val.length < 2 || !hasLetterRe.test(val) || !lettersSpacesOnlyRe.test(val)) {
                    el.setCustomValidity('Họ và tên chỉ được chứa chữ cái và khoảng trắng (tối thiểu 2 ký tự).');
                } else {
                    el.setCustomValidity('');
                }
            }

            function validateTextField(el, minLen, msg) {
                if (!el) { return; }
                var val = el.value.trim();
                if (!val || val.length < minLen || !hasLetterRe.test(val)) {
                    el.setCustomValidity(msg);
                } else {
                    el.setCustomValidity('');
                }
            }

            function validateDates() {
                if (birthInput) {
                    var b = birthInput.value;
                    var minB = birthInput.getAttribute('min');
                    var maxB = birthInput.getAttribute('max');
                    if (!b) {
                        birthInput.setCustomValidity('Vui lòng chọn ngày sinh người cao tuổi.');
                    } else if ((minB && b < minB) || (maxB && b > maxB)) {
                        birthInput.setCustomValidity('Độ tuổi người cao tuổi phải từ ${minAge} đến ${maxAge} tuổi.');
                    } else {
                        birthInput.setCustomValidity('');
                    }
                }
                if (startsInput) {
                    var s = startsInput.value;
                    var minS = startsInput.getAttribute('min');
                    var maxS = startsInput.getAttribute('max');
                    if (!s) {
                        startsInput.setCustomValidity('Vui lòng chọn ngày bắt đầu lưu trú.');
                    } else if (minS && s < minS) {
                        startsInput.setCustomValidity('Ngày bắt đầu lưu trú phải từ hôm nay trở đi.');
                    } else if (maxS && s > maxS) {
                        startsInput.setCustomValidity('Ngày bắt đầu lưu trú chỉ được đặt trước tối đa ${maxFutureMonths} tháng.');
                    } else {
                        startsInput.setCustomValidity('');
                    }
                }
            }

            function validateCccdPair() {
                if (elderlyCccd) {
                    elderlyCccd.value = elderlyCccd.value.replace(/\D+/g, '').slice(0, 12);
                    elderlyCccd.setCustomValidity(elderlyCccd.value.length === 12 ? '' : 'Số CCCD người cao tuổi phải gồm đúng 12 chữ số.');
                }
                if (!familyCccd) { return; }
                familyCccd.value = familyCccd.value.replace(/\D+/g, '').slice(0, 12);
                if (familyCccd.value.length !== 12) {
                    familyCccd.setCustomValidity('Số CCCD người thân phải gồm đúng 12 chữ số.');
                } else if (elderlyCccd && elderlyCccd.value === familyCccd.value) {
                    familyCccd.setCustomValidity('Số CCCD của người thân và người cao tuổi không được trùng nhau.');
                } else {
                    familyCccd.setCustomValidity('');
                }
            }
            if (nameInput) {
                nameInput.addEventListener('input', function () {
                    validateNameField(nameInput);
                });
            }
            if (addressInput) {
                addressInput.addEventListener('input', function () {
                    validateTextField(addressInput, 5, 'Địa chỉ hiện tại cần rõ ràng (tối thiểu 5 ký tự và có chữ cái).');
                });
            }
            if (relInput) {
                relInput.addEventListener('input', function () {
                    validateTextField(relInput, 2, 'Mối quan hệ với người cao tuổi phải có chữ cái (tối thiểu 2 ký tự).');
                });
            }
            if (birthInput) { birthInput.addEventListener('change', validateDates); }
            if (startsInput) { startsInput.addEventListener('change', validateDates); }
            if (elderlyCccd) { elderlyCccd.addEventListener('input', validateCccdPair); }
            if (familyCccd) { familyCccd.addEventListener('input', validateCccdPair); }
            updateFees();
            syncRoomRequired();

            var MAX_PDF_BYTES = 5 * 1024 * 1024;
            var ALLOWED_MIMES = {'application/pdf': true, 'image/jpeg': true, 'image/png': true, 'image/webp': true};
            var ALLOWED_EXT_RE = /\.(?:pdf|jpe?g|png|webp)$/i;
            function validateFileInput(input, showPopup) {
                var file = input.files && input.files[0];
                var meta = input.parentElement ? input.parentElement.querySelector('[data-file-meta]') : null;
                if (!file) {
                    input.setCustomValidity('');
                    if (meta) { meta.textContent = 'Chưa chọn tệp.'; meta.className = 'adm-file-meta'; }
                    return false;
                }
                var typeOk = (file.type && ALLOWED_MIMES[file.type]) || ALLOWED_EXT_RE.test(file.name || '');
                if (!typeOk) {
                    input.setCustomValidity('Định dạng không hỗ trợ. Chỉ nhận PDF hoặc ảnh JPG, PNG, WEBP.');
                    if (showPopup) { input.reportValidity(); }
                    if (meta) { meta.textContent = file.name + ' — chỉ nhận PDF hoặc ảnh JPG, PNG, WEBP!'; meta.className = 'adm-file-meta is-bad'; }
                    return false;
                }
                if (file.size <= 0) {
                    input.setCustomValidity('Tệp rỗng (0 byte). Vui lòng chọn tệp hợp lệ.');
                    if (showPopup) { input.reportValidity(); }
                    if (meta) { meta.textContent = file.name + ' — tệp rỗng!'; meta.className = 'adm-file-meta is-bad'; }
                    return false;
                }
                var mb = (file.size / (1024 * 1024)).toFixed(2);
                if (file.size > MAX_PDF_BYTES) {
                    input.setCustomValidity('Tệp vượt quá giới hạn 5 MB (' + mb + ' MB). Vui lòng chọn tệp nhỏ hơn 5 MB.');
                    if (showPopup) { input.reportValidity(); }
                    if (meta) { meta.textContent = file.name + ' (' + mb + ' MB) — vượt giới hạn 5 MB!'; meta.className = 'adm-file-meta is-bad'; }
                    return false;
                }
                input.setCustomValidity('');
                if (meta) { meta.textContent = 'Đã chọn: ' + file.name + ' (' + mb + ' MB)'; meta.className = 'adm-file-meta is-ok'; }
                return true;
            }
            document.querySelectorAll('input[type="file"]').forEach(function (input) {
                input.addEventListener('change', function () {
                    validateFileInput(input, true);
                });
            });
            var mainForm = document.querySelector('form.workflow-form');
            if (mainForm) {
                mainForm.addEventListener('submit', function (ev) {
                    validateNameField(nameInput);
                    validateTextField(addressInput, 5, 'Địa chỉ hiện tại cần rõ ràng (tối thiểu 5 ký tự và có chữ cái).');
                    validateTextField(relInput, 2, 'Mối quan hệ với người cao tuổi phải có chữ cái (tối thiểu 2 ký tự).');
                    validateCccdPair();
                    validateDates();
                    syncRoomRequired();
                    document.querySelectorAll('input[type="file"]').forEach(function (inp) {
                        if (inp.files && inp.files.length) { validateFileInput(inp, false); }
                    });
                    if (!selectedRoomInput()) {
                        var visiblePanel = document.querySelector('.adm-tier-panel:not([hidden])');
                        var firstRadio = visiblePanel ? visiblePanel.querySelector('input[name="roomType"]') : roomRadios[0];
                        if (firstRadio) { firstRadio.setCustomValidity('Vui lòng chọn một loại phòng lưu trú.'); }
                    }
                    if (!mainForm.checkValidity()) {
                        ev.preventDefault();
                        mainForm.reportValidity();
                    }
                });
            }

            const medical = document.getElementById('medical-file-1');
            const retry = document.getElementById('btn-extract-1');
            const panel = document.getElementById('ocr-preview');
            const status = document.getElementById('extract-status-1');
            const fields = document.getElementById('ocr-fields');
            const vitals = document.getElementById('vitals-preview-1');
            const apply = document.getElementById('ocr-apply');
            const original = document.getElementById('ocr-original');
            const labels = {name: 'Họ tên', elderlyCccd: 'CCCD', birth: 'Ngày sinh', gender: 'Giới tính',
                address: 'Địa chỉ', history: 'Tiền sử bệnh', allergies: 'Dị ứng', care: 'Nhu cầu chăm sóc'};
            const autoFilled = new Map();
            let activeScan, sourceUrl, suggestions = [];
            for (const name of Object.keys(labels)) {
                const field = medical.form.elements.namedItem(name);
                field.addEventListener('input', () => {
                    field.dataset.edited = 'yes';
                    autoFilled.delete(field);
                });
            }

            function resetScan() {
                if (activeScan) activeScan.abort();
                if (sourceUrl) URL.revokeObjectURL(sourceUrl);
                sourceUrl = null;
                original.removeAttribute('href');
                original.hidden = true;
                suggestions = [];
                delete apply.dataset.citizenId;
                fields.replaceChildren();
                apply.hidden = vitals.hidden = panel.hidden = true;
                vitals.textContent = status.textContent = '';
                fields.hidden = true;
                retry.disabled = false;
            }

            async function scan() {
                resetScan();
                const file = medical.files[0];
                const allowedTypes = ['application/pdf', 'image/png', 'image/jpeg', 'image/webp'];
                const allowedExt = /\.(?:pdf|jpe?g|png|webp)$/i;
                const valid = file && file.size > 0 && file.size <= MAX_PDF_BYTES
                    && ((file.type && allowedTypes.includes(file.type)) || allowedExt.test(file.name || ''));
                retry.style.display = valid ? 'inline-flex' : 'none';
                if (!valid) return;
                const controller = new AbortController();
                activeScan = controller;
                panel.hidden = false;
                status.textContent = 'Đang đọc bệnh án…';
                retry.disabled = true;
                if (['application/pdf', 'image/png', 'image/jpeg', 'image/webp'].includes(file.type)) {
                    sourceUrl = URL.createObjectURL(file);
                    original.href = sourceUrl;
                    original.hidden = false;
                }
                const form = new FormData();
                form.append('csrf', document.getElementById('adm-csrf').value);
                form.append('file', file);
                try {
                    const response = await fetch('${pageContext.request.contextPath}/admissions/extract-medical', {
                        method: 'POST', body: form, credentials: 'same-origin', signal: controller.signal
                    });
                    const result = await response.json();
                    if (controller.signal.aborted || medical.files[0] !== file) return;
                    if (!response.ok || !result.success) {
                        status.textContent = result.error || 'Không đọc được bệnh án. Bạn có thể nhập thủ công.';
                        return;
                    }
                    const profile = result.data || {};
                    const data = {...profile, name: profile.fullName, elderlyCccd: profile.citizenId, birth: profile.dateOfBirth};
                    status.textContent = data.notice || 'Kiểm tra thông tin trước khi điền.';
                    apply.dataset.citizenId = data.elderlyCccd || '';
                    const cccd = medical.form.elements.namedItem('elderlyCccd').value;
                    const otherPerson = cccd && data.elderlyCccd && cccd !== data.elderlyCccd;
                    if (otherPerson) {
                        status.textContent = 'CCCD trên bệnh án khác với CCCD đã nhập. Kiểm tra tệp hoặc sửa CCCD rồi quét lại.';
                    }
                    for (const [name, label] of Object.entries(labels)) {
                        if (!data[name]) continue;
                        const field = medical.form.elements.namedItem(name);
                        const dt = document.createElement('dt');
                        const dd = document.createElement('dd');
                        dt.textContent = label;
                        dd.textContent = name === 'birth' ? data[name].split('-').reverse().join('/') : data[name];
                        fields.append(dt, dd);
                        if (!otherPerson && !field.value && !field.dataset.edited) suggestions.push([field, data[name]]);
                    }
                    fields.hidden = fields.childElementCount === 0;
                    apply.hidden = suggestions.length === 0;
                    if (data.vitalsSummary) {
                        vitals.textContent = 'Chỉ số tham khảo · ' + data.vitalsSummary +
                            '. Nhân viên y tế sẽ kiểm tra bản gốc trước khi ghi nhận chỉ số.';
                        vitals.hidden = false;
                    }
                } catch (e) {
                    if (!controller.signal.aborted) status.textContent = 'Chưa thể quét tệp. Hãy thử lại hoặc nhập thủ công.';
                } finally {
                    if (!controller.signal.aborted) retry.disabled = false;
                }
            }

            apply.addEventListener('click', () => {
                const cccd = medical.form.elements.namedItem('elderlyCccd');
                if (cccd.value && apply.dataset.citizenId && cccd.value !== apply.dataset.citizenId) {
                    status.textContent = 'CCCD không khớp. Kiểm tra bệnh án trước khi quét lại.';
                    apply.hidden = true;
                    return;
                }
                let count = 0;
                for (const [field, value] of suggestions) {
                    if (field.value || field.dataset.edited) continue;
                    field.value = value;
                    if (field.value) {
                        autoFilled.set(field, field.value);
                        count++;
                    }
                }
                validateCccdPair();
                validateDates();
                validateNameField(nameInput);
                validateTextField(addressInput, 5, 'Địa chỉ hiện tại cần rõ ràng (tối thiểu 5 ký tự và có chữ cái).');
                apply.hidden = true;
                status.textContent = 'Đã điền ' + count + ' ô trống. Vui lòng kiểm tra lại trước khi gửi.';
            });
            retry.addEventListener('click', scan);
            medical.addEventListener('change', () => {
                for (const [field, value] of autoFilled) {
                    if (field.value === value) field.value = '';
                }
                autoFilled.clear();
                validateCccdPair();
                validateDates();
                validateNameField(nameInput);
                validateTextField(addressInput, 5, 'Địa chỉ hiện tại cần rõ ràng (tối thiểu 5 ký tự và có chữ cái).');
                scan();
            });
        })();
    </script>
</body>
</html>
