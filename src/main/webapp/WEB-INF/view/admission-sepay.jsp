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
    <title>Thanh toán · <c:out value="${entry.elderly}"/> | ElderCare</title>
    <%@ include file="stylesheet.jspf" %>
</head>
<body class="adm-body" id="top">
    <%@ include file="admission-header.jspf" %>
    <main class="shell adm-main">
        <section class="adm-page-head">
            <div>
                <p class="eyebrow">Thanh toán trực tuyến · SePay</p>
                <h1>Hồ sơ <c:out value="${entry.admissionCode}" default="HS-${entry.id}"/> · <c:out value="${entry.elderly}"/></h1>
                <p class="adm-page-sub">
                    ${entry.invoiceKind == 'TRANSFER'
                        ? 'Thanh toán hóa đơn chênh lệch nâng cấp phòng theo số ngày còn lại để hệ thống hoàn tất đổi phòng.'
                        : 'Thanh toán hóa đơn tháng đầu để hoàn tất điều kiện tiếp nhận vào ở cho người cao tuổi.'}
                </p>
            </div>
            <div class="adm-head-actions">
                <c:if test="${not empty entry.invoice and not entry.invoice.conflict}">
                    <c:set var="trSuffix" value="${entry.invoiceKind == 'TRANSFER' ? '?transfer=1' : ''}"/>
                    <c:set var="trDlSuffix" value="${entry.invoiceKind == 'TRANSFER' ? '?transfer=1&download=1' : '?download=1'}"/>
                    <a class="button button-outline" href="${pageContext.request.contextPath}/admissions/${entry.id}/payment-pdf${trSuffix}" target="_blank" rel="noopener">Xem Hóa đơn (PDF)</a>
                    <a class="button button-outline" href="${pageContext.request.contextPath}/admissions/${entry.id}/payment-pdf${trDlSuffix}">Tải PDF</a>
                </c:if>
                <a class="button button-outline" href="${pageContext.request.contextPath}/admissions/${entry.id}">← Chi tiết hồ sơ</a>
            </div>
        </section>

        <c:if test="${not empty error}"><p class="adm-callout adm-callout--error" role="alert"><c:out value="${error}"/></p></c:if>
        <c:if test="${not empty notice}"><p class="adm-callout adm-callout--ok" role="status"><c:out value="${notice}"/></p></c:if>

        <c:choose>
            <c:when test="${entry.invoice.conflict}">
                <p class="adm-callout adm-callout--error">Có nhiều hóa đơn trong tháng tiếp nhận. Vui lòng liên hệ Thu ngân kiểm tra lại trước khi chuyển khoản.</p>
            </c:when>
            <c:when test="${empty entry.invoice}">
                <section class="adm-card" style="margin-top:1.15rem;">
                    <div class="adm-card-head"><h2>Chưa có hóa đơn ban đầu</h2></div>
                    <p class="adm-action-lead">Hóa đơn ban đầu chưa được phát hành. Vui lòng xác nhận hợp đồng hoặc liên hệ Thu ngân.</p>
                </section>
            </c:when>
            <c:otherwise>
                <section class="adm-card" style="margin-top:1.15rem;">
                    <div class="adm-card-head">
                        <h2>Hóa đơn <span title="${fn:escapeXml(entry.invoice.code)}"><c:out value="${entry.invoice.shortCode}" default="${entry.invoice.code}"/></span></h2>
                        <span class="status-badge status-badge--${entry.invoice.paid ? 'success' : 'amber'}">${entry.invoice.paid ? 'Đã thanh toán đủ' : 'Chờ thanh toán'}</span>
                    </div>
                    <div class="adm-kpi-grid">
                        <div class="adm-kpi"><span>Tổng hóa đơn</span><strong><fmt:formatNumber value="${entry.invoice.total}"/> ₫</strong></div>
                        <div class="adm-kpi adm-kpi--accent"><span>Đã xác minh</span><strong id="sepay-verified"><fmt:formatNumber value="${entry.invoice.verified}"/> ₫</strong></div>
                        <div class="adm-kpi ${entry.invoice.balance > 0 ? 'adm-kpi--warn' : 'adm-kpi--accent'}"><span>Còn cần thanh toán</span><strong id="sepay-balance"><fmt:formatNumber value="${entry.invoice.balance > 0 ? entry.invoice.balance : 0}"/> ₫</strong></div>
                    </div>
                    <dl class="workflow-facts">
                        <dt>Hợp đồng</dt><dd title="${fn:escapeXml(entry.contractCode)}"><c:out value="${entry.contractShortCode}" default="${entry.contractCode}"/></dd>
                        <dt>Mã thanh toán</dt><dd><code class="sepay-code-pill"><c:out value="${entry.invoice.paymentCode}"/></code></dd>
                    </dl>
                    <c:choose>
                        <c:when test="${entry.invoiceKind == 'TRANSFER' and not empty entry.transfer}">
                            <div class="adm-quote-card adm-quote-card--warn" style="margin-top:.85rem;">
                                <div class="adm-quote-head">
                                    <span>So sánh phòng &amp; chi tiết tính tiền nâng cấp</span>
                                    <span>${entry.transfer.status == 'APPROVED' ? 'Đã hoàn tất đổi phòng' : 'Giữ giường chờ thanh toán'}</span>
                                </div>
                                <div class="adm-quote-vs">
                                    <div class="adm-quote-side">
                                        <small>${entry.transfer.status == 'APPROVED' ? 'Phòng cũ (trước đổi)' : 'Phòng hiện tại'}</small>
                                        <strong><c:out value="${entry.transfer.currentRoomTypeName}" default="Phòng hiện tại"/></strong>
                                        <c:if test="${not empty entry.transfer.currentBedLabel}"><span style="color:#64748b; font-weight:500;"><c:out value="${entry.transfer.currentBedLabel}"/></span></c:if>
                                        <span><fmt:formatNumber value="${not empty entry.transfer.currentMonthlyPrice ? entry.transfer.currentMonthlyPrice : entry.roomRate}"/> ₫ / tháng</span>
                                    </div>
                                    <div class="adm-quote-arrow" aria-hidden="true">→</div>
                                    <div class="adm-quote-side adm-quote-side--new">
                                        <small>${entry.transfer.status == 'APPROVED' ? 'Phòng mới (đã chuyển)' : 'Phòng mới nâng cấp'}</small>
                                        <strong><c:out value="${entry.transfer.targetRoomTypeName}"/></strong>
                                        <c:if test="${not empty entry.transfer.targetBedLabel}"><span style="color:#b45309; font-weight:600;"><c:out value="${entry.transfer.targetBedLabel}"/></span></c:if>
                                        <span><fmt:formatNumber value="${entry.transfer.targetMonthlyPrice}"/> ₫ / tháng</span>
                                    </div>
                                </div>
                                <div class="adm-quote-rows">
                                    <c:if test="${not empty entry.transfer.targetMonthlyPrice and not empty entry.transfer.currentMonthlyPrice and entry.transfer.targetMonthlyPrice > entry.transfer.currentMonthlyPrice}">
                                        <div class="adm-quote-row"><span>Chênh lệch theo tháng</span><strong>+<fmt:formatNumber value="${entry.transfer.targetMonthlyPrice - entry.transfer.currentMonthlyPrice}"/> ₫ / tháng</strong></div>
                                    </c:if>
                                    <div class="adm-quote-row"><span>Chênh lệch tiền phòng (theo số ngày còn lại)</span><strong><fmt:formatNumber value="${entry.invoice.roomFee}"/> ₫</strong></div>
                                    <div class="adm-quote-row"><span>Thuế VAT (10%)</span><strong><fmt:formatNumber value="${entry.invoice.vatFee}"/> ₫</strong></div>
                                    <div class="adm-quote-row adm-quote-row--total"><span>Tổng cần thanh toán để đổi phòng</span><strong><fmt:formatNumber value="${entry.invoice.total}"/> ₫</strong></div>
                                </div>
                            </div>
                        </c:when>
                        <c:when test="${not empty entry.invoice.vatFee and entry.invoice.vatFee > 0}">
                            <div class="adm-quote-card" style="margin-top:.85rem;">
                                <div class="adm-quote-rows" style="border-top:0;">
                                    <div class="adm-quote-row"><span>Tiền phòng tháng đầu</span><strong><fmt:formatNumber value="${entry.invoice.roomFee}"/> ₫</strong></div>
                                    <c:if test="${entry.invoice.careFee > 0}">
                                        <div class="adm-quote-row"><span>Dịch vụ kèm theo</span><strong><fmt:formatNumber value="${entry.invoice.careFee}"/> ₫</strong></div>
                                    </c:if>
                                    <div class="adm-quote-row"><span>Thuế VAT (10%)</span><strong><fmt:formatNumber value="${entry.invoice.vatFee}"/> ₫</strong></div>
                                    <div class="adm-quote-row adm-quote-row--total"><span>Tổng cộng</span><strong><fmt:formatNumber value="${entry.invoice.total}"/> ₫</strong></div>
                                </div>
                            </div>
                        </c:when>
                    </c:choose>
                    <c:choose>
                        <c:when test="${entry.invoice.paid}">
                            <p class="adm-callout adm-callout--ok" id="sepay-status-banner">
                                ${entry.invoiceKind == 'TRANSFER'
                                    ? 'Đã thanh toán đủ phí nâng cấp và hệ thống đã hoàn tất chuyển sang phòng mới.'
                                    : 'Đã xác minh thanh toán đủ. Bộ phận Tiếp nhận có thể làm thủ tục tiếp nhận vào ở khi người cao tuổi đến trung tâm.'}
                            </p>
                            <div class="actions" style="margin-top:.75rem;">
                                <c:set var="paidPdfUrl" value="${pageContext.request.contextPath}/admissions/${entry.id}/payment-pdf${entry.invoiceKind == 'TRANSFER' ? '?transfer=1' : ''}"/>
                                <c:set var="paidDlUrl" value="${pageContext.request.contextPath}/admissions/${entry.id}/payment-pdf${entry.invoiceKind == 'TRANSFER' ? '?transfer=1&download=1' : '?download=1'}"/>
                                <a class="button" href="${paidPdfUrl}" target="_blank" rel="noopener">Xem Biên nhận thanh toán (PDF)</a>
                                <a class="button button-outline" href="${paidDlUrl}">Tải PDF</a>
                            </div>
                        </c:when>
                        <c:when test="${not entry.invoice.collectible}">
                            <p class="adm-callout adm-callout--error">Hóa đơn này hiện không ở trạng thái cho phép thanh toán.</p>
                        </c:when>
                    </c:choose>
                </section>

                <c:if test="${entry.invoice.collectible and not entry.invoice.paid}">
                    <c:if test="${entry.sepayGatewayConfigured and not empty pgFields}">
                        <section class="adm-card adm-action-card" style="margin-top:1.15rem;">
                            <div class="adm-card-head">
                                <h2>Cổng thanh toán SePay</h2>
                                <c:if test="${entry.sepayEnv == 'sandbox'}"><span class="status-badge status-badge--teal">Sandbox</span></c:if>
                            </div>
                            <p class="adm-action-lead">Chuyển sang trang thanh toán bảo mật của SePay để quét VietQR, chuyển khoản ngân hàng hoặc thẻ. Hệ thống tự động gạch nợ ngay sau khi hoàn tất.</p>
                            <dl class="workflow-facts">
                                <dt>Mã đơn hàng</dt><dd><code class="sepay-code-pill"><c:out value="${pgOrderInvoice}"/></code></dd>
                                <dt>Số tiền</dt><dd><strong><fmt:formatNumber value="${entry.invoice.balance}"/> ₫</strong></dd>
                            </dl>
                            <div class="actions" style="margin-top:1rem;">
                                <form method="post" action="${fn:escapeXml(pgCheckoutUrl)}">
                                    <c:forEach items="${pgFields}" var="field">
                                        <input type="hidden" name="${fn:escapeXml(field.key)}" value="${fn:escapeXml(field.value)}">
                                    </c:forEach>
                                    <button class="button" type="submit">
                                        Thanh toán qua Cổng SePay${entry.sepayEnv == 'sandbox' ? ' (Sandbox)' : ''}
                                    </button>
                                </form>
                                <form method="post">
                                    <input type="hidden" name="csrf" value="${csrf}">
                                    <button class="button button-outline" type="submit" name="action" value="sync">Kiểm tra trạng thái thanh toán</button>
                                </form>
                            </div>
                        </section>
                    </c:if>

                    <c:if test="${entry.sepayConfigured and not empty entry.invoice.qrUrl}">
                        <div class="sepay-layout" style="margin-top:1.15rem;">
                            <section class="adm-card sepay-qr-box">
                                <div class="adm-card-head" style="justify-content:center;"><h2>Quét mã VietQR</h2></div>
                                <img id="sepay-qr-img" class="sepay-qr-img" src="${fn:escapeXml(entry.invoice.qrUrl)}" alt="Mã VietQR thanh toán SePay cho hóa đơn ${fn:escapeXml(entry.invoice.paymentCode)}">
                                <p class="workflow-hint">Mở ứng dụng ngân hàng và quét mã. Số tiền và nội dung chuyển khoản được điền sẵn.</p>
                            </section>
                            <section class="adm-card">
                                <div class="adm-card-head"><h2>Chuyển khoản trực tiếp</h2></div>
                                <dl class="workflow-facts" style="margin-top:0;">
                                    <dt>Ngân hàng</dt><dd><c:out value="${entry.sepayBank}"/></dd>
                                    <dt>Số tài khoản</dt>
                                    <dd class="sepay-copy-inline">
                                        <strong><c:out value="${entry.sepayAccount}"/></strong>
                                        <button type="button" class="button button-outline sepay-copy-btn" data-copy="${fn:escapeXml(entry.sepayAccount)}">Sao chép</button>
                                    </dd>
                                    <c:if test="${not empty entry.sepayAccountName}">
                                        <dt>Chủ tài khoản</dt><dd><c:out value="${entry.sepayAccountName}"/></dd>
                                    </c:if>
                                    <dt>Số tiền</dt>
                                    <dd class="sepay-copy-inline">
                                        <strong><fmt:formatNumber value="${entry.invoice.balance}"/> ₫</strong>
                                        <button type="button" class="button button-outline sepay-copy-btn" data-copy="<fmt:formatNumber value='${entry.invoice.balance}' groupingUsed='false' maxFractionDigits='0'/>">Sao chép</button>
                                    </dd>
                                    <dt>Nội dung CK</dt>
                                    <dd class="sepay-copy-inline">
                                        <code class="sepay-code-pill"><c:out value="${entry.invoice.paymentCode}"/></code>
                                        <button type="button" class="button button-outline sepay-copy-btn" data-copy="${fn:escapeXml(entry.invoice.paymentCode)}">Sao chép</button>
                                    </dd>
                                </dl>
                                <p class="adm-callout adm-callout--ok sepay-live-note" id="sepay-live-state">
                                    <span class="sepay-live-dot" aria-hidden="true"></span>
                                    <span>Giữ nguyên nội dung <strong><c:out value="${entry.invoice.paymentCode}"/></strong> để hệ thống đối soát tự động (kiểm tra mỗi 3 giây).</span>
                                </p>
                                <form method="post" class="actions" style="margin-top:1rem;">
                                    <input type="hidden" name="csrf" value="${csrf}">
                                    <button class="button" type="submit" name="action" value="sync">Tôi đã chuyển khoản · Kiểm tra ngay</button>
                                </form>
                            </section>
                        </div>
                    </c:if>

                    <c:if test="${not entry.sepayGatewayConfigured and not entry.sepayConfigured}">
                        <p class="adm-callout adm-callout--warn">Thanh toán online qua SePay chưa được cấu hình (<code>SEPAY_MERCHANT_ID</code> / <code>SEPAY_SECRET_KEY</code>). Vui lòng liên hệ Thu ngân để được hướng dẫn thanh toán.</p>
                    </c:if>
                </c:if>

                <c:if test="${not empty entry.payments}">
                    <section class="adm-card" style="margin-top:1.15rem;">
                        <div class="adm-card-head"><h2>Các khoản đã ghi nhận</h2></div>
                        <ul class="workflow-services" style="margin-top:0;">
                            <c:forEach items="${entry.payments}" var="payment">
                                <li>
                                    <span>
                                        <c:out value="${payment.code}"/> ·
                                        ${payment.method == 'CASH' ? 'Tiền mặt' : fn:startsWith(payment.code, 'SEPAYPG-') ? 'Cổng SePay' : fn:startsWith(payment.code, 'SEPAY-') ? 'Chuyển khoản SePay' : 'Chuyển khoản'} ·
                                        <fmt:formatDate value="${payment.verified}" pattern="dd/MM/yyyy HH:mm"/>
                                    </span>
                                    <strong><fmt:formatNumber value="${payment.amount}"/> ₫</strong>
                                </li>
                            </c:forEach>
                        </ul>
                    </section>
                </c:if>
            </c:otherwise>
        </c:choose>
    </main>
    <%@ include file="admission-footer.jspf" %>

    <script>
        document.querySelectorAll('.sepay-copy-btn').forEach(function (btn) {
            btn.addEventListener('click', function () {
                var value = btn.getAttribute('data-copy');
                if (!value || !navigator.clipboard) {
                    return;
                }
                navigator.clipboard.writeText(value).then(function () {
                    var original = btn.textContent;
                    btn.textContent = 'Đã chép';
                    setTimeout(function () { btn.textContent = original; }, 1600);
                });
            });
        });
    </script>
    <c:if test="${not empty entry.invoice and entry.invoice.collectible and not entry.invoice.paid}">
        <script>
            (function () {
                var statusUrl = '${pageContext.request.contextPath}/admissions/${entry.id}/payment-status';
                var initialVerified = Number('${entry.invoice.verified}');
                var poll = setInterval(function () {
                    fetch(statusUrl, { cache: 'no-store' })
                        .then(function (r) { return r.ok ? r.json() : null; })
                        .then(function (data) {
                            if (!data || !data.hasInvoice) {
                                return;
                            }
                            if (data.paid || Number(data.verified) !== initialVerified) {
                                clearInterval(poll);
                                window.location.reload();
                            }
                        })
                        .catch(function () {});
                }, 3000);
            })();
        </script>
    </c:if>
</body>
</html>
