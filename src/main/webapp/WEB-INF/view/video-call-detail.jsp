<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" session="false" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fmt" uri="jakarta.tags.fmt" %>
<fmt:setLocale value="vi_VN"/>
<c:set var="root" value="${pageContext.request.contextPath}/video-calls"/>
<c:set var="st" value="${call.stage}"/>
<!doctype html>
<html lang="vi">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>Lịch gọi video #${call.id} | ElderCare</title>
    <%@ include file="stylesheet.jspf" %>
</head>
<body>
<header class="site-header">
    <div class="shell header-inner">
        <%@ include file="brand.jspf" %>
        <nav aria-label="Gọi video">
            <a href="${pageContext.request.contextPath}/portal">Khu vực của tôi</a>
            <a href="${root}">Lịch gọi video</a>
        </nav>
        <form method="post" action="${pageContext.request.contextPath}/logout">
            <input type="hidden" name="csrf" value="${csrf}">
            <button class="button button-outline" type="submit">Đăng xuất</button>
        </form>
    </div>
</header>
<main class="shell portal">
    <div class="workflow-toolbar">
        <div>
            <p class="eyebrow">Lịch gọi video #${call.id} · <c:out value="${call.elderly}"/></p>
            <h1><c:out value="${call.stageLabel}"/></h1>
        </div>
        <a class="quiet-link" href="${root}">← Quay lại danh sách</a>
    </div>

    <c:if test="${not empty notice}"><p class="notice" role="status"><c:out value="${notice}"/></p></c:if>
    <c:if test="${not empty error}"><p class="error" role="alert"><c:out value="${error}"/></p></c:if>

    <ol class="vc-steps" aria-label="Tiến trình gọi video">
        <li class="is-done">
            <strong>1. Yêu cầu</strong>Family gửi yêu cầu
        </li>
        <li class="${st == 'WAITING_PROPOSAL' or st == 'WAITING_CONFIRMATION' ? 'is-current' : (not empty call.confirmedAt ? 'is-done' : '')}">
            <strong>2. Đề xuất &amp; Xác nhận</strong>Staff đề xuất · Family chốt
        </li>
        <li class="${st == 'SCHEDULED' ? 'is-current' : (st == 'DEVICE_READY' or st == 'IN_PROGRESS' or st == 'COMPLETED' ? 'is-done' : '')}">
            <strong>3. Lên lịch &amp; Nhắc nhở</strong>Lưu lịch · Gửi nhắc nhở
        </li>
        <li class="${st == 'DEVICE_READY' ? 'is-current' : (st == 'IN_PROGRESS' or st == 'COMPLETED' ? 'is-done' : '')}">
            <strong>4. Chuẩn bị &amp; Đồng ý</strong>Thiết bị · Cư dân xác nhận
        </li>
        <li class="${st == 'IN_PROGRESS' ? 'is-current' : (st == 'COMPLETED' ? 'is-done' : '')}">
            <strong>5. Cuộc gọi &amp; Lịch sử</strong>Kết nối · Lưu lịch sử
        </li>
    </ol>

    <%-- LIVE VIDEO CALL ROOM (IN_PROGRESS) --%>
    <c:if test="${call.status == 'IN_PROGRESS'}">
        <section class="workflow-card workflow-action vc-room" aria-labelledby="room-heading">
            <div class="vc-room-head">
                <div>
                    <span class="workflow-status vc-status-live">● Đang gọi video</span>
                    <h2 id="room-heading" style="margin-top:.45rem">Phòng gọi: <c:out value="${call.sessionCode}"/></h2>
                </div>
                <div class="vc-timer" id="call-timer" data-started="${call.startedEpochMillis}">00:00</div>
            </div>
            <div class="vc-video-stage">
                <div class="vc-video-box" id="video-box">
                    <video id="local-preview" autoplay muted playsinline></video>
                    <div class="vc-video-placeholder" id="video-status">
                        <p><strong>Kết nối giữa <c:out value="${call.family}"/> và cư dân <c:out value="${call.elderly}"/></strong></p>
                        <p style="margin-top:.4rem;font-size:.9rem;opacity:.85">Bật camera cục bộ để kiểm tra thiết bị hoặc mở phòng video trực tuyến theo mã phòng riêng.</p>
                    </div>
                </div>
                <div class="workflow-action" style="margin-top:0">
                    <p><strong>Người tham gia</strong><br>
                        Người thân: <c:out value="${call.family}"/><br>
                        Cư dân: <c:out value="${call.elderly}"/><br>
                        Nhân viên hỗ trợ: <c:out value="${call.staff}" default="—"/>
                    </p>
                    <div class="actions">
                        <button type="button" class="button button-outline" id="toggle-camera">Bật camera / micro</button>
                        <a class="button" href="https://meet.jit.si/ElderCare-<c:out value='${call.sessionCode}'/>" target="_blank" rel="noopener noreferrer">Mở phòng Jitsi Meet ↗</a>
                    </div>
                    <form method="post" class="workflow-action-form" style="padding-top:.75rem;border-top:1px solid var(--line)">
                        <input type="hidden" name="csrf" value="${csrf}">
                        <label>Ghi chú sau cuộc gọi (tùy chọn)
                            <textarea name="note" maxlength="1000" placeholder="Ví dụ: Cư dân vui vẻ, tinh thần tốt, tín hiệu ổn định."></textarea>
                        </label>
                        <button class="button button-danger" name="action" value="complete" type="submit">Kết thúc cuộc gọi &amp; lưu lịch sử</button>
                    </form>
                </div>
            </div>
        </section>
    </c:if>

    <%-- ELDERLY CONSENT DECISION (DEVICE_READY) --%>
    <c:if test="${st == 'DEVICE_READY'}">
        <c:choose>
            <c:when test="${role == 'ELDERLY' or role == 'STAFF'}">
                <section class="workflow-card workflow-action vc-room">
                    <h2>Xác nhận tham gia cuộc gọi video</h2>
                    <p>
                        Thiết bị đã được chuẩn bị sẵn sàng (mã phòng <strong><c:out value="${call.sessionCode}"/></strong>) cho cuộc gọi giữa cư dân
                        <strong><c:out value="${call.elderly}"/></strong> và người thân <strong><c:out value="${call.family}"/></strong>.
                        <c:if test="${role == 'STAFF'}">
                            <br><small>Cư dân có thể tự xác nhận bằng tài khoản riêng hoặc nhân viên hỗ trợ ghi nhận trực tiếp quyết định của cư dân.</small>
                        </c:if>
                    </p>
                    <form method="post" class="workflow-action-form">
                        <input type="hidden" name="csrf" value="${csrf}">
                        <div class="actions">
                            <button class="button" name="action" value="agree" type="submit">Đồng ý tham gia · Bắt đầu gọi video</button>
                        </div>
                    </form>
                    <form method="post" class="workflow-action-form" style="padding-top:.75rem;border-top:1px solid var(--line)">
                        <input type="hidden" name="csrf" value="${csrf}">
                        <label>Nếu cư dân không muốn tham gia lúc này (ghi chú lý do tùy chọn)
                            <input name="reason" maxlength="500" placeholder="Ví dụ: Cư dân đang mệt, muốn nghỉ ngơi">
                        </label>
                        <button class="button button-danger" name="action" value="refuse" type="submit">Không đồng ý · Ghi nhận hủy cuộc gọi</button>
                    </form>
                    <c:if test="${role == 'STAFF'}">
                        <details style="margin-top:.35rem">
                            <summary style="cursor:pointer;font-weight:700">Đánh dấu bỏ lỡ (MISSED)</summary>
                            <form method="post" class="workflow-action-form" style="margin-top:.75rem">
                                <input type="hidden" name="csrf" value="${csrf}">
                                <label>Ghi chú bỏ lỡ (tùy chọn)
                                    <input name="reason" maxlength="500" placeholder="Ví dụ: Quá giờ hẹn nhưng người thân không vào phòng gọi">
                                </label>
                                <button class="button button-outline" name="action" value="miss" type="submit">Đánh dấu bỏ lỡ (MISSED)</button>
                            </form>
                        </details>
                    </c:if>
                </section>
            </c:when>
            <c:otherwise>
                <p class="notice">Nhân viên <strong><c:out value="${call.staff}"/></strong> đã chuẩn bị thiết bị (mã phòng <strong><c:out value="${call.sessionCode}"/></strong>) và đang hỗ trợ cư dân xác nhận tham gia. Vui lòng tải lại trang sau ít phút để vào phòng gọi.</p>
            </c:otherwise>
        </c:choose>
    </c:if>

    <%-- FAMILY CONFIRM / DECLINE PROPOSAL (WAITING_CONFIRMATION) --%>
    <c:if test="${st == 'WAITING_CONFIRMATION' and role == 'FAMILY'}">
        <section class="workflow-card workflow-action">
            <h2>Xác nhận khung giờ gọi video</h2>
            <p>
                Nhân viên <strong><c:out value="${call.staff}"/></strong> đã kiểm tra lịch sinh hoạt và đề xuất gọi video vào lúc
                <strong><fmt:formatDate value="${call.scheduledAt}" pattern="dd/MM/yyyy HH:mm"/></strong>
                (thời lượng <strong>${empty call.duration ? 30 : call.duration} phút</strong>).
            </p>
            <form method="post" class="workflow-action-form">
                <input type="hidden" name="csrf" value="${csrf}">
                <div class="actions">
                    <button class="button" name="action" value="confirm" type="submit">Đồng ý &amp; xác nhận lịch gọi</button>
                </div>
            </form>
            <form method="post" class="workflow-action-form" style="padding-top:.75rem;border-top:1px solid var(--line)">
                <input type="hidden" name="csrf" value="${csrf}">
                <label>Không phù hợp? Nhập khung giờ mong muốn khác để nhân viên đề xuất lại
                    <textarea name="reason" maxlength="1000" required placeholder="Ví dụ: Khung giờ này gia đình bận, nhờ sắp xếp sau 16:00 hoặc sáng mai."><c:out value="${param.reason}"/></textarea>
                </label>
                <button class="button button-outline" name="action" value="decline_schedule" type="submit">Không đồng ý · đề nghị đề xuất giờ khác</button>
            </form>
        </section>
    </c:if>

    <%-- STAFF PREPARE DEVICE & REMINDER (SCHEDULED) --%>
    <c:if test="${st == 'SCHEDULED' and role == 'STAFF'}">
        <section class="workflow-card workflow-action">
            <h2>Chuẩn bị thiết bị &amp; hỗ trợ cư dân</h2>
            <p>
                Lịch gọi đã được gia đình xác nhận vào lúc <strong><fmt:formatDate value="${call.scheduledAt}" pattern="dd/MM/yyyy HH:mm"/></strong>
                (${empty call.duration ? 30 : call.duration} phút) tại <strong><c:out value="${call.location}" default="phòng cư dân"/></strong>.
            </p>
            <form method="post" class="workflow-action-form">
                <input type="hidden" name="csrf" value="${csrf}">
                <label>Ghi chú chuẩn bị thiết bị (tùy chọn)
                    <input name="note" maxlength="500" placeholder="Ví dụ: Đã kiểm tra máy tính bảng, âm thanh và wifi tại phòng cư dân">
                </label>
                <div class="actions">
                    <button class="button" name="action" value="prepare" type="submit">Chuẩn bị thiết bị &amp; hỗ trợ cư dân</button>
                    <button class="button button-outline" name="action" value="remind" type="submit">Gửi lại thông báo nhắc nhở</button>
                </div>
            </form>
            <details style="margin-top:.5rem">
                <summary style="cursor:pointer;font-weight:700">Xử lý ngoại lệ (bỏ lỡ / hủy lịch)</summary>
                <div class="workflow-columns">
                    <form method="post" class="workflow-action-form" style="margin-top:.75rem">
                        <input type="hidden" name="csrf" value="${csrf}">
                        <label>Ghi chú bỏ lỡ (MISSED)
                            <input name="reason" maxlength="500" placeholder="Ví dụ: Quá giờ hẹn nhưng người thân không kết nối">
                        </label>
                        <button class="button button-outline" name="action" value="miss" type="submit">Đánh dấu bỏ lỡ (MISSED)</button>
                    </form>
                    <form method="post" class="workflow-action-form" style="margin-top:.75rem">
                        <input type="hidden" name="csrf" value="${csrf}">
                        <label>Lý do hủy lịch (bắt buộc)
                            <input name="reason" maxlength="500" required placeholder="Ví dụ: Cư dân có lịch khám đột xuất">
                        </label>
                        <button class="button button-danger" name="action" value="cancel" type="submit">Hủy lịch gọi</button>
                    </form>
                </div>
            </details>
        </section>
    </c:if>

    <%-- STAFF CHECK AVAILABILITY & PROPOSE TIME (PENDING) --%>
    <c:if test="${call.status == 'PENDING' and role == 'STAFF'}">
        <section class="workflow-card workflow-action">
            <h2>Kiểm tra lịch cư dân &amp; đề xuất khung giờ</h2>
            <p class="workflow-hint">
                Giờ gọi video cho phép của trung tâm: <strong><c:out value="${videoCallHours}"/></strong>.
                <c:if test="${not empty call.stayEnds}"> Kỳ lưu trú hiện tại đến ngày <strong>${call.stayEnds}</strong>.</c:if>
                Hệ thống tự động chặn khung giờ trùng với công việc chăm sóc, lịch khám, lịch uống thuốc và lịch hẹn khác.
            </p>
            <div class="vc-availability-grid">
                <div class="vc-availability-box">
                    <h3>Công việc chăm sóc sắp tới (14 ngày)</h3>
                    <c:choose>
                        <c:when test="${empty careTasks}"><p class="workflow-hint" style="margin:0">Chưa có công việc chăm sóc dự kiến.</p></c:when>
                        <c:otherwise>
                            <ul>
                                <c:forEach items="${careTasks}" var="task">
                                    <li><strong><fmt:formatDate value="${task.scheduled}" pattern="dd/MM HH:mm"/></strong> · <c:out value="${task.title}"/></li>
                                </c:forEach>
                            </ul>
                        </c:otherwise>
                    </c:choose>
                </div>
                <div class="vc-availability-box">
                    <h3>Lịch khám &amp; lịch dùng thuốc (14 ngày)</h3>
                    <c:choose>
                        <c:when test="${empty exams and empty medications}"><p class="workflow-hint" style="margin:0">Không có lịch khám hoặc lịch dùng thuốc dự kiến.</p></c:when>
                        <c:otherwise>
                            <ul>
                                <c:forEach items="${exams}" var="exam">
                                    <li><strong><fmt:formatDate value="${exam.scheduled}" pattern="dd/MM HH:mm"/></strong> · Khám sức khỏe (<c:out value="${exam.type}"/>)</li>
                                </c:forEach>
                                <c:forEach items="${medications}" var="med">
                                    <li><strong><fmt:formatDate value="${med.scheduled}" pattern="dd/MM HH:mm"/></strong> · Thuốc: <c:out value="${med.medicine}"/></li>
                                </c:forEach>
                            </ul>
                        </c:otherwise>
                    </c:choose>
                </div>
                <div class="vc-availability-box workflow-wide">
                    <h3>Lịch thăm nom / gọi video khác của cư dân</h3>
                    <c:choose>
                        <c:when test="${empty otherAppointments}"><p class="workflow-hint" style="margin:0">Không có lịch hẹn nào khác đang chờ hoặc đã lên lịch.</p></c:when>
                        <c:otherwise>
                            <ul>
                                <c:forEach items="${otherAppointments}" var="appt">
                                    <li>
                                        <strong><fmt:formatDate value="${appt.scheduled}" pattern="dd/MM/yyyy HH:mm"/></strong>
                                        (${appt.duration} phút) · ${appt.type == 'VISIT' ? 'Thăm nom' : 'Gọi video'} #${appt.id} · <c:out value="${appt.status}"/>
                                    </li>
                                </c:forEach>
                            </ul>
                        </c:otherwise>
                    </c:choose>
                </div>
            </div>

            <form method="post" class="workflow-action-form" style="margin-top:.5rem">
                <input type="hidden" name="csrf" value="${csrf}">
                <div class="workflow-fields">
                    <label>Thời điểm đề xuất
                        <input name="scheduledAt" type="datetime-local" min="${nowInput}" value="<c:out value='${empty param.scheduledAt ? call.scheduledInput : param.scheduledAt}'/>" required>
                    </label>
                    <label>Thời lượng (phút)
                        <input name="duration" type="number" min="10" max="120" step="5" value="<c:out value='${empty param.duration ? (empty call.duration ? 30 : call.duration) : param.duration}'/>" required>
                    </label>
                    <label class="workflow-wide">Ghi chú đề xuất gửi người thân (tùy chọn)
                        <textarea name="note" maxlength="1000" placeholder="Ví dụ: Khung giờ này cư dân đã hoàn thành bữa sáng và nghỉ ngơi thoải mái."><c:out value="${param.note}"/></textarea>
                    </label>
                </div>
                <button class="button" name="action" value="propose" type="submit">${empty call.scheduledAt ? 'Gửi đề xuất thời gian gọi' : 'Cập nhật đề xuất thời gian'}</button>
            </form>

            <details style="margin-top:.5rem">
                <summary style="cursor:pointer;font-weight:700">Hủy yêu cầu gọi video</summary>
                <form method="post" class="workflow-action-form" style="margin-top:.75rem">
                    <input type="hidden" name="csrf" value="${csrf}">
                    <label>Lý do hủy (bắt buộc)
                        <input name="reason" maxlength="500" required placeholder="Ví dụ: Cư dân hiện không đủ sức khỏe để gọi video">
                    </label>
                    <button class="button button-danger" name="action" value="cancel" type="submit">Hủy yêu cầu</button>
                </form>
            </details>
        </section>
    </c:if>

    <%-- FAMILY WAITING OR CANCEL OPTION --%>
    <c:if test="${role == 'FAMILY' and (st == 'WAITING_PROPOSAL' or st == 'SCHEDULED')}">
        <section class="workflow-card workflow-action">
            <c:choose>
                <c:when test="${st == 'WAITING_PROPOSAL'}">
                    <p>Yêu cầu đã được gửi tới trung tâm. Nhân viên đang kiểm tra lịch sinh hoạt của cư dân và sẽ sớm đề xuất khung giờ phù hợp.</p>
                </c:when>
                <c:otherwise>
                    <p>Lịch gọi video đã được xác nhận vào lúc <strong><fmt:formatDate value="${call.scheduledAt}" pattern="dd/MM/yyyy HH:mm"/></strong> (${empty call.duration ? 30 : call.duration} phút). Đến giờ hẹn, nhân viên trung tâm sẽ chuẩn bị thiết bị và hỗ trợ cư dân tham gia.</p>
                </c:otherwise>
            </c:choose>
            <details>
                <summary style="cursor:pointer;font-weight:700">Hủy lịch gọi này</summary>
                <form method="post" class="workflow-action-form" style="margin-top:.75rem">
                    <input type="hidden" name="csrf" value="${csrf}">
                    <label>Lý do hủy (tùy chọn)
                        <input name="reason" maxlength="500" placeholder="Ví dụ: Gia đình có việc đột xuất">
                    </label>
                    <button class="button button-danger" name="action" value="cancel" type="submit">Xác nhận hủy lịch gọi</button>
                </form>
            </details>
        </section>
    </c:if>

    <%-- ELDERLY WAITING FOR DEVICE PREP (SCHEDULED) --%>
    <c:if test="${role == 'ELDERLY' and st == 'SCHEDULED'}">
        <section class="workflow-card workflow-action">
            <p>Bạn có lịch gọi video với người thân <strong><c:out value="${call.family}"/></strong> vào lúc <strong><fmt:formatDate value="${call.scheduledAt}" pattern="dd/MM/yyyy HH:mm"/></strong> (${empty call.duration ? 30 : call.duration} phút). Khi đến giờ, nhân viên trung tâm sẽ mang thiết bị đến hỗ trợ bạn tham gia.</p>
        </section>
    </c:if>

    <%-- DETAILS & CALL HISTORY --%>
    <div class="workflow-columns">
        <section class="workflow-card">
            <h2>Thông tin lịch gọi video</h2>
            <dl class="workflow-facts">
                <dt>Trạng thái</dt>
                <dd><span class="workflow-status ${call.status == 'IN_PROGRESS' ? 'vc-status-live' : (call.status == 'CANCELLED' or call.status == 'MISSED') ? 'vc-status-danger' : ''}"><c:out value="${call.statusLabel}"/> (<c:out value="${call.status}"/>)</span></dd>
                <dt>Cư dân</dt><dd><c:out value="${call.elderly}"/></dd>
                <dt>Phòng / giường</dt><dd><c:out value="${call.location}" default="—"/></dd>
                <dt>Người thân</dt><dd><c:out value="${call.family}"/> (<c:out value="${call.relationship}"/>)<c:if test="${not empty call.familyPhone}"> · <c:out value="${call.familyPhone}"/></c:if></dd>
                <dt>Nhân viên phụ trách</dt><dd><c:out value="${call.staff}" default="Chưa phân công"/></dd>
                <dt>Mục đích</dt><dd><c:out value="${call.purpose}" default="—"/></dd>
            </dl>
        </section>

        <section class="workflow-card">
            <h2>Lịch sử &amp; mốc thời gian</h2>
            <dl class="workflow-facts">
                <dt>Gửi yêu cầu</dt><dd><fmt:formatDate value="${call.requestedAt}" pattern="dd/MM/yyyy HH:mm"/></dd>
                <dt>Khung giờ gọi</dt>
                <dd>
                    <c:choose>
                        <c:when test="${not empty call.scheduledAt}"><fmt:formatDate value="${call.scheduledAt}" pattern="dd/MM/yyyy HH:mm"/> (${empty call.duration ? 30 : call.duration} phút)</c:when>
                        <c:otherwise>Chưa xác định</c:otherwise>
                    </c:choose>
                </dd>
                <dt>Gia đình xác nhận</dt>
                <dd>
                    <c:choose>
                        <c:when test="${not empty call.confirmedAt}"><fmt:formatDate value="${call.confirmedAt}" pattern="dd/MM/yyyy HH:mm"/></c:when>
                        <c:otherwise>Chưa xác nhận</c:otherwise>
                    </c:choose>
                </dd>
                <dt>Ý kiến cư dân</dt>
                <dd><c:out value="${call.elderlyConsentLabel}"/></dd>
                <dt>Mã phòng gọi</dt><dd><c:out value="${call.sessionCode}" default="—"/></dd>
                <dt>Bắt đầu thực tế</dt>
                <dd>
                    <c:choose>
                        <c:when test="${not empty call.startedAt}"><fmt:formatDate value="${call.startedAt}" pattern="dd/MM/yyyy HH:mm:ss"/></c:when>
                        <c:otherwise>—</c:otherwise>
                    </c:choose>
                </dd>
                <dt>Kết thúc thực tế</dt>
                <dd>
                    <c:choose>
                        <c:when test="${not empty call.endedAt}"><fmt:formatDate value="${call.endedAt}" pattern="dd/MM/yyyy HH:mm:ss"/><c:if test="${not empty call.actualDurationText}"> (<c:out value="${call.actualDurationText}"/>)</c:if></c:when>
                        <c:otherwise>—</c:otherwise>
                    </c:choose>
                </dd>
            </dl>
        </section>
    </div>

    <c:if test="${not empty call.reviewNote}">
        <section class="workflow-card workflow-action">
            <h2>Nhật ký trao đổi &amp; xử lý</h2>
            <p class="workflow-terms"><c:out value="${call.reviewNote}"/></p>
        </section>
    </c:if>
