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
<%@ include file="video-call-header.jspf" %>
<main class="shell portal">
    <div class="workflow-toolbar">
        <div>
            <p class="eyebrow">Chi tiết lịch gọi #${call.id} · <c:out value="${call.elderly}"/></p>
            <h1><c:out value="${call.stageLabel}"/></h1>
        </div>
        <a class="quiet-link" href="${root}">← Quay lại danh sách</a>
    </div>

    <c:if test="${not empty notice}"><p class="notice" role="status"><c:out value="${notice}"/></p></c:if>
    <c:if test="${not empty error}"><p class="error" role="alert"><c:out value="${error}"/></p></c:if>

    <c:choose>
        <c:when test="${call.directCallback}">
            <ol class="vc-steps vc-steps-4" aria-label="Tiến trình gọi lại trực tiếp">
                <li class="is-done">
                    <strong>1. Gọi lại trực tiếp</strong>Không cần qua nhân viên
                </li>
                <li class="${st == 'DIRECT_RINGING' ? 'is-current' : (st == 'IN_PROGRESS' or st == 'COMPLETED' ? 'is-done' : '')}">
                    <strong>2. Đổ chuông</strong>Chờ bên kia nghe máy
                </li>
                <li class="${st == 'IN_PROGRESS' ? 'is-current' : (st == 'COMPLETED' ? 'is-done' : '')}">
                    <strong>3. Kết nối Jitsi Meet</strong>Trò chuyện trực tiếp
                </li>
                <li class="${st == 'COMPLETED' ? 'is-done' : ''}">
                    <strong>4. Lưu lịch sử</strong>Ghi nhận kết quả cuộc gọi
                </li>
            </ol>
        </c:when>
        <c:otherwise>
            <ol class="vc-steps vc-steps-4" aria-label="Tiến trình gọi video">
                <li class="is-done">
                    <strong>1. Gia đình hẹn lịch</strong>Chọn giờ &amp; kiểm tra BR55
                </li>
                <li class="${st == 'NEEDS_STAFF' or st == 'SCHEDULED' ? 'is-current' : (st == 'DEVICE_READY' or st == 'IN_PROGRESS' or st == 'COMPLETED' ? 'is-done' : '')}">
                    <strong>2. Nhân viên hỗ trợ</strong>Tự phân công · Đổi người thay
                </li>
                <li class="${st == 'DEVICE_READY' ? 'is-current' : (st == 'IN_PROGRESS' or st == 'COMPLETED' ? 'is-done' : '')}">
                    <strong>3. Thiết bị &amp; Đồng ý</strong>Tạo phòng · Cư dân xác nhận
                </li>
                <li class="${st == 'IN_PROGRESS' ? 'is-current' : (st == 'COMPLETED' ? 'is-done' : '')}">
                    <strong>4. Gọi video &amp; Lịch sử</strong>Jitsi Meet · Lưu kết quả
                </li>
            </ol>
        </c:otherwise>
    </c:choose>

    <%-- DIRECT CALLBACK (ZALO-STYLE): RINGING / INCOMING --%>
    <c:if test="${st == 'DIRECT_RINGING'}">
        <c:choose>
            <c:when test="${(role == 'FAMILY' or role == 'ELDERLY') and account.id == call.directCallerId}">
                <section class="workflow-card workflow-action vc-room" aria-live="polite">
                    <div class="vc-room-head">
                        <div>
                            <span class="workflow-status vc-status-live">● Đang đổ chuông · Gọi lại trực tiếp</span>
                            <h2 style="margin-top:.45rem">Đang gọi cho <c:out value="${role == 'FAMILY' ? call.elderly : call.family}"/>…</h2>
                        </div>
                        <form method="post" action="${root}/${call.id}">
                            <input type="hidden" name="csrf" value="${csrf}">
                            <button class="button button-danger" name="action" value="cancel" type="submit">Hủy cuộc gọi lại</button>
                        </form>
                    </div>
                    <p>
                        Cuộc gọi lại trực tiếp giữa người thân và cư dân (không cần thông qua nhân viên chăm sóc).
                        Mã phòng Jitsi Meet đã sẵn sàng: <strong><code><c:out value="${call.sessionCode}"/></code></strong>.
                        Trang này sẽ tự động kiểm tra mỗi 3 giây và chuyển thẳng vào phòng gọi ngay khi
                        <strong><c:out value="${role == 'FAMILY' ? call.elderly : call.family}"/></strong> bấm <em>Nghe máy</em>.
                    </p>
                </section>
            </c:when>
            <c:when test="${(role == 'FAMILY' or role == 'ELDERLY') and account.id != call.directCallerId}">
                <section class="workflow-card workflow-action vc-room" aria-live="polite">
                    <span class="workflow-status vc-status-live">● Cuộc gọi lại trực tiếp đến</span>
                    <h2 style="margin-top:.45rem"><c:out value="${call.directCallerName}"/> đang gọi video trực tiếp cho bạn</h2>
                    <p>
                        Cuộc gọi trực tiếp giữa <strong><c:out value="${call.family}"/></strong> và cư dân
                        <strong><c:out value="${call.elderly}"/></strong> — không cần nhân viên chăm sóc chuẩn bị thiết bị.
                        Mã phòng Jitsi Meet: <strong><code><c:out value="${call.sessionCode}"/></code></strong>.
                    </p>
                    <form method="post" action="${root}/${call.id}" class="workflow-action-form">
                        <input type="hidden" name="csrf" value="${csrf}">
                        <div class="actions">
                            <button class="button" name="action" value="answer_direct" type="submit">Nghe máy · Vào phòng Jitsi Meet →</button>
                        </div>
                    </form>
                    <form method="post" action="${root}/${call.id}" class="workflow-action-form" style="padding-top:.75rem;border-top:1px solid var(--line)">
                        <input type="hidden" name="csrf" value="${csrf}">
                        <label>Nếu chưa tiện nghe máy lúc này (ghi chú lý do tùy chọn)
                            <input name="reason" maxlength="500" placeholder="Ví dụ: Đang bận, sẽ gọi lại sau ít phút">
                        </label>
                        <button class="button button-danger" name="action" value="decline_direct" type="submit">Từ chối cuộc gọi</button>
                    </form>
                </section>
            </c:when>
            <c:otherwise>
                <p class="notice">Đây là cuộc gọi lại trực tiếp do <strong><c:out value="${call.directCallerName}"/></strong> khởi tạo giữa người thân và cư dân (không cần nhân viên chăm sóc hỗ trợ thiết bị).</p>
            </c:otherwise>
        </c:choose>
    </c:if>

    <%-- DIRECT CALLBACK CTA AFTER CALL ENDED (FAMILY OR ELDERLY) --%>
    <c:if test="${call.canDirectCallback and (role == 'FAMILY' or role == 'ELDERLY')}">
        <section class="workflow-card workflow-action vc-room">
            <div class="vc-room-head">
                <div>
                    <span class="workflow-status">Gọi lại trực tiếp · Không cần qua nhân viên</span>
                    <h2 style="margin-top:.45rem">Gọi lại cho <c:out value="${role == 'FAMILY' ? call.elderly : call.family}"/> ngay</h2>
                </div>
                <form method="post" action="${root}/${call.id}">
                    <input type="hidden" name="csrf" value="${csrf}">
                    <button class="button" name="action" value="recall" type="submit">Gọi lại trực tiếp ngay →</button>
                </form>
            </div>
            <p>
                Cuộc gọi trước đã kết thúc (<strong><c:out value="${call.statusLabel}"/></strong>).
                Bạn có thể bấm <strong>Gọi lại trực tiếp ngay</strong> để kết nối thẳng giữa người thân và cư dân như Zalo mà không cần đặt lịch lại hay chờ nhân viên chăm sóc hỗ trợ.
            </p>
        </section>
    </c:if>

    <%-- LINK TO DEDICATED SCREEN 4: VIDEO CALL ROOM --%>
    <c:if test="${call.status == 'IN_PROGRESS'}">
        <section class="workflow-card workflow-action vc-room">
            <div class="vc-room-head">
                <div>
                    <span class="workflow-status vc-status-live">● Cuộc gọi đang diễn ra</span>
                    <h2 style="margin-top:.45rem">Phòng Jitsi Meet: <c:out value="${call.sessionCode}"/></h2>
                </div>
                <a class="button" href="${root}/${call.id}/room">Mở phòng gọi video trực tuyến →</a>
            </div>
            <p>Cư dân <strong><c:out value="${call.elderly}"/></strong> đã đồng ý tham gia. Bấm nút trên để mở màn hình phòng gọi video Jitsi Meet và kết thúc lưu lịch sử khi trò chuyện xong.</p>
        </section>
    </c:if>

    <%-- ELDERLY CONSENT DECISION (DEVICE_READY) --%>
    <c:if test="${st == 'DEVICE_READY'}">
        <c:choose>
            <c:when test="${role == 'ELDERLY' or role == 'STAFF'}">
                <section class="workflow-card workflow-action vc-room">
                    <h2>Xác nhận tham gia cuộc gọi video</h2>
                    <p>
                        Nhân viên <strong><c:out value="${call.staff}"/></strong> đã chuẩn bị thiết bị (mã phòng <strong><c:out value="${call.sessionCode}"/></strong>) cho cuộc gọi giữa cư dân
                        <strong><c:out value="${call.elderly}"/></strong> và người thân <strong><c:out value="${call.family}"/></strong>.
                        <c:if test="${role == 'STAFF'}">
                            <br><small>Cư dân có thể tự xác nhận bằng tài khoản riêng hoặc nhân viên hỗ trợ ghi nhận trực tiếp quyết định của cư dân.</small>
                        </c:if>
                    </p>
                    <form method="post" class="workflow-action-form">
                        <input type="hidden" name="csrf" value="${csrf}">
                        <div class="actions">
                            <button class="button" name="action" value="agree" type="submit">Đồng ý tham gia · Vào phòng gọi Jitsi Meet →</button>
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

    <%-- STAFF SUBSTITUTION / HANDOVER & DEVICE PREP (SCHEDULED) --%>
    <c:if test="${call.status == 'SCHEDULED' and role == 'STAFF' and not call.directCallback}">
        <section class="workflow-card workflow-action">
            <h2>Điều phối nhân viên hỗ trợ &amp; Gọi thay khi bận</h2>
            <p class="workflow-hint">
                Lịch hẹn do gia đình đặt lúc <strong><fmt:formatDate value="${call.scheduledAt}" pattern="dd/MM/yyyy HH:mm"/></strong>
                (${empty call.duration ? 30 : call.duration} phút) tại <strong><c:out value="${call.location}" default="phòng cư dân"/></strong>.
                Nhân viên hiện tại nếu bận có thể chuyển ngay cho đồng nghiệp đang rảnh hoặc để đồng nghiệp khác bấm nhận gọi thay.
            </p>

            <c:if test="${not empty staffRoster}">
                <div class="vc-roster-grid" aria-label="Trạng thái rảnh/bận của nhân viên trong khung giờ này">
                    <c:forEach items="${staffRoster}" var="member">
                        <div class="vc-roster-item ${member.current ? 'is-assigned' : ''}">
                            <div>
                                <strong><c:out value="${member.name}"/></strong>
                                <small> · <c:out value="${member.positionLabel}"/> · ${member.activeCallCount} lịch đang mở</small>
                            </div>
                            <c:choose>
                                <c:when test="${member.current}">
                                    <span class="workflow-status vc-status-live">Đang phụ trách</span>
                                </c:when>
                                <c:when test="${member.available}">
                                    <span class="workflow-status">Rảnh · có thể gọi thay</span>
                                </c:when>
                                <c:otherwise>
                                    <span class="workflow-status vc-status-danger">Bận: <c:out value="${member.busyReason}"/></span>
                                </c:otherwise>
                            </c:choose>
                        </div>
                    </c:forEach>
                </div>
            </c:if>

            <div class="workflow-columns">
                <c:if test="${account.id != call.staffId}">
                    <form method="post" class="workflow-card workflow-action-form" style="background:var(--paper)">
                        <h3>Nhận hỗ trợ / Gọi thay</h3>
                        <input type="hidden" name="csrf" value="${csrf}">
                        <p class="workflow-hint" style="margin:0">
                            <c:choose>
                                <c:when test="${empty call.staff}">Lịch gọi này chưa có nhân viên nhận. Bấm bên dưới để bạn trực tiếp hỗ trợ.</c:when>
                                <c:otherwise>Nếu <strong><c:out value="${call.staff}"/></strong> đang bận, bạn có thể nhận gọi thay ngay cho lịch này.</c:otherwise>
                            </c:choose>
                        </p>
                        <label>Ghi chú nhận thay (tùy chọn)
                            <input name="note" maxlength="500" placeholder="Ví dụ: Tôi rảnh khung giờ này, sẽ hỗ trợ thay">
                        </label>
                        <button class="button" name="action" value="takeover" type="submit">Tôi nhận hỗ trợ / gọi thay</button>
                    </form>
                </c:if>

                <form method="post" class="workflow-card workflow-action-form" style="background:var(--paper)">
                    <h3>Báo bận &amp; Chuyển đồng nghiệp gọi thay</h3>
                    <input type="hidden" name="csrf" value="${csrf}">
                    <label>Chọn đồng nghiệp thay thế
                        <select name="replacementStaffId">
                            <option value="">Tự động chuyển đồng nghiệp rảnh (hoặc mở hàng đợi)</option>
                            <c:forEach items="${staffRoster}" var="member">
                                <c:if test="${not member.current and member.available}">
                                    <option value="${member.id}">
                                        <c:out value="${member.name}"/> · <c:out value="${member.positionLabel}"/> (Rảnh)
                                    </option>
                                </c:if>
                            </c:forEach>
                        </select>
                    </label>
                    <label>Lý do bận / bàn giao (tùy chọn)
                        <input name="reason" maxlength="500" placeholder="Ví dụ: Đang hỗ trợ cư dân phòng khác, nhờ đồng nghiệp gọi thay">
                    </label>
                    <button class="button button-outline" name="action" value="reassign" type="submit">Báo bận &amp; chuyển người thay</button>
                </form>
            </div>
        </section>

        <c:if test="${empty call.sessionCode}">
            <section class="workflow-card workflow-action">
                <h2>Chuẩn bị thiết bị &amp; tạo phòng Jitsi Meet</h2>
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
    </c:if>

    <%-- FAMILY DIRECT RESCHEDULE / CANCEL (BEFORE DEVICE PREP) --%>
    <c:if test="${role == 'FAMILY' and (call.status == 'SCHEDULED' or call.status == 'PENDING') and empty call.sessionCode and not call.directCallback}">
        <section class="workflow-card workflow-action">
            <h2>Quản lý lịch hẹn của gia đình</h2>
            <p>
                Lịch gọi video đã được hẹn lúc <strong><fmt:formatDate value="${call.scheduledAt}" pattern="dd/MM/yyyy HH:mm"/></strong> (${empty call.duration ? 30 : call.duration} phút).
                <c:choose>
                    <c:when test="${not empty call.staff}">Nhân viên phụ trách hiện tại: <strong><c:out value="${call.staff}"/></strong> (nếu nhân viên bận, đồng nghiệp rảnh sẽ tự động hỗ trợ thay).</c:when>
                    <c:otherwise>Hệ thống đang chờ nhân viên rảnh nhận hỗ trợ thiết bị trước giờ hẹn.</c:otherwise>
                </c:choose>
            </p>
            <details>
                <summary style="cursor:pointer;font-weight:700">Đổi ngày giờ hẹn mới</summary>
                <form method="post" class="workflow-action-form" style="margin-top:.75rem">
                    <input type="hidden" name="csrf" value="${csrf}">
                    <div class="workflow-fields">
                        <label>Thời điểm hẹn mới (<c:out value="${videoCallHours}"/>)
                            <input name="scheduledAt" type="datetime-local" min="${nowInput}" value="<c:out value='${empty param.scheduledAt ? call.scheduledInput : param.scheduledAt}'/>" required>
                        </label>
                        <label>Thời lượng (phút)
                            <input name="duration" type="number" min="10" max="120" step="5" value="<c:out value='${empty param.duration ? (empty call.duration ? 30 : call.duration) : param.duration}'/>" required>
                        </label>
                        <label class="workflow-wide">Lý do đổi giờ (tùy chọn)
                            <input name="reason" maxlength="500" placeholder="Ví dụ: Gia đình đổi sang buổi chiều cho thuận tiện hơn">
                        </label>
                    </div>
                    <button class="button button-outline" name="action" value="reschedule" type="submit">Lưu giờ hẹn mới</button>
                </form>
            </details>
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

    <%-- ELDERLY WAITING FOR DEVICE PREP --%>
    <c:if test="${role == 'ELDERLY' and call.status == 'SCHEDULED' and empty call.sessionCode and not call.directCallback}">
        <section class="workflow-card workflow-action">
            <p>Bạn có lịch gọi video với người thân <strong><c:out value="${call.family}"/></strong> vào lúc <strong><fmt:formatDate value="${call.scheduledAt}" pattern="dd/MM/yyyy HH:mm"/></strong> (${empty call.duration ? 30 : call.duration} phút). Khi đến giờ, nhân viên trung tâm sẽ mang thiết bị đến hỗ trợ bạn tham gia.</p>
        </section>
    </c:if>

    <%-- DETAILS & TIMELINE --%>
    <div class="workflow-columns">
        <section class="workflow-card">
            <h2>Thông tin lịch gọi video</h2>
            <dl class="workflow-facts">
                <dt>Trạng thái</dt>
                <dd><span class="workflow-status ${call.status == 'IN_PROGRESS' ? 'vc-status-live' : (call.status == 'CANCELLED' or call.status == 'MISSED') ? 'vc-status-danger' : ''}"><c:out value="${call.statusLabel}"/> (<c:out value="${call.status}"/>)</span></dd>
                <dt>Cư dân</dt><dd><c:out value="${call.elderly}"/></dd>
                <dt>Phòng / giường</dt><dd><c:out value="${call.location}" default="—"/></dd>
                <dt>Người thân</dt><dd><c:out value="${call.family}"/> (<c:out value="${call.relationship}"/>)<c:if test="${not empty call.familyPhone}"> · <c:out value="${call.familyPhone}"/></c:if></dd>
                <dt>Nhân viên phụ trách</dt>
                <dd>
                    <c:choose>
                        <c:when test="${call.directCallback}">Không cần (Gọi trực tiếp Family ↔ Elderly)</c:when>
                        <c:otherwise><c:out value="${call.staff}" default="Chưa có người nhận — chờ gọi thay"/></c:otherwise>
                    </c:choose>
                </dd>
                <dt>Mục đích</dt><dd><c:out value="${call.purpose}" default="—"/></dd>
            </dl>
        </section>

        <section class="workflow-card">
            <h2>Lịch sử &amp; mốc thời gian</h2>
            <dl class="workflow-facts">
                <dt>Đặt lịch lúc</dt><dd><fmt:formatDate value="${call.requestedAt}" pattern="dd/MM/yyyy HH:mm"/></dd>
                <dt>Khung giờ gọi</dt>
                <dd>
                    <c:choose>
                        <c:when test="${not empty call.scheduledAt}"><fmt:formatDate value="${call.scheduledAt}" pattern="dd/MM/yyyy HH:mm"/> (${empty call.duration ? 30 : call.duration} phút)</c:when>
                        <c:otherwise>Chưa xác định</c:otherwise>
                    </c:choose>
                </dd>
                <dt>Ý kiến cư dân</dt><dd><c:out value="${call.elderlyConsentLabel}"/></dd>
                <dt>Mã phòng Jitsi</dt><dd><c:out value="${call.sessionCode}" default="—"/></dd>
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
            <h2>Nhật ký đặt lịch, bàn giao &amp; xử lý</h2>
            <p class="workflow-terms"><c:out value="${call.reviewNote}"/></p>
        </section>
    </c:if>
</main>
<c:if test="${st == 'DIRECT_RINGING' and (role == 'FAMILY' or role == 'ELDERLY') and account.id == call.directCallerId}">
<script>
setTimeout(function () {
    window.location.replace("${root}/${call.id}?ringing=1");
}, 3000);
</script>
</c:if>
</body>
</html>
