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
<body>
    <%@ include file="admission-header.jspf" %>
    <main class="shell portal">
        <div class="workflow-toolbar">
            <div>
                <p class="eyebrow">Thanh toán trực tuyến · SePay</p>
                <h1>Thanh toán lưu trú · <c:out value="${entry.elderly}"/></h1>
            </div>
            <a class="quiet-link" href="${pageContext.request.contextPath}/admissions/${entry.id}">← Chi tiết hồ sơ</a>
        </div>

        <c:if test="${not empty error}"><p class="error" role="alert"><c:out value="${error}"/></p></c:if>
        <c:if test="${not empty notice}"><p class="notice" role="status"><c:out value="${notice}"/></p></c:if>

        <c:choose>
            <c:when test="${entry.invoice.conflict}">
                <p class="error">Có nhiều hóa đơn trong tháng tiếp nhận. Vui lòng liên hệ Thu ngân kiểm tra lại trước khi chuyển khoản.</p>
            </c:when>
            <c:when test="${empty entry.invoice}">
                <section class="workflow-card">
                    <h2>Chưa có hóa đơn ban đầu</h2>
                    <p>Hóa đơn ban đầu chưa được Thu ngân lập. Sau khi Thu ngân phát hành hóa đơn, bạn có thể thanh toán trực tuyến qua SePay tại đây.</p>
                </section>
            </c:when>
            <c:otherwise>
                <section class="workflow-card">
                    <h2>Hóa đơn <c:out value="${entry.invoice.code}"/></h2>
                    <dl class="workflow-facts">
                        <dt>Hợp đồng</dt><dd><c:out value="${entry.contractCode}"/></dd>
                        <dt>Mã thanh toán</dt><dd><code class="sepay-code-pill"><c:out value="${entry.invoice.paymentCode}"/></code></dd>
                        <dt>Phải thanh toán</dt><dd><fmt:formatNumber value="${entry.invoice.total}"/> ₫</dd>
                        <dt>Đã xác minh</dt><dd id="sepay-verified"><fmt:formatNumber value="${entry.invoice.verified}"/> ₫</dd>
                        <dt>Còn thiếu</dt><dd id="sepay-balance"><fmt:formatNumber value="${entry.invoice.balance > 0 ? entry.invoice.balance : 0}"/> ₫</dd>
                    </dl>
                    <c:choose>
                        <c:when test="${entry.invoice.paid}">
                            <p class="notice" id="sepay-status-banner">Đã xác minh thanh toán đủ. Bộ phận Tiếp nhận có thể làm thủ tục tiếp nhận vào ở khi người cao tuổi đến trung tâm.</p>
                        </c:when>
                        <c:when test="${not entry.invoice.collectible}">
                            <p class="error">Hóa đơn này hiện không ở trạng thái cho phép thanh toán.</p>
                        </c:when>
                    </c:choose>
                </section>

                <c:if test="${entry.invoice.collectible and not entry.invoice.paid}">
                    <c:if test="${entry.sepayGatewayConfigured and not empty pgFields}">
                        <section class="workflow-card workflow-action">
                            <div class="sepay-copy-inline">
                                <h2>Cổng thanh toán SePay</h2>
                                <c:if test="${entry.sepayEnv == 'sandbox'}"><span class="workflow-status">Sandbox</span></c:if>
                            </div>
                            <p>Chuyển sang trang thanh toán của SePay để quét mã VietQR, chuyển khoản ngân hàng hoặc thanh toán thẻ. Sau khi hoàn tất, hệ thống tự động đối soát hóa đơn.</p>
                            <dl class="workflow-facts">
                                <dt>Mã đơn hàng</dt><dd><code class="sepay-code-pill"><c:out value="${pgOrderInvoice}"/></code></dd>
                                <dt>Số tiền</dt><dd><strong><fmt:formatNumber value="${entry.invoice.balance}"/> ₫</strong></dd>
                            </dl>
                            <div class="actions">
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
                        <div class="sepay-layout workflow-action">
                            <section class="workflow-card sepay-qr-box">
                                <h2>Quét mã VietQR</h2>
                                <img id="sepay-qr-img" class="sepay-qr-img" src="${fn:escapeXml(entry.invoice.qrUrl)}" alt="Mã VietQR thanh toán SePay cho hóa đơn ${fn:escapeXml(entry.invoice.paymentCode)}">
                                <p class="workflow-hint">Mở ứng dụng ngân hàng và quét mã. Số tiền và nội dung chuyển khoản được điền sẵn.</p>
                            </section>
                            <section class="workflow-card">
                                <h2>Chuyển khoản trực tiếp</h2>
                                <dl class="workflow-facts">
                                    <dt>Ngân hàng</dt><dd><c:out value="${entry.sepayBank}"/></dd>
                                    <dt>Số tài khoản</dt>
                                    <dd class="sepay-copy-inline">
                                        <span><c:out value="${entry.sepayAccount}"/></span>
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
                                <p class="notice sepay-live-note" id="sepay-live-state">
                                    <span class="sepay-live-dot" aria-hidden="true"></span>
                                    Giữ nguyên nội dung <strong><c:out value="${entry.invoice.paymentCode}"/></strong> để hệ thống đối soát tự động. Trang tự kiểm tra mỗi 3 giây.
                                </p>
                                <form method="post" class="actions">
                                    <input type="hidden" name="csrf" value="${csrf}">
                                    <button class="button" type="submit" name="action" value="sync">Tôi đã chuyển khoản · Kiểm tra ngay</button>
                                </form>
                            </section>
                        </div>
                    </c:if>

                    <c:if test="${not entry.sepayGatewayConfigured and not entry.sepayConfigured}">
                        <p class="notice workflow-action">Thanh toán online qua SePay chưa được cấu hình (<code>SEPAY_MERCHANT_ID</code> / <code>SEPAY_SECRET_KEY</code>). Vui lòng liên hệ Thu ngân để được hướng dẫn thanh toán.</p>
                    </c:if>
                </c:if>

                <c:if test="${not empty entry.payments}">
                    <section class="workflow-card workflow-action">
                        <h2>Các khoản đã ghi nhận</h2>
                        <ul class="workflow-services">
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