</main>

<c:if test="${call.status == 'IN_PROGRESS'}">
<script>
(function () {
    var timerEl = document.getElementById('call-timer');
    if (timerEl && timerEl.dataset.started) {
        var started = Number(timerEl.dataset.started);
        function tick() {
            var secs = Math.max(0, Math.floor((Date.now() - started) / 1000));
            var mins = String(Math.floor(secs / 60)).padStart(2, '0');
            var rem = String(secs % 60).padStart(2, '0');
            timerEl.textContent = mins + ':' + rem;
        }
        tick();
        setInterval(tick, 1000);
    }

    var toggleBtn = document.getElementById('toggle-camera');
    var videoEl = document.getElementById('local-preview');
    var boxEl = document.getElementById('video-box');
    var statusEl = document.getElementById('video-status');
    var activeStream = null;

    if (toggleBtn && videoEl && boxEl) {
        toggleBtn.addEventListener('click', function () {
            if (activeStream) {
                activeStream.getTracks().forEach(function (t) { t.stop(); });
                activeStream = null;
                videoEl.srcObject = null;
                boxEl.classList.remove('has-stream');
                toggleBtn.textContent = 'Bật camera / micro';
                return;
            }
            if (!navigator.mediaDevices || !navigator.mediaDevices.getUserMedia) {
                statusEl.textContent = 'Trình duyệt hiện không hỗ trợ camera/micro cục bộ. Bạn vẫn có thể mở phòng Jitsi Meet.';
                return;
            }
            navigator.mediaDevices.getUserMedia({ video: true, audio: true })
                .then(function (stream) {
                    activeStream = stream;
                    videoEl.srcObject = stream;
                    boxEl.classList.add('has-stream');
                    toggleBtn.textContent = 'Tắt camera / micro';
                })
                .catch(function () {
                    statusEl.textContent = 'Không thể truy cập camera hoặc micro (chưa cấp quyền hoặc chưa kết nối thiết bị).';
                });
        });
    }
})();
</script>
</c:if>
</body>
</html>
