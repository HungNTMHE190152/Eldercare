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
                <p class="eyebrow">Dành cho người thân · Bước 1 / 6</p>
                <h1>Đăng ký lưu trú mới</h1>
                <p class="adm-page-sub">Điền thông tin người cao tuổi, tải giấy tờ xác minh PDF và chọn loại phòng phù hợp. Hệ thống tự ước tính chi phí hàng tháng bên phải.</p>
            </div>
            <div class="adm-head-actions">
                <a class="button button-outline" href="${pageContext.request.contextPath}/admissions">← Danh sách hồ sơ</a>
            </div>
        </section>

        <c:if test="${not empty error}">
            <p class="adm-callout adm-callout--error" role="alert"><strong>Không thể gửi hồ sơ</strong><c:out value="${error}"/></p>
        </c:if>

        <form class="workflow-form" method="post" enctype="multipart/form-data">
            <input type="hidden" name="csrf" value="${csrf}">
            <div class="adm-workspace">
                <div class="adm-stack">
                    <fieldset class="workflow-card adm-form-card">
                        <div class="adm-card-head">
                            <legend><span class="adm-step-num">01</span> Thông tin người cao tuổi</legend>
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
                            <label class="workflow-wide">Địa chỉ hiện tại<input name="address" maxlength="500" placeholder="Số nhà, đường, quận/huyện, tỉnh/thành" value="<c:out value='${param.address}'/>" required></label>
                            <label>Tiền sử bệnh <small>(không bắt buộc)</small><textarea name="history" maxlength="4000" placeholder="Tăng huyết áp, tiểu đường, xương khớp..."><c:out value="${param.history}"/></textarea></label>
                            <label>Dị ứng thuốc / thực phẩm <small>(không bắt buộc)</small><textarea name="allergies" maxlength="2000" placeholder="Ghi rõ loại dị ứng nếu có"><c:out value="${param.allergies}"/></textarea></label>
                        </div>
                    </fieldset>

                    <fieldset class="workflow-card adm-form-card">
                        <div class="adm-card-head">
                            <legend><span class="adm-step-num">02</span> Đại diện gia đình &amp; Hồ sơ PDF</legend>
                        </div>
                        <div class="workflow-fields">
                            <label>Số CCCD người thân <small>(12 chữ số)</small><input id="family-cccd" name="familyCccd" inputmode="numeric" pattern="[0-9]{12}" maxlength="12" placeholder="Ví dụ: 001182067890" value="<c:out value='${empty param.familyCccd ? defaultFamilyCccd : param.familyCccd}'/>" required></label>
                            <label>Mối quan hệ với người cao tuổi<input name="relationship" maxlength="50" placeholder="Ví dụ: Con ruột, Con dâu, Cháu nội" value="<c:out value='${param.relationship}'/>" required></label>
                            <label class="workflow-wide">Căn cứ đại diện <small>(không bắt buộc)</small><input name="authority" maxlength="255" placeholder="Ví dụ: CCCD &amp; Giấy khai sinh / Sổ hộ khẩu" value="<c:out value='${param.authority}'/>"></label>
                            <label class="adm-file-box">
                                <span>Giấy tờ xác minh quan hệ <small>(bắt buộc · PDF ≤ 5 MB)</small></span>
                                <input type="file" name="proof" accept="application/pdf,.pdf" required>
                                <span class="adm-file-meta" data-file-meta>Chọn 1 tệp PDF (gộp nhiều ảnh thành 1 file PDF nếu cần).</span>
                            </label>
                            <label class="adm-file-box">
                                <span>Hồ sơ y tế / bệnh án <small>(không bắt buộc · PDF ≤ 5 MB)</small></span>
                                <input type="file" name="medical" accept="application/pdf,.pdf">
                                <span class="adm-file-meta" data-file-meta>Tải đơn thuốc hoặc kết quả khám gần nhất nếu có.</span>
                            </label>
                        </div>
                    </fieldset>

                    <fieldset class="workflow-card adm-form-card">
                        <div class="adm-card-head">
                            <legend><span class="adm-step-num">03</span> Nhu cầu lưu trú &amp; Dịch vụ kèm theo</legend>
                        </div>
                        <div class="workflow-fields">
                            <label>Ngày dự kiến tiếp nhận<input type="date" id="admission-starts" name="starts" min="${today}" value="<c:out value='${empty param.starts ? today : param.starts}'/>" required></label>
                            <label>Ngày dự kiến kết thúc<input type="date" id="admission-ends" name="ends" min="${today}" value="<c:out value='${param.ends}'/>" required></label>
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
                                                           data-total="${room.totalBeds}" data-tier="${tier.key}"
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
                            <c:if test="${not empty companionCandidates}">
                                <label class="workflow-wide">Đề xuất ở chung phòng với người thân <small>(tùy chọn — ví dụ 2 ông bà ở chung 1 phòng)</small>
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
                            <div><span>Thời gian dự kiến</span><strong id="fee-duration">Chưa chọn đủ ngày</strong></div>
                            <div><span>Dịch vụ đã chọn</span><strong id="fee-service-count">0 dịch vụ</strong></div>
                            <div><span>Phí phòng dự kiến</span><strong id="fee-room">0 ₫</strong></div>
                            <div><span>Phí dịch vụ kèm theo</span><strong id="fee-care">0 ₫</strong></div>
                            <div><span>Tạm tính (chưa VAT)</span><strong id="fee-subtotal">0 ₫</strong></div>
                            <div><span>Thuế VAT (10%)</span><strong id="fee-vat">0 ₫</strong></div>
                            <div><span>Tổng ước tính / tháng</span><strong id="fee-total">0 ₫</strong></div>
                        </div>
                        <p class="workflow-hint" style="margin-top:.85rem;">Sau khi gửi, Nhân viên tiếp nhận sẽ xác minh giấy tờ trước khi chuyển Quản lý duyệt yêu cầu lưu trú.</p>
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
            var endsInput = document.getElementById('admission-ends');
            var serviceBoxes = document.querySelectorAll('input[name="service"]');
            var fmt = new Intl.NumberFormat('vi-VN');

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
                var subtotal = roomFee + careFee;
                var vatFee = Math.round(subtotal * 0.1);
                document.getElementById('fee-service-count').textContent = count + ' dịch vụ';
                document.getElementById('fee-room').textContent = fmt.format(roomFee) + ' ₫';
                document.getElementById('fee-care').textContent = fmt.format(careFee) + ' ₫';
                document.getElementById('fee-subtotal').textContent = fmt.format(subtotal) + ' ₫';
                document.getElementById('fee-vat').textContent = fmt.format(vatFee) + ' ₫';
                document.getElementById('fee-total').textContent = fmt.format(subtotal + vatFee) + ' ₫';

                var durEl = document.getElementById('fee-duration');
                if (startsInput.value && endsInput.value) {
                    var diff = Math.round((new Date(endsInput.value) - new Date(startsInput.value)) / 86400000);
                    durEl.textContent = diff > 0 ? diff + ' ngày' : 'Ngày kết thúc phải sau ngày bắt đầu';
                } else {
                    durEl.textContent = 'Chưa chọn đủ ngày';
                }
            }

            roomRadios.forEach(function (radio) { radio.addEventListener('change', updateFees); });
            startsInput.addEventListener('change', updateFees);
            endsInput.addEventListener('change', updateFees);
            serviceBoxes.forEach(function (box) { box.addEventListener('change', updateFees); });
            updateFees();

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
            }
            if (elderlyCccd && familyCccd) {
                elderlyCccd.addEventListener('input', validateCccdPair);
                familyCccd.addEventListener('input', validateCccdPair);
            }

            var MAX_PDF_BYTES = 5 * 1024 * 1024;
            document.querySelectorAll('input[type="file"]').forEach(function (input) {
                input.addEventListener('change', function () {
                    var file = input.files && input.files[0];
                    var meta = input.parentElement ? input.parentElement.querySelector('[data-file-meta]') : null;
                    if (!file) {
                        input.setCustomValidity('');
                        if (meta) { meta.textContent = 'Chưa chọn tệp PDF.'; meta.className = 'adm-file-meta'; }
                        return;
                    }
                    var mb = (file.size / (1024 * 1024)).toFixed(2);
                    if (file.size > MAX_PDF_BYTES) {
                        input.setCustomValidity('Tệp PDF vượt quá giới hạn 5 MB (' + mb + ' MB). Vui lòng chọn tệp nhỏ hơn 5 MB.');
                        input.reportValidity();
                        if (meta) { meta.textContent = file.name + ' (' + mb + ' MB) — vượt giới hạn 5 MB!'; meta.className = 'adm-file-meta is-bad'; }
                    } else {
                        input.setCustomValidity('');
                        if (meta) { meta.textContent = 'Đã chọn: ' + file.name + ' (' + mb + ' MB)'; meta.className = 'adm-file-meta is-ok'; }
                    }
                });
            });
        })();
    </script>
</body>
</html>
