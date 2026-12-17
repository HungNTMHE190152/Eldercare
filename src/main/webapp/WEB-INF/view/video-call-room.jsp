<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" session="false" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fmt" uri="jakarta.tags.fmt" %>
<fmt:setLocale value="vi_VN"/>
<c:set var="root" value="${pageContext.request.contextPath}/video-calls"/>
<!doctype html>
<html lang="vi">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>Phòng gọi video #${call.id} | ElderCare</title>
    <%@ include file="stylesheet.jspf" %>
</head>
<body>
<%@ include file="video-call-header.jspf" %>
<main class="shell portal">
    <div class="workflow-toolbar">
        <div>
            <p class="eyebrow">Phòng gọi video trực tuyến · Jitsi Meet External API</p>
            <h1>Phòng #<c:out value="${call.id}"/> · <c:out value="${call.elderly}"/> &amp; <c:out value="${call.family}"/></h1>
        </div>
        <a class="quiet-link" href="${root}/${call.id}">← Chi tiết lịch gọi</a>
    </div>

    <c:if test="${not empty notice}"><p class="notice" role="status"><c:out value="${notice}"/></p></c:if>
    <c:if test="${not empty error}"><p class="error" role="alert"><c:out value="${error}"/></p></c:if>

    <c:choose>
        <c:when test="${call.status == 'IN_PROGRESS'}">
            <section class="workflow-card workflow-action vc-room" aria-labelledby="room-heading">
                <div class="vc-room-head">
                    <div>
                        <span class="workflow-status vc-status-live" id="jitsi-connection-badge">● Đang kết nối Jitsi Meet</span>
                        <h2 id="room-heading" style="margin-top:.45rem">
                            Mã phòng: <c:out value="${call.sessionCode}"/>
                            <small style="font-weight:400;color:var(--muted)"> · Host: <c:out value="${jitsiDomain}"/></small>
                        </h2>
                    </div>
                    <div class="vc-room-metrics">
                        <span class="workflow-status" id="jitsi-participants">1 người trong phòng</span>
                        <div class="vc-timer" id="call-timer" data-started="${call.startedEpochMillis}">00:00</div>
                    </div>
                </div>

                <%-- Embedded Jitsi Meet IFrame External API Mount Point --%>
                <div class="vc-jitsi-frame" id="jitsi-container"
                     data-domain="<c:out value='${jitsiDomain}'/>"
                     data-room="<c:out value='${jitsiRoomName}'/>"
                     data-display-name="<c:out value='${displayName}'/>">
                    <div class="vc-jitsi-fallback" id="jitsi-fallback">
                        <p><strong>Đang tải phòng gọi video Jitsi Meet…</strong></p>
                        <p>Nếu mạng nội bộ chặn nhúng IFrame hoặc yêu cầu xác thực phòng trên máy chủ công khai, bạn có thể mở trực tiếp ở tab mới hoặc dùng kiểm tra camera cục bộ bên dưới.</p>
                    </div>
                </div>

                <div class="workflow-columns" style="margin-top:.4rem">
                    <div class="workflow-card" style="background:var(--white)">
                        <h3>Thông tin phiên gọi &amp; Tùy chọn dự phòng</h3>
                        <dl class="workflow-facts">
                            <dt>Người thân</dt><dd><c:out value="${call.family}"/></dd>
                            <dt>Cư dân</dt><dd><c:out value="${call.elderly}"/></dd>
                            <dt>Nhân viên hỗ trợ</dt>
                            <dd>
                                <c:choose>
                                    <c:when test="${call.directCallback}">Không cần (Gọi trực tiếp)</c:when>
                                    <c:otherwise><c:out value="${call.staff}" default="—"/></c:otherwise>
                                </c:choose>
                            </dd>
                            <dt>Tên phòng Jitsi</dt><dd><code><c:out value="${jitsiRoomName}"/></code></dd>
                            <dt>Bắt đầu lúc</dt><dd><fmt:formatDate value="${call.startedAt}" pattern="dd/MM/yyyy HH:mm:ss"/></dd>
                        </dl>
                        <div class="actions" style="margin-top:1rem">
                            <a class="button" href="https://<c:out value='${jitsiDomain}'/>/<c:out value='${jitsiRoomName}'/>" target="_blank" rel="noopener noreferrer">Mở Jitsi Meet tab mới ↗</a>
                            <button type="button" class="button button-outline" id="toggle-camera">Kiểm tra camera / micro</button>
                        </div>
                        <div class="vc-video-box" id="video-box" style="margin-top:.85rem;min-height:9rem">
                            <video id="local-preview" autoplay muted playsinline></video>
                            <div class="vc-video-placeholder" id="video-status">
                                <small>Khung xem trước camera cục bộ (dùng kiểm tra nhanh thiết bị).</small>
                            </div>
                        </div>
                    </div>

                    <div class="workflow-card" style="background:var(--white)">
                        <h3>Kết thúc cuộc gọi &amp; Lưu lịch sử</h3>
                        <p class="workflow-hint" style="margin-top:.35rem">
                            Sau khi trò chuyện xong (hoặc rời phòng Jitsi Meet), bấm nút bên dưới để cập nhật trạng thái <code>COMPLETED</code>, ghi nhận thời lượng thực tế và lưu vào màn hình Lịch sử cuộc gọi.
                        </p>
                        <form method="post" action="${root}/${call.id}/room" class="workflow-action-form" style="margin-top:.85rem">
                            <input type="hidden" name="csrf" value="${csrf}">
                            <label>Ghi chú sau cuộc gọi (tùy chọn)
                                <textarea name="note" rows="5" maxlength="1000" placeholder="Ví dụ: Cư dân trò chuyện vui vẻ cùng gia đình, hình ảnh và âm thanh ổn định."></textarea>
                            </label>
                            <button class="button button-danger" name="action" value="complete" type="submit">Kết thúc cuộc gọi &amp; lưu lịch sử</button>
                        </form>
                    </div>
                </div>
            </section>
        </c:when>
        <c:otherwise>
            <section class="workflow-card workflow-action">
                <h2>Phòng gọi hiện không hoạt động</h2>
                <p>
                    Lịch gọi #${call.id} hiện đang ở trạng thái <strong><c:out value="${call.stageLabel}"/> (<c:out value="${call.status}"/>)</strong>.
                    Phòng Jitsi Meet chỉ mở khi nhân viên đã chuẩn bị thiết bị và cư dân xác nhận đồng ý tham gia.
                </p>
                <div class="actions">
                    <c:if test="${call.canDirectCallback and (role == 'FAMILY' or role == 'ELDERLY')}">
                        <form method="post" action="${root}/${call.id}/room" style="display:inline">
                            <input type="hidden" name="csrf" value="${csrf}">
                            <button class="button" name="action" value="recall" type="submit">Gọi lại trực tiếp (không cần nhân viên) →</button>
                        </form>
                    </c:if>
                    <a class="button ${call.canDirectCallback and (role == 'FAMILY' or role == 'ELDERLY') ? 'button-outline' : ''}" href="${root}/${call.id}">Về trang chi tiết lịch gọi</a>
                    <a class="button button-outline" href="${root}/history">Xem lịch sử cuộc gọi</a>
                </div>
            </section>
        </c:otherwise>
    </c:choose>
