<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" session="false" %>
    <%@ taglib prefix="c" uri="jakarta.tags.core" %>
        <%@ taglib prefix="fmt" uri="jakarta.tags.fmt" %>
            <%@ taglib prefix="fn" uri="jakarta.tags.functions" %>
                <fmt:setLocale value="vi_VN" />
                <c:set var="ctx" value="${pageContext.request.contextPath}" />
                <!doctype html>
                <html lang="vi">

                <head>
                    <meta charset="UTF-8">
                    <meta name="viewport" content="width=device-width, initial-scale=1">
                    <title>Thuốc | ElderCare</title>
                    <%@ include file="stylesheet.jspf" %>
                </head>

                <body>
                    <%@ include file="app-header.jspf" %>
                        <main class="shell portal">
                            <div class="workflow-toolbar workflow-toolbar-compact">
                                <div>
                                    <p class="eyebrow">${role == 'FAMILY' ? 'Người thân' : role == 'DOCTOR' ? 'Bác sĩ' :
                                        nurse ? 'Điều dưỡng' : 'Nhân viên chăm sóc'}</p>
                                    <h1>${role == 'FAMILY' ? 'Đơn thuốc của người thân' : role == 'DOCTOR' ? 'Câu hỏi về
                                        đơn thuốc' : 'Thuốc và lịch dùng thuốc'}</h1>
                                </div>
                            </div>
                            <c:if test="${not empty error}">
                                <p class="error" role="alert">
                                    <c:out value="${error}" />
                                </p>
                            </c:if>
                            <c:if test="${empty error and not empty param.done}">
                                <p class="notice" role="status">${param.done == 'ask' ? 'Đã gửi câu hỏi cho bác sĩ. Bạn
                                    sẽ nhận thông báo khi bác sĩ trả lời.'
                                    : param.done == 'answer' ? 'Đã gửi câu trả lời cho gia đình.'
                                    : param.done == 'accept' ? 'Đã nhận thuốc, tạo lịch uống thuốc và báo gia đình.'
                                    : param.done == 'reject' ? 'Đã từ chối thuốc và thông báo gia đình bổ sung hoặc thay
                                    thế.'
                                    : param.done == 'give' ? 'Đã ghi nhận cư dân dùng thuốc.'
                                    : param.done == 'refuse' ? 'Đã ghi nhận cư dân từ chối thuốc.'
                                    : param.done == 'miss' ? 'Đã ghi nhận lượt thuốc bị bỏ lỡ.' : ''}</p>
                            </c:if>

                            <%-- Family and doctor: prescriptions grouped by exam --%>
                                <c:if test="${role == 'FAMILY' or role == 'DOCTOR'}">
                                    <c:if test="${role == 'FAMILY'}">
                                        <nav class="med-tabs" aria-label="Mục đơn thuốc">
                                            <a class="med-tab${activeTab == 'orders' ? ' is-active' : ''}"
                                                href="${ctx}/medications" ${activeTab=='orders' ? 'aria-current="page"'
                                                : '' }>
                                                Đơn thuốc <span class="med-tab-count">${fn:length(orders)}</span>
                                            </a>
                                            <a class="med-tab${activeTab == 'log' ? ' is-active' : ''}"
                                                href="${ctx}/medications?tab=log" ${activeTab=='log'
                                                ? 'aria-current="page"' : '' }>
                                                Nhật ký dùng thuốc (${familyLogDays} ngày) <span
                                                    class="med-tab-count">${fn:length(familyDoses)}</span>
                                            </a>
                                        </nav>
                                    </c:if>
                                    <c:if test="${role == 'DOCTOR' or activeTab == 'orders'}">
                                        <c:if test="${role == 'FAMILY'}">
                                            <p class="notice">Gia đình tự mua thuốc theo đơn tại nhà thuốc và gửi cho
                                                điều dưỡng của trung tâm.
                                                Điều dưỡng sẽ kiểm tra tên thuốc, hàm lượng, bao bì và hạn dùng khi
                                                nhận.</p>
                                        </c:if>
                                        <c:if test="${empty orders}">
                                            <p>${role == 'FAMILY' ? 'Chưa có đơn thuốc nào.' : 'Không có câu hỏi nào
                                                đang chờ bạn trả lời.'}</p>
                                        </c:if>
                                        <div class="med-order">
                                            <c:forEach items="${orders}" var="order">
                                                <section class="workflow-card workflow-action">
                                                    <h2>
                                                        <c:out value="${order.elderly}" />
                                                    </h2>
                                                    <p>Khám ngày
                                                        <fmt:formatDate value="${order.examined}"
                                                            pattern="dd/MM/yyyy" /> ·
                                                        <c:out value="${order.doctor}" default="—" />
                                                        · <span
                                                            class="workflow-status${order.status == 'CONFIRMED' ? ' status-warn' : order.status == 'EXPIRED' ? ' status-alert' : order.status == 'STOPPED' ? ' status-muted' : ''}">
                                                            <c:out value="${medStatuses[order.status]}" />
                                                        </span>
                                                    </p>
                                                    <p><strong>Chẩn đoán:</strong>
                                                        <c:out value="${order.findings}" default="—" />
                                                    </p>
                                                    <div class="workflow-table-wrap">
                                                        <table class="workflow-table">
                                                            <thead>
                                                                <tr>
                                                                    <th scope="col">Thuốc</th>
                                                                    <th scope="col">Cách dùng</th>
                                                                    <th scope="col">Hướng dẫn</th>
                                                                    <th scope="col">Trạng thái</th>
                                                                </tr>
                                                            </thead>
                                                            <tbody>
                                                                <c:forEach items="${order.items}" var="med">
                                                                    <tr>
                                                                        <th scope="row">
                                                                            <c:out value="${med.name}" />
                                                                            <c:out value="${med.strength}" />
                                                                        </th>
                                                                        <td>
                                                                            <c:out value="${med.line}" /><br><small>Cần
                                                                                mua cho cả đợt: ${med.needed}
                                                                                <c:out value="${med.unit}" />
                                                                            </small>
                                                                        </td>
                                                                        <td>
                                                                            <c:out value="${med.instructions}"
                                                                                default="—" />
                                                                        </td>
                                                                        <td><span
                                                                                class="workflow-status${med.status == 'CONFIRMED' ? ' status-warn' : med.status == 'EXPIRED' ? ' status-alert' : med.status == 'STOPPED' ? ' status-muted' : ''}">
                                                                                <c:out
                                                                                    value="${medStatuses[med.status]}" />
                                                                            </span></td>
                                                                    </tr>
                                                                </c:forEach>
                                                            </tbody>
                                                        </table>
                                                    </div>
                                                    <c:if test="${not empty order.question}">
                                                        <dl class="workflow-facts">
                                                            <dt>Câu hỏi của gia đình</dt>
                                                            <dd>
                                                                <c:out value="${order.question}" />
                                                            </dd>
                                                            <dt>Bác sĩ trả lời</dt>
                                                            <dd>
                                                                <c:out value="${order.answer}"
                                                                    default="Đang chờ bác sĩ trả lời." />
                                                            </dd>
                                                        </dl>
                                                    </c:if>
                                                    <c:set var="asking"
                                                        value="${not empty order.question and empty order.answer}" />
                                                    <c:if
                                                        test="${role == 'FAMILY' and not asking and (order.status == 'CONFIRMED' or order.status == 'ACTIVE')}">
                                                        <form method="post" class="workflow-action-form">
                                                            <input type="hidden" name="csrf" value="${csrf}"><input
                                                                type="hidden" name="exam" value="${order.exam}">
                                                            <label> Gửi câu hỏi cho bác sĩ<textarea name="question"
                                                                    maxlength="2000"
                                                                    required><c:out value="${param.exam == order.exam.toString() ? param.question : ''}"/></textarea></label>
                                                            <button class="button button-outline" name="action"
                                                                value="ask">Gửi câu hỏi cho bác sĩ</button>
                                                        </form>
                                                    </c:if>
                                                    <c:if test="${role == 'DOCTOR' and asking}">
                                                        <form method="post" class="workflow-action-form">
                                                            <input type="hidden" name="csrf" value="${csrf}"><input
                                                                type="hidden" name="exam" value="${order.exam}">
                                                            <label>Trả lời gia đình<textarea name="answer"
                                                                    maxlength="2000"
                                                                    required><c:out value="${param.exam == order.exam.toString() ? param.answer : ''}"/></textarea></label>
                                                            <button class="button" name="action" value="answer">Gửi câu
                                                                trả lời</button>
                                                        </form>
                                                    </c:if>
                                                </section>
                                            </c:forEach>
                                        </div>
                                    </c:if>
                                    <c:if test="${role == 'FAMILY' and activeTab == 'log'}">
                                        <section class="workflow-card med-log-card">
                                            <div class="care-card-head">
                                                <h2>Nhật ký dùng thuốc (${familyLogDays} ngày gần đây)</h2>
                                                <c:if test="${not empty familyDoses}">
                                                    <div class="med-summary">
                                                        <span class="med-summary-chip med-summary-chip--ok">Đã uống:
                                                            ${familyGivenCount}</span>
                                                        <span class="med-summary-chip">Chưa cho uống:
                                                            ${familyPendingCount}</span>
                                                        <span class="med-summary-chip med-summary-chip--warn">Từ chối:
                                                            ${familyRefusedCount}</span>
                                                        <span class="med-summary-chip med-summary-chip--alert">Bỏ lỡ:
                                                            ${familyMissedCount}</span>
                                                    </div>
                                                </c:if>
                                            </div>
                                            <c:choose>
                                                <c:when test="${empty familyDoses}">
                                                    <p>Chưa có lượt dùng thuốc nào trong ${familyLogDays} ngày gần đây.
                                                    </p>
                                                </c:when>
                                                <c:otherwise>
                                                    <div class="workflow-table-wrap">
                                                        <table class="workflow-table" id="family-dose-table">
                                                            <thead>
                                                                <tr>
                                                                    <th scope="col">Ngày giờ</th>
                                                                    <th scope="col">Cư dân</th>
                                                                    <th scope="col">Thuốc và liều</th>
                                                                    <th scope="col">Trạng thái</th>
                                                                    <th scope="col">Ghi nhận / Ghi chú</th>
                                                                </tr>
                                                            </thead>
                                                            <tbody>
                                                                <c:forEach items="${familyDoses}" var="dose">
                                                                    <tr>
                                                                        <th scope="row">
                                                                            <fmt:formatDate value="${dose.scheduled}"
                                                                                pattern="dd/MM HH:mm" />
                                                                        </th>
                                                                        <td>
                                                                            <c:out value="${dose.elderly}" />
                                                                        </td>
                                                                        <td><strong>
                                                                                <c:out value="${dose.name}" />
                                                                                <c:out value="${dose.strength}" />
                                                                            </strong><br>
                                                                            ${dose.dosage}
                                                                            <c:out value="${dose.unit}" /> ·
                                                                            <c:out value="${routes[dose.route]}" />
                                                                        </td>
                                                                        <td><span
                                                                                class="workflow-status${dose.status == 'GIVEN' ? '' : dose.status == 'PENDING' ? ' status-muted' : ' status-alert'}">
                                                                                <c:out
                                                                                    value="${doseStatuses[dose.status]}" />
                                                                            </span></td>
                                                                        <td>
                                                                            <c:if test="${not empty dose.nurse}"><small>
                                                                                    <fmt:formatDate
                                                                                        value="${dose.given}"
                                                                                        pattern="dd/MM HH:mm" /> ·
                                                                                    <c:out value="${dose.nurse}" />
                                                                                </small></c:if>
                                                                            <c:if test="${not empty dose.notes}">
                                                                                <c:if test="${not empty dose.nurse}">
                                                                                    <br>
                                                                                </c:if><small>
                                                                                    <c:out value="${dose.notes}" />
                                                                                </small>
                                                                            </c:if>
                                                                            <c:if
                                                                                test="${empty dose.nurse and empty dose.notes}">
                                                                                —</c:if>
                                                                        </td>
                                                                    </tr>
                                                                </c:forEach>
                                                            </tbody>
                                                        </table>
                                                    </div>
                                                    <nav class="pager" id="family-dose-pager"
                                                        aria-label="Phân trang nhật ký dùng thuốc" hidden></nav>
                                                    <script>
                                                        (function () {
                                                            var table = document.getElementById('family-dose-table');
                                                            var pager = document.getElementById('family-dose-pager');
                                                            if (!table || !pager) return;
                                                            var rows = Array.from(table.querySelectorAll('tbody tr'));
                                                            var PAGE = 7;
                                                            var totalPages = Math.max(1, Math.ceil(rows.length / PAGE));
                                                            if (totalPages <= 1) return;
                                                            var page = 0;
                                                            var render = function () {
                                                                var from = page * PAGE;
                                                                rows.forEach(function (row, idx) {
                                                                    row.hidden = idx < from || idx >= from + PAGE;
                                                                });
                                                                var html = '<span>Hiển thị ' + (from + 1) + '–' + Math.min(from + PAGE, rows.length) + ' / ' + rows.length + '</span>'
                                                                    + '<button type="button" data-page="' + (page - 1) + '"' + (page === 0 ? ' disabled' : '') + '>‹ Trước</button>';
                                                                for (var i = 0; i < totalPages; i++) {
                                                                    html += '<button type="button" data-page="' + i + '"' + (i === page ? ' aria-current="page"' : '') + '>' + (i + 1) + '</button>';
                                                                }
                                                                html += '<button type="button" data-page="' + (page + 1) + '"' + (page === totalPages - 1 ? ' disabled' : '') + '>Sau ›</button>';
                                                                pager.innerHTML = html;
                                                                pager.hidden = false;
                                                            };
                                                            pager.addEventListener('click', function (event) {
                                                                var button = event.target.closest('button[data-page]');
                                                                if (!button || button.disabled) return;
                                                                page = Number(button.dataset.page);
                                                                render();
                                                            });
                                                            render();
                                                        })();
                                                    </script>
                                                </c:otherwise>
                                            </c:choose>
                                        </section>
                                    </c:if>
                                </c:if>

                                <%-- Nurse and caregiver: daily doses + nurse medicine receipt --%>
                                    <c:if test="${role == 'STAFF'}">
                                        <c:if test="${nurse}">
                                            <nav class="med-tabs" aria-label="Mục quản lý thuốc">
                                                <a class="med-tab${activeTab == 'doses' ? ' is-active' : ''}"
                                                    href="${ctx}/medications" ${activeTab=='doses'
                                                    ? 'aria-current="page"' : '' }>
                                                    Lịch uống thuốc <span
                                                        class="med-tab-count">${pendingDoseCount}</span>
                                                </a>
                                                <a class="med-tab${activeTab == 'receive' ? ' is-active' : ''}"
                                                    href="${ctx}/medications?tab=receive" ${activeTab=='receive'
                                                    ? 'aria-current="page"' : '' }>
                                                    Nhận thuốc từ người thân <span
                                                        class="med-tab-count${not empty toReceive ? ' is-warn' : ''}">${fn:length(toReceive)}</span>
                                                </a>
                                            </nav>
                                        </c:if>

                                        <c:if test="${not nurse or activeTab == 'doses'}">
                                            <section class="workflow-card workflow-action">
                                                <div class="care-card-head">
                                                    <h2>${isToday ? 'Thuốc hôm nay' : 'Lịch dùng thuốc ngày
                                                        '.concat(selectedDateLabel)}</h2>
                                                    <div class="med-date-nav">
                                                        <a class="med-date-btn"
                                                            href="${ctx}/medications?date=${prevDate}"
                                                            aria-label="Ngày trước">‹ Hôm trước</a>
                                                        <form method="get" class="med-date-form">
                                                            <input type="date" name="date" value="${selectedDate}"
                                                                aria-label="Chọn ngày xem lịch uống thuốc"
                                                                onchange="this.form.submit()">
                                                        </form>
                                                        <a class="med-date-btn"
                                                            href="${ctx}/medications?date=${nextDate}"
                                                            aria-label="Ngày sau">Hôm sau ›</a>
                                                        <c:if test="${not isToday}"><a
                                                                class="med-date-btn med-date-btn--today"
                                                                href="${ctx}/medications">Hôm nay</a></c:if>
                                                    </div>
                                                    <%@ include file="name-search.jspf" %>
                                                </div>
                                                <c:if test="${not nurse}">
                                                    <p>Chỉ điều dưỡng ghi nhận cho uống thuốc. Bạn có thể xem giờ uống
                                                        để nhắc cư dân.</p>
                                                </c:if>
                                                <c:choose>
                                                    <c:when test="${empty doses}">
                                                        <p>${isToday ? 'Hôm nay không có lượt dùng thuốc nào.' : 'Ngày
                                                            '.concat(selectedDateLabel).concat(' không có lượt dùng
                                                            thuốc nào.')}</p>
                                                    </c:when>
                                                    <c:otherwise>
                                                        <div class="workflow-table-wrap">
                                                            <table class="workflow-table">
                                                                <thead>
                                                                    <tr>
                                                                        <th scope="col">Giờ</th>
                                                                        <th scope="col">Cư dân</th>
                                                                        <th scope="col">Thuốc và liều</th>
                                                                        <th scope="col">Trạng thái</th>${nurse ? '<th
                                                                            scope="col">Ghi nhận</th>' : ''}
                                                                    </tr>
                                                                </thead>
                                                                <tbody>
                                                                    <c:forEach items="${doses}" var="dose">
                                                                        <tr class="${dose.status == 'PENDING' and dose.late ? 'dose-late' : ''}"
                                                                            data-name="<c:out value='${dose.elderly}'/>">
                                                                            <th scope="row">
                                                                                <c:choose>
                                                                                    <c:when test="${dose.otherDay}">
                                                                                        <fmt:formatDate
                                                                                            value="${dose.scheduled}"
                                                                                            pattern="dd/MM HH:mm" />
                                                                                    </c:when>
                                                                                    <c:otherwise>
                                                                                        <fmt:formatDate
                                                                                            value="${dose.scheduled}"
                                                                                            pattern="HH:mm" />
                                                                                    </c:otherwise>
                                                                                </c:choose>
                                                                                <c:if
                                                                                    test="${dose.status == 'PENDING' and dose.late}">
                                                                                    <br><small>Quá giờ</small>
                                                                                </c:if>
                                                                            </th>
                                                                            <td>
                                                                                <c:out value="${dose.elderly}" />
                                                                                <br><small>
                                                                                    <c:out value="${dose.room}"
                                                                                        default="" />
                                                                                </small>
                                                                            </td>
                                                                            <td><strong>
                                                                                    <c:out value="${dose.name}" />
                                                                                    <c:out value="${dose.strength}" />
                                                                                </strong><br>
                                                                                ${dose.dosage}
                                                                                <c:out value="${dose.unit}" /> ·
                                                                                <c:out value="${routes[dose.route]}" />
                                                                                <c:if
                                                                                    test="${not empty dose.instructions}">
                                                                                    <br><small>
                                                                                        <c:out
                                                                                            value="${dose.instructions}" />
                                                                                    </small>
                                                                                </c:if>
                                                                            </td>
                                                                            <td><span
                                                                                    class="workflow-status${dose.status == 'GIVEN' ? '' : dose.status == 'PENDING' ? ' status-muted' : ' status-alert'}">
                                                                                    <c:out
                                                                                        value="${doseStatuses[dose.status]}" />
                                                                                </span>
                                                                                <c:if
                                                                                    test="${dose.status != 'PENDING'}">
                                                                                    <c:if
                                                                                        test="${not empty dose.nurse}">
                                                                                        <br><small>
                                                                                            <fmt:formatDate
                                                                                                value="${dose.given}"
                                                                                                pattern="HH:mm" /> ·
                                                                                            <c:out
                                                                                                value="${dose.nurse}" />
                                                                                        </small>
                                                                                    </c:if>
                                                                                    <c:if
                                                                                        test="${not empty dose.notes}">
                                                                                        <br><small>
                                                                                            <c:out
                                                                                                value="${dose.notes}" />
                                                                                        </small>
                                                                                    </c:if>
                                                                                </c:if>
                                                                            </td>
                                                                            <c:if test="${nurse}">
                                                                                <td>
                                                                                    <c:choose>
                                                                                        <c:when
                                                                                            test="${dose.status == 'PENDING' and dose.due}">
                                                                                            <form method="post"
                                                                                                class="med-dose-actions">
                                                                                                <input type="hidden"
                                                                                                    name="csrf"
                                                                                                    value="${csrf}"><input
                                                                                                    type="hidden"
                                                                                                    name="dose"
                                                                                                    value="${dose.id}"><input
                                                                                                    type="hidden"
                                                                                                    name="date"
                                                                                                    value="${selectedDate}">
                                                                                                <input name="note"
                                                                                                    maxlength="500"
                                                                                                    placeholder="Ghi chú (bắt buộc khi Từ chối / Bỏ lỡ)"
                                                                                                    aria-label="Ghi chú"
                                                                                                    value="<c:out value='${param.dose == dose.id.toString() ? param.note : ""}'/>">
                                                                                                <button class="button"
                                                                                                    name="action"
                                                                                                    value="give">Đã
                                                                                                    uống</button>
                                                                                                <button
                                                                                                    class="button button-outline"
                                                                                                    name="action"
                                                                                                    value="refuse">Từ
                                                                                                    chối</button>
                                                                                                <button
                                                                                                    class="button button-outline"
                                                                                                    name="action"
                                                                                                    value="miss">Bỏ
                                                                                                    lỡ</button>
                                                                                            </form>
                                                                                        </c:when>
                                                                                        <c:when
                                                                                            test="${dose.status == 'PENDING'}">
                                                                                            <small>Chưa đến giờ</small>
                                                                                        </c:when>
                                                                                        <c:otherwise>—</c:otherwise>
                                                                                    </c:choose>
                                                                                </td>
                                                                            </c:if>
                                                                        </tr>
                                                                    </c:forEach>
                                                                </tbody>
                                                            </table>
                                                        </div>
                                                        <p><small>Chỉ ghi nhận được trong vòng 30 phút trước giờ uống.
                                                                Lượt chưa ghi nhận sau giờ uống 2 tiếng tự chuyển sang
                                                                Bỏ lỡ. Từ chối hoặc bỏ lỡ 3 lượt liên tiếp sẽ báo bác sĩ
                                                                và gia đình.</small></p>
                                                    </c:otherwise>
                                                </c:choose>
                                            </section>
                                        </c:if>

                                        <c:if test="${nurse and activeTab == 'receive'}">
                                            <section class="workflow-card workflow-action">
                                                <div class="care-card-head">
                                                    <div class="med-subtabs" role="tablist" aria-label="Nhận thuốc">
                                                        <a class="med-subtab${activeSub == 'pending' ? ' is-active' : ''}"
                                                            href="${ctx}/medications?tab=receive" role="tab"
                                                            aria-selected="${activeSub == 'pending'}">Chờ nhận
                                                            (${fn:length(toReceive)})</a>
                                                        <a class="med-subtab${activeSub == 'history' ? ' is-active' : ''}"
                                                            href="${ctx}/medications?tab=receive&sub=history" role="tab"
                                                            aria-selected="${activeSub == 'history'}">Lịch sử
                                                            ${recentReceiptsDays} ngày
                                                            (${fn:length(recentReceipts)})</a>
                                                    </div>
                                                    <%@ include file="name-search.jspf" %>
                                                </div>
                                                <c:choose>
                                                    <c:when test="${activeSub == 'pending'}">
                                                        <c:choose>
                                                            <c:when test="${empty toReceive}">
                                                                <p>Không có thuốc nào đang chờ nhận.</p>
                                                            </c:when>
                                                            <c:otherwise>
                                                                <div class="exam-list">
                                                                    <c:forEach items="${toReceive}" var="med">
                                                                        <details class="exam-item"
                                                                            data-name="<c:out value='${med.elderly}'/>"
                                                                            ${param.prescription==med.id.toString()
                                                                            ? 'open' : '' }>
                                                                            <summary>
                                                                                <strong>
                                                                                    <c:out value="${med.elderly}" />
                                                                                </strong>
                                                                                <span>
                                                                                    <c:out value="${med.name}" />
                                                                                    <c:out value="${med.strength}" />
                                                                                </span>
                                                                                <span
                                                                                    class="workflow-status status-warn">
                                                                                    <c:out
                                                                                        value="${medStatuses[med.status]}" />
                                                                                </span>
                                                                                <span class="exam-edit">Nhận
                                                                                    thuốc</span>
                                                                            </summary>
                                                                            <form method="post"
                                                                                class="workflow-action-form">
                                                                                <p>
                                                                                    <c:out value="${med.line}" />
                                                                                    <c:if
                                                                                        test="${not empty med.instructions}">
                                                                                        ·
                                                                                        <c:out
                                                                                            value="${med.instructions}" />
                                                                                    </c:if>
                                                                                </p>
                                                                                <input type="hidden" name="csrf"
                                                                                    value="${csrf}"><input type="hidden"
                                                                                    name="prescription"
                                                                                    value="${med.id}"><input
                                                                                    type="hidden" name="tab"
                                                                                    value="receive">
                                                                                <div class="workflow-fields">
                                                                                    <label>Người giao thuốc<select
                                                                                            name="supplier" required
                                                                                            data-search>
                                                                                            <c:forEach
                                                                                                items="${med.suppliers}"
                                                                                                var="family">
                                                                                                <option
                                                                                                    value="${family.id}"
                                                                                                    ${param.prescription==med.id.toString()
                                                                                                    and
                                                                                                    param.supplier==family.id.toString()
                                                                                                    ? 'selected' : '' }>
                                                                                                    <c:out
                                                                                                        value="${family.name}" />
                                                                                                </option>
                                                                                            </c:forEach>
                                                                                        </select></label>
                                                                                </div>
                                                                                <c:if test="${med.noFutureDoses}">
                                                                                    <p class="med-warning" role="alert">
                                                                                        Các giờ uống của đơn này đã qua
                                                                                        hết, không thể tạo lịch uống
                                                                                        mới. Hãy từ chối để báo gia đình
                                                                                        hoặc liên hệ bác sĩ kê đơn mới.
                                                                                    </p>
                                                                                </c:if>
                                                                                <fieldset class="med-section">
                                                                                    <legend>Kiểm tra trước khi nhận (đối
                                                                                        chiếu nhãn thuốc với đơn)
                                                                                    </legend>
                                                                                    <%-- Keeps the ticks of this
                                                                                        prescription when the form comes
                                                                                        back with an error. --%>
                                                                                        <c:set var="ticked"
                                                                                            value="${param.prescription == med.id.toString() and not empty paramValues.check ? fn:join(paramValues.check, ',') : ''}" />
                                                                                        <label class="med-check"><input
                                                                                                type="checkbox"
                                                                                                name="check"
                                                                                                value="name"
                                                                                                ${fn:contains(ticked, 'name'
                                                                                                ) ? 'checked' : '' }>
                                                                                            Đúng tên thuốc:
                                                                                            <c:out
                                                                                                value="${med.name}" />
                                                                                        </label>
                                                                                        <label class="med-check"><input
                                                                                                type="checkbox"
                                                                                                name="check"
                                                                                                value="strength"
                                                                                                ${fn:contains(ticked, 'strength'
                                                                                                ) ? 'checked' : '' }>
                                                                                            Đúng hàm lượng:
                                                                                            <c:out
                                                                                                value="${med.strength}"
                                                                                                default="theo đơn" />
                                                                                        </label>
                                                                                        <label class="med-check"><input
                                                                                                type="checkbox"
                                                                                                name="check"
                                                                                                value="amount"
                                                                                                ${fn:contains(ticked, 'amount'
                                                                                                ) ? 'checked' : '' }>
                                                                                            <c:choose>
                                                                                                <c:when
                                                                                                    test="${med.partialCourse}">
                                                                                                    Đủ cho các lượt còn
                                                                                                    lại:
                                                                                                    ${med.remainingNeeded}
                                                                                                    <c:out
                                                                                                        value="${med.unit}" />
                                                                                                    (${med.remainingSlots}
                                                                                                    lượt · đơn gốc
                                                                                                    ${med.needed}
                                                                                                    <c:out
                                                                                                        value="${med.unit}" />
                                                                                                    )
                                                                                                </c:when>
                                                                                                <c:otherwise>Đủ cho cả
                                                                                                    đợt: ${med.needed}
                                                                                                    <c:out
                                                                                                        value="${med.unit}" />
                                                                                                </c:otherwise>
                                                                                            </c:choose>
                                                                                        </label>
                                                                                        <label class="med-check"><input
                                                                                                type="checkbox"
                                                                                                name="check"
                                                                                                value="package"
                                                                                                ${fn:contains(ticked, 'package'
                                                                                                ) ? 'checked' : '' }>
                                                                                            Bao bì nguyên vẹn, còn hạn
                                                                                            dùng đến hết ngày
                                                                                            <fmt:formatDate
                                                                                                value="${med.ends}"
                                                                                                pattern="dd/MM/yyyy" />
                                                                                        </label>
                                                                                </fieldset>
                                                                                <label>Lý do từ chối (bắt buộc khi từ
                                                                                    chối)<textarea name="reason"
                                                                                        maxlength="500"><c:out value="${param.prescription == med.id.toString() ? param.reason : ''}"/></textarea></label>
                                                                                <div class="actions">
                                                                                    <button class="button" name="action"
                                                                                        value="accept"
                                                                                        ${med.noFutureDoses ? 'disabled'
                                                                                        : '' }>Đã nhận thuốc</button>
                                                                                    <button
                                                                                        class="button button-outline"
                                                                                        name="action" value="reject">Từ
                                                                                        chối thuốc</button>
                                                                                </div>
                                                                                <c:if test="${not empty med.receipts}">
                                                                                    <h3>Lịch sử nhận thuốc</h3>
                                                                                    <ul class="workflow-services">
                                                                                        <c:forEach
                                                                                            items="${med.receipts}"
                                                                                            var="receipt">
                                                                                            <li>
                                                                                                <fmt:formatDate
                                                                                                    value="${receipt.received}"
                                                                                                    pattern="dd/MM/yyyy HH:mm" />
                                                                                                ·
                                                                                                <c:out
                                                                                                    value="${receipt.supplier}" />
                                                                                                giao ·
                                                                                                <c:out
                                                                                                    value="${receipt.receiver}" />
                                                                                                nhận
                                                                                                · <span
                                                                                                    class="workflow-status${receipt.status == 'REJECTED' ? ' status-alert' : ''}">${receipt.status
                                                                                                    == 'ACCEPTED' ? 'Đã
                                                                                                    nhận' : 'Từ
                                                                                                    chối'}</span>
                                                                                                <c:if
                                                                                                    test="${not empty receipt.notes}">
                                                                                                    ·
                                                                                                    <c:out
                                                                                                        value="${receipt.notes}" />
                                                                                                </c:if>
                                                                                            </li>
                                                                                        </c:forEach>
                                                                                    </ul>
                                                                                </c:if>
                                                                            </form>
                                                                        </details>
                                                                    </c:forEach>
                                                                </div>
                                                            </c:otherwise>
                                                        </c:choose>
                                                    </c:when>
                                                    <c:otherwise>
                                                        <c:choose>
                                                            <c:when test="${empty recentReceipts}">
                                                                <p>Chưa có biên bản nhận hoặc từ chối thuốc nào trong
                                                                    ${recentReceiptsDays} ngày gần đây.</p>
                                                            </c:when>
                                                            <c:otherwise>
                                                                <div class="workflow-table-wrap">
                                                                    <table class="workflow-table">
                                                                        <thead>
                                                                            <tr>
                                                                                <th scope="col">Thời gian</th>
                                                                                <th scope="col">Cư dân</th>
                                                                                <th scope="col">Thuốc</th>
                                                                                <th scope="col">Số lượng</th>
                                                                                <th scope="col">Giao / Nhận</th>
                                                                                <th scope="col">Kết quả</th>
                                                                            </tr>
                                                                        </thead>
                                                                        <tbody>
                                                                            <c:forEach items="${recentReceipts}"
                                                                                var="receipt">
                                                                                <tr
                                                                                    data-name="<c:out value='${receipt.elderly}'/>">
                                                                                    <th scope="row">
                                                                                        <fmt:formatDate
                                                                                            value="${receipt.received}"
                                                                                            pattern="dd/MM/yyyy HH:mm" />
                                                                                    </th>
                                                                                    <td>
                                                                                        <c:out
                                                                                            value="${receipt.elderly}" />
                                                                                    </td>
                                                                                    <td><strong>
                                                                                            <c:out
                                                                                                value="${receipt.name}" />
                                                                                            <c:out
                                                                                                value="${receipt.strength}" />
                                                                                        </strong></td>
                                                                                    <td>${receipt.quantity}
                                                                                        <c:out
                                                                                            value="${receipt.unit}" />
                                                                                    </td>
                                                                                    <td>
                                                                                        <c:out
                                                                                            value="${receipt.supplier}" />
                                                                                        giao<br><small>
                                                                                            <c:out
                                                                                                value="${receipt.receiver}" />
                                                                                            nhận
                                                                                        </small>
                                                                                    </td>
                                                                                    <td><span
                                                                                            class="workflow-status${receipt.status == 'REJECTED' ? ' status-alert' : ''}">${receipt.status
                                                                                            == 'ACCEPTED' ? 'Đã nhận' :
                                                                                            'Từ chối'}</span>
                                                                                        <c:if
                                                                                            test="${not empty receipt.notes}">
                                                                                            <br><small>
                                                                                                <c:out
                                                                                                    value="${receipt.notes}" />
                                                                                            </small>
                                                                                        </c:if>
                                                                                    </td>
                                                                                </tr>
                                                                            </c:forEach>
                                                                        </tbody>
                                                                    </table>
                                                                </div>
                                                            </c:otherwise>
                                                        </c:choose>
                                                    </c:otherwise>
                                                </c:choose>
                                            </section>
                                        </c:if>
                                    </c:if>
                                    <script defer
                                        src="${pageContext.request.contextPath}/assets/js/select-search.js?v=6"></script>
                        </main>
                </body>

                </html>