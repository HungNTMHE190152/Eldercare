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
    <title>Đối soát tiền trước check-in | ElderCare</title>
    <%@ include file="stylesheet.jspf" %>
</head>
<body>
    <%@ include file="app-sidebar.jspf" %>
    <header class="site-header">
        <div class="shell header-inner">
            <%@ include file="brand.jspf" %>
            <a class="quiet-link" href="${pageContext.request.contextPath}/portal">← Khu vực Thu ngân</a>
            <form method="post" action="${pageContext.request.contextPath}/logout">
                <input type="hidden" name="csrf" value="${csrf}">
                <button class="button button-outline" type="submit">Đăng xuất</button>
            </form>
        </div>
    </header>
    <main class="shell portal">
        <div class="workflow-toolbar">
            <div><p class="eyebrow">Thu ngân · Tiếp nhận</p><h1>Đối soát tiền trước check-in</h1></div>
            <c:if test="${not empty entry}"><a class="quiet-link" href="${pageContext.request.contextPath}/admissions/payments">← Danh sách hồ sơ</a></c:if>
        </div>
        <c:if test="${not empty error}"><p class="error" role="alert"><c:out value="${error}"/></p></c:if>
        <c:if test="${not empty notice}"><p class="notice" role="status"><c:out value="${notice}"/></p></c:if>
        <c:choose>
            <c:when test="${empty entry}">
                <p>Chọn hồ sơ đã xác nhận hợp đồng để lập hóa đơn và ghi nhận các khoản thực nhận.</p>
                <div class="workflow-action">
                    <c:choose>
                        <c:when test="${empty requests}"><p class="workflow-card">Chưa có hồ sơ chờ check-in.</p></c:when>
                        <c:otherwise>
                            <div class="workflow-table-wrap">
                                <table class="workflow-table">
                                    <thead><tr><th scope="col">Hồ sơ</th><th scope="col">Người thân</th><th scope="col">Ngày tiếp nhận</th><th scope="col">Hợp đồng</th><th scope="col">Thanh toán</th><th scope="col">Thao tác</th></tr></thead>
                                    <tbody>
                                        <c:forEach items="${requests}" var="item">
                                            <tr>
                                                <th scope="row">#${item.id} · <c:out value="${item.elderly}"/></th>
                                                <td><c:out value="${item.family}"/></td>
                                                <td>${item.starts}</td>
                                                <td><c:out value="${item.contractCode}"/></td>
                                                <td>
                                                    <c:choose>
                                                        <c:when test="${item.invoiceCount == 0}">Chưa lập hóa đơn</c:when>
                                                        <c:when test="${item.invoiceCount > 1}">Cần kiểm tra (${item.invoiceCount} hóa đơn)</c:when>
                                                        <c:when test="${item.verified >= item.total and item.total > 0}">Đã thu đủ (<fmt:formatNumber value="${item.total}"/> ₫)</c:when>
                                                        <c:otherwise>Còn thiếu <fmt:formatNumber value="${item.total - item.verified}"/> ₫</c:otherwise>
                                                    </c:choose>
                                                </td>
                                                <td><a class="button button-outline button-compact" href="${pageContext.request.contextPath}/admissions/payments/${item.id}">Xem hồ sơ <span aria-hidden="true">→</span></a></td>
                                            </tr>
                                        </c:forEach>
                                    </tbody>
                                </table>
                            </div>
                            <%@ include file="pagination.jspf" %>
                        </c:otherwise>
                    </c:choose>
                </div>
            </c:when>
            <c:otherwise>
                <section class="workflow-card">
                    <h2>Hồ sơ #${entry.id} · <c:out value="${entry.elderly}"/></h2>
                    <dl class="workflow-facts">
                        <dt>Người thân</dt><dd><c:out value="${entry.family}"/></dd>
                        <dt>Mã hợp đồng</dt><dd><c:out value="${entry.contractCode}"/></dd>
                        <dt>Ngày tiếp nhận</dt><dd>${entry.starts}</dd>
                        <dt>Phí theo hợp đồng</dt>
                        <dd>Phòng <fmt:formatNumber value="${entry.roomRate}"/> ₫/tháng · Dịch vụ <fmt:formatNumber value="${entry.careRate}"/> ₫/tháng</dd>
                    </dl>
                </section>
                <c:choose>
                    <c:when test="${entry.invoice.conflict}">
                        <p class="error">Có nhiều hóa đơn trong tháng tiếp nhận. Kiểm tra lại dữ liệu trước khi đối soát.</p>
                    </c:when>
                    <c:when test="${empty entry.invoice}">
                        <form class="workflow-card workflow-action" method="post">
                            <h2>Lập hóa đơn ban đầu</h2>
                            <p>Nhập số tiền cần thu trước khi tiếp nhận theo thỏa thuận. Phí theo tháng ở trên dùng để đối chiếu.</p>
                            <input type="hidden" name="csrf" value="${csrf}">
                            <div class="workflow-fields">
                                <label>Tiền phòng cần thu (VND)<input name="room" inputmode="numeric" pattern="[0-9]{1,12}" maxlength="12" value="<c:out value='${param.room}'/>" required></label>
                                <label>Tiền dịch vụ cần thu (VND)<input name="care" inputmode="numeric" pattern="[0-9]{1,12}" maxlength="12" value="<c:out value='${param.care}' default='0'/>" required></label>
                            </div>
                            <button class="button" name="action" value="issue">Lập hóa đơn</button>
                        </form>
                    </c:when>
                    <c:otherwise>
                        <section class="workflow-card workflow-action">
                            <h2>Hóa đơn <c:out value="${entry.invoice.code}"/></h2>
                            <dl class="workflow-facts">
                                <dt>Mã chuyển khoản SePay</dt><dd><code class="sepay-code-pill"><c:out value="${entry.invoice.paymentCode}"/></code></dd>
                                <dt>Phải thanh toán</dt><dd><fmt:formatNumber value="${entry.invoice.total}"/> ₫</dd>
                                <dt>Đã xác minh</dt><dd><fmt:formatNumber value="${entry.invoice.verified}"/> ₫</dd>
                                <dt>Còn thiếu</dt><dd><fmt:formatNumber value="${entry.invoice.balance > 0 ? entry.invoice.balance : 0}"/> ₫</dd>
                            </dl>
                            <c:if test="${entry.invoice.paid}"><p class="notice">Đã thanh toán đủ. Bộ phận Tiếp nhận có thể tiếp tục check-in khi người cao tuổi đến.</p></c:if>
                            <c:if test="${not entry.invoice.collectible}"><p class="error">Hóa đơn này không đủ điều kiện để ghi nhận thanh toán.</p></c:if>
                            <c:if test="${not empty entry.payments}">
                                <ul class="workflow-services">
                                    <c:forEach items="${entry.payments}" var="payment">
                                        <li>
                                            <span><c:out value="${payment.code}"/> · ${payment.method == 'CASH' ? 'Tiền mặt' : fn:startsWith(payment.code, 'SEPAYPG-') ? 'Cổng SePay' : fn:startsWith(payment.code, 'SEPAY-') ? 'Chuyển khoản SePay' : 'Chuyển khoản'} · <fmt:formatDate value="${payment.verified}" pattern="dd/MM/yyyy HH:mm"/></span>
                                            <strong><fmt:formatNumber value="${payment.amount}"/> ₫</strong>
                                        </li>
                                    </c:forEach>
                                </ul>
                            </c:if>
                        </section>

                        <c:if test="${entry.invoice.collectible and not entry.invoice.paid}">
                            <section class="workflow-card workflow-action">
                                <h2>Thu tiền tự động qua SePay</h2>
                                <c:if test="${entry.sepayGatewayConfigured}">
                                    <p class="workflow-hint">Cổng thanh toán SePay (<code><c:out value="${entry.sepayEnv}"/></code>) đã bật cho người thân thanh toán trực tuyến tại trang chi tiết hồ sơ.</p>
                                </c:if>
                                <c:choose>
                                    <c:when test="${entry.sepayConfigured and not empty entry.invoice.qrUrl}">
                                        <div class="sepay-layout">
                                            <div class="sepay-qr-box">
                                                <img class="sepay-qr-img" src="${fn:escapeXml(entry.invoice.qrUrl)}" alt="Mã VietQR SePay ${fn:escapeXml(entry.invoice.paymentCode)}">
                                            </div>
                                            <div>
                                                <dl class="workflow-facts">
                                                    <dt>Ngân hàng</dt><dd><c:out value="${entry.sepayBank}"/></dd>
                                                    <dt>Số tài khoản</dt><dd><c:out value="${entry.sepayAccount}"/></dd>
                                                    <c:if test="${not empty entry.sepayAccountName}"><dt>Chủ tài khoản</dt><dd><c:out value="${entry.sepayAccountName}"/></dd></c:if>
                                                    <dt>Số tiền</dt><dd><strong><fmt:formatNumber value="${entry.invoice.balance}"/> ₫</strong></dd>
                                                    <dt>Nội dung CK</dt><dd><code class="sepay-code-pill"><c:out value="${entry.invoice.paymentCode}"/></code></dd>
                                                </dl>
                                                <p class="workflow-hint">Khi người thân quét mã thanh toán, SePay tự động gọi Webhook hoặc Thu ngân có thể bấm đồng bộ bên dưới.</p>
                                            </div>
                                        </div>
                                    </c:when>
                                    <c:when test="${not entry.sepayGatewayConfigured}">
                                        <p class="workflow-hint">Cấu hình <code>SEPAY_MERCHANT_ID</code> &amp; <code>SEPAY_SECRET_KEY</code> (Cổng thanh toán) hoặc <code>SEPAY_BANK</code> &amp; <code>SEPAY_ACCOUNT</code> (VietQR trực tiếp) trong <code>.env</code>.</p>
                                    </c:when>
                                </c:choose>
                                <c:choose>
                                    <c:when test="${entry.sepaySyncConfigured}">
                                        <form method="post" class="actions">
                                            <input type="hidden" name="csrf" value="${csrf}">
                                            <button class="button button-outline" type="submit" name="action" value="syncSepay">Kiểm tra giao dịch SePay ngay</button>
                                        </form>
                                    </c:when>
                                    <c:otherwise>
                                        <p class="workflow-hint">IPN / Webhook nhận giao dịch tại <code>/webhooks/sepay</code>.</p>
                                    </c:otherwise>
                                </c:choose>
                            </section>

                            <form class="workflow-card workflow-action" method="post">
                                <h2>Ghi nhận khoản đã nhận (thủ công)</h2>
                                <p>Đối chiếu chứng từ nhận tiền trước khi lưu nếu thu tiền mặt hoặc chuyển khoản ngoài SePay.</p>
                                <input type="hidden" name="csrf" value="${csrf}">
                                <div class="workflow-fields">
                                    <label>Số tiền thực nhận (VND)<input name="amount" inputmode="numeric" pattern="[0-9]{1,12}" maxlength="12" value="<c:out value='${param.amount}'/>" required></label>
                                    <label>Phương thức<select name="method" required>
                                        <option value="BANK_TRANSFER" ${param.method == 'BANK_TRANSFER' ? 'selected' : ''}>Chuyển khoản</option>
                                        <option value="CASH" ${param.method == 'CASH' ? 'selected' : ''}>Tiền mặt</option>
                                    </select></label>
                                    <label class="workflow-wide">Mã giao dịch hoặc số phiếu thu<input name="reference" maxlength="100" value="<c:out value='${param.reference}'/>" required></label>
                                </div>
                                <label class="workflow-check"><input type="checkbox" name="verified" value="yes" required> Đã đối chiếu và xác nhận khoản tiền thực nhận</label>
                                <button class="button" name="action" value="record">Xác minh khoản thanh toán</button>
                            </form>
                        </c:if>

                        <c:if test="${not empty entry.sepayLogs}">
                            <section class="workflow-card workflow-action">
                                <h2>Nhật ký đối soát SePay</h2>
                                <ul class="workflow-services">
                                    <c:forEach items="${entry.sepayLogs}" var="logItem">
                                        <li>
                                            <span>#${logItem.txId} · <c:out value="${logItem.gateway}" default="Bank"/> · <c:out value="${logItem.outcome}"/> · <c:out value="${logItem.detail}"/></span>
                                            <strong><fmt:formatNumber value="${logItem.amount}"/> ₫</strong>
                                        </li>
                                    </c:forEach>
                                </ul>
                            </section>
                        </c:if>
                    </c:otherwise>
                </c:choose>
            </c:otherwise>
        </c:choose>
    </main>
    <c:if test="${not empty entry.invoice and entry.invoice.collectible and not entry.invoice.paid and entry.sepayConfigured}">
        <script>
            (function () {
                var statusUrl = '${pageContext.request.contextPath}/admissions/payments/${entry.id}?format=json';
                var initialVerified = Number('${entry.invoice.verified}');
                var poll = setInterval(function () {
                    fetch(statusUrl, { cache: 'no-store' })
                        .then(function (r) { return r.ok ? r.json() : null; })
                        .then(function (data) {
                            if (data && data.hasInvoice && (data.paid || Number(data.verified) !== initialVerified)) {
                                clearInterval(poll);
                                window.location.reload();
                            }
                        })
                        .catch(function () {});
                }, 4000);
            })();
        </script>
    </c:if>
</body>
</html>