</main>

<c:if test="${call.status == 'IN_PROGRESS'}">
<script src="https://<c:out value='${jitsiDomain}'/>/external_api.js" async id="jitsi-external-api-script"></script>
<script>
(function () {
    // 1. Live elapsed timer synchronized with StartedAt from database.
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

    // 2. Embed Jitsi Meet via IFrame External API (external_api.js).
    var container = document.getElementById('jitsi-container');
    var fallback = document.getElementById('jitsi-fallback');
    var badge = document.getElementById('jitsi-connection-badge');
    var partBadge = document.getElementById('jitsi-participants');
    var scriptTag = document.getElementById('jitsi-external-api-script');

    function mountJitsi() {
        if (!container || typeof window.JitsiMeetExternalAPI !== 'function') {
            return false;
        }
        if (fallback) {
            fallback.style.display = 'none';
        }
        var domain = container.dataset.domain;
        var roomName = container.dataset.room;
        var displayName = container.dataset.displayName;
        var api = new window.JitsiMeetExternalAPI(domain, {
            roomName: roomName,
            parentNode: container,
            width: '100%',
            height: 520,
            lang: 'vi',
            userInfo: { displayName: displayName },
            configOverwrite: {
                startWithAudioMuted: false,
                startWithVideoMuted: false,
                prejoinPageEnabled: false,
                disableDeepLinking: true
            },
            interfaceConfigOverwrite: {
                SHOW_JITSI_WATERMARK: false,
                TOOLBAR_BUTTONS: [
                    'microphone', 'camera', 'hangup', 'chat', 'tileview', 'fullscreen', 'settings'
                ]
            }
        });
        function updateParticipants() {
            if (partBadge && typeof api.getNumberOfParticipants === 'function') {
                var count = Math.max(1, api.getNumberOfParticipants());
                partBadge.textContent = count + ' người trong phòng';
            }
        }
        api.addEventListener('videoConferenceJoined', function () {
            if (badge) { badge.textContent = '● Đã kết nối Jitsi Meet'; }
            updateParticipants();
        });
        api.addEventListener('participantJoined', updateParticipants);
        api.addEventListener('participantLeft', updateParticipants);
        api.addEventListener('readyToClose', function () {
            if (badge) { badge.textContent = '● Đã rời phòng — hãy bấm Kết thúc để lưu lịch sử'; }
        });
        return true;
    }

    if (!mountJitsi() && scriptTag) {
        scriptTag.addEventListener('load', mountJitsi);
        scriptTag.addEventListener('error', function () {
            if (badge) { badge.textContent = '● Chế độ dự phòng (không tải được external_api.js)'; }
            if (fallback) {
                fallback.innerHTML = '<p><strong>Không thể tải Jitsi External API từ ' + container.dataset.domain
                    + '.</strong></p><p>Bạn vẫn có thể mở phòng trực tiếp bằng nút <em>Mở Jitsi Meet tab mới ↗</em> hoặc kiểm tra camera cục bộ bên dưới.</p>';
            }
        });
    }

    // 3. Optional local camera/microphone quick check.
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
                toggleBtn.textContent = 'Kiểm tra camera / micro';
                return;
            }
            if (!navigator.mediaDevices || !navigator.mediaDevices.getUserMedia) {
                statusEl.textContent = 'Trình duyệt không hỗ trợ truy cập camera/micro cục bộ.';
                return;
            }
            navigator.mediaDevices.getUserMedia({ video: true, audio: true })
                .then(function (stream) {
                    activeStream = stream;
                    videoEl.srcObject = stream;
                    boxEl.classList.add('has-stream');
                    toggleBtn.textContent = 'Tắt camera kiểm tra';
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
