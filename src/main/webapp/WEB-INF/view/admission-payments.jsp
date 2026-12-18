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
    <title>Đối soát tiền trước khi vào ở | ElderCare</title>
    <%@ include file="stylesheet.jspf" %>
</head>
<body class="adm-body" id="top">
    <%@ include file="admission-header.jspf" %>

    <main class="shell adm-main">
        <section class="adm-page-head">
            <div>
                <p class="eyebrow">Thu ngân · Tiếp nhận</p>
                <h1>${empty entry ? 'Đối soát tiền trước khi vào ở' : 'Đối soát hồ sơ #'}${empty entry ? '' : entry.id}</h1>
                <p class="adm-page-sub">${empty entry ? 'Chọn hồ sơ đã xác nhận hợp đồng để kiểm tra hóa đơn đầu kỳ, đối soát SePay hoặc ghi nhận thu trực tiếp.' : entry.elderly}</p>
            </div>
            <c:if test="${not empty entry}">
                <div class="adm-head-actions">
                    <a class="button button-outline" href="${pageContext.request.contextPath}/admissions/payments/${entry.id}/contract-pdf" target="_blank" rel="noopener"
                       data-pdf-preview="${pageContext.request.contextPath}/admissions/payments/${entry.id}/contract-pdf" data-doc-image="false" data-pdf-title="Hợp đồng lưu trú (PDF)">Hợp đồng (PDF)</a>
                    <c:if test="${not empty entry.invoice and not entry.invoice.conflict}">
                        <a class="button button-outline" href="${pageContext.request.contextPath}/admissions/payments/${entry.id}/invoice-pdf" target="_blank" rel="noopener"
                           data-pdf-preview="${pageContext.request.contextPath}/admissions/payments/${entry.id}/invoice-pdf" data-doc-image="false" data-pdf-title="Hóa đơn &amp; Biên nhận thanh toán (PDF)">Hóa đơn (PDF)</a>
                        <a class="button button-outline" href="${pageContext.request.contextPath}/admissions/payments/${entry.id}/invoice-pdf?download=1">Tải Hóa đơn PDF</a>
                    </c:if>
                    <a class="button button-outline" href="${pageContext.request.contextPath}/admissions/payments">← Danh sách hồ sơ</a>
                </div>
            </c:if>
        </section>
        <c:if test="${not empty entry}">
            <div class="adm-print-header">
                <div>
                    <strong>ELDERCARE CENTER</strong>
                    <span>HÓA ĐƠN &amp; BIÊN NHẬN THANH TOÁN ĐẦU KỲ · HỒ SƠ <c:out value="${entry.admissionCode}" default="HS-${entry.id}"/></span>
                </div>
                <div class="adm-print-meta">
                    <c:if test="${not empty entry.invoice.shortCode}"><span>Mã HĐơn: ${entry.invoice.shortCode}</span></c:if>
                    <c:if test="${not empty entry.contractShortCode}"><span>Hợp đồng: ${entry.contractShortCode}</span></c:if>
                </div>
            </div>
        </c:if>

        <c:if test="${not empty error}"><p class="adm-callout adm-callout--error" role="alert"><c:out value="${error}"/></p></c:if>
        <c:if test="${not empty notice}"><p class="adm-callout adm-callout--ok" role="status"><c:out value="${notice}"/></p></c:if>

        <c:choose>
            <c:when test="${empty entry}">
                <c:choose>
                    <c:when test="${empty requests}">
                        <div class="adm-empty-card">Chưa có hồ sơ nào đã xác nhận hợp đồng và đang chờ đối soát trước khi vào ở.</div>
                    </c:when>
                    <c:otherwise>
                        <div class="adm-table-wrap">
                            <table class="adm-table">
                                <thead>
                                    <tr>
                                        <th scope="col">Hồ sơ &amp; Cư dân</th>
                                        <th scope="col">Người thân</th>
                                        <th scope="col">Ngày tiếp nhận</th>
                                        <th scope="col">Hợp đồng</th>
                                        <th scope="col">Trạng thái thanh toán</th>
                                        <th scope="col">Thao tác</th>
                                    </tr>
                                </thead>
                                <tbody>
                                    <c:forEach items="${requests}" var="item">
                                        <tr>
                                            <td>
                                                <div class="adm-cell-head">
                                                    <span class="adm-id-chip"><c:out value="${item.admissionCode}" default="HS-${item.id}"/></span>
                                                    <a class="adm-cell-name" href="${pageContext.request.contextPath}/admissions/payments/${item.id}"><c:out value="${item.elderly}"/></a>
                                                    <c:if test="${item.invoiceKind == 'TRANSFER'}"><span class="status-badge status-badge--teal">Đổi phòng</span></c:if>
                                                </div>
                                            </td>
                                            <td><c:out value="${item.familyClean}" default="${item.family}"/></td>
                                            <td><c:out value="${item.startsVi}" default="${item.starts}"/></td>
                                            <td><code class="sepay-code-pill" title="${fn:escapeXml(item.contractCode)}"><c:out value="${item.contractShortCode}" default="${item.contractCode}"/></code></td>
                                            <td>
                                                <c:choose>
                                                    <c:when test="${item.invoiceCount == 0}"><span class="status-badge status-badge--neutral">Chưa lập hóa đơn</span></c:when>
                                                    <c:when test="${item.invoiceCount > 1}"><span class="status-badge status-badge--danger">Cần kiểm tra (${item.invoiceCount} hóa đơn)</span></c:when>
                                                    <c:when test="${item.verified >= item.total and item.total > 0}"><span class="status-badge status-badge--success">Đã thu đủ · <fmt:formatNumber value="${item.total}"/> ₫</span></c:when>
                                                    <c:otherwise><span class="status-badge status-badge--amber">Còn thiếu <fmt:formatNumber value="${item.total - item.verified}"/> ₫</span></c:otherwise>
                                                </c:choose>
                                            </td>
                                            <td>
                                                <a class="adm-row-action" href="${pageContext.request.contextPath}/admissions/payments/${item.id}">
                                                    Đối soát
                                                    <svg class="adm-icon adm-icon--sm" viewBox="0 0 24 24" aria-hidden="true"><path d="M5 12h14M13 6l6 6-6 6"/></svg>
                                                </a>
                                            </td>
                                        </tr>
                                    </c:forEach>
                                </tbody>
                            </table>
                        </div>
                        <%@ include file="pagination.jspf" %>
                    </c:otherwise>
                </c:choose>
            </c:when>

            <c:otherwise>
                <div class="adm-workspace">
                    <div class="adm-stack">
                        <section class="adm-card">
                            <div class="adm-card-head">
                                <h2>Hợp đồng lưu trú (PDF)</h2>
                                <span class="adm-id-chip" title="${fn:escapeXml(entry.contractCode)}"><c:out value="${entry.contractShortCode}" default="${entry.contractCode}"/></span>
                            </div>
                            <div class="adm-pdf-toolbar">
                                <div class="adm-inline-meta" style="margin:0;">
                                    <span>Cư dân: <strong><c:out value="${entry.elderly}"/></strong></span>
                                    <span>Phí HĐ: <strong><fmt:formatNumber value="${entry.totalRateWithVat}"/> ₫/tháng</strong></span>
                                </div>
                                <div class="adm-pdf-btn-group">
                                    <a class="adm-doc-btn" href="${pageContext.request.contextPath}/admissions/payments/${entry.id}/contract-pdf" target="_blank" rel="noopener"
                                       data-pdf-preview="${pageContext.request.contextPath}/admissions/payments/${entry.id}/contract-pdf" data-doc-image="false" data-pdf-title="Hợp đồng lưu trú (PDF)">Xem hợp đồng (PDF)</a>
                                    <a class="adm-doc-btn" href="${pageContext.request.contextPath}/admissions/payments/${entry.id}/contract-pdf?download=1">Tải PDF</a>
                                </div>
                            </div>
                        </section>

                        <c:if test="${not empty entry.invoice and not entry.invoice.conflict}">
                            <section class="adm-card">
                                <div class="adm-card-head">
                                    <h2>Hóa đơn <c:if test="${entry.invoiceKind == 'TRANSFER'}">(Đổi phòng) </c:if>&amp; Biên nhận <span title="${fn:escapeXml(entry.invoice.code)}"><c:out value="${entry.invoice.shortCode}" default="${entry.invoice.code}"/></span> (PDF)</h2>
                                    <span class="status-badge status-badge--${entry.invoice.paid ? 'success' : 'amber'}">${entry.invoice.paid ? 'Đã thanh toán đủ' : 'Chờ thu đủ'}</span>
                                </div>
                                <div class="adm-kpi-grid">
                                    <div class="adm-kpi"><span>Phải thanh toán (gồm VAT)</span><strong><fmt:formatNumber value="${entry.invoice.total}"/> ₫</strong></div>
                                    <div class="adm-kpi adm-kpi--accent"><span>Đã xác minh</span><strong><fmt:formatNumber value="${entry.invoice.verified}"/> ₫</strong></div>
                                    <div class="adm-kpi ${entry.invoice.balance > 0 ? 'adm-kpi--warn' : 'adm-kpi--accent'}"><span>Còn thiếu</span><strong><fmt:formatNumber value="${entry.invoice.balance > 0 ? entry.invoice.balance : 0}"/> ₫</strong></div>
                                </div>
                                <div class="adm-pdf-toolbar">
                                    <div class="adm-inline-meta" style="margin:0;">
                                        <span>Mã SePay: <code class="sepay-code-pill"><c:out value="${entry.invoice.paymentCode}"/></code></span>
                                    </div>
                                    <div class="adm-pdf-btn-group">
                                        <a class="adm-doc-btn" href="${pageContext.request.contextPath}/admissions/payments/${entry.id}/invoice-pdf" target="_blank" rel="noopener"
                                           data-pdf-preview="${pageContext.request.contextPath}/admissions/payments/${entry.id}/invoice-pdf" data-doc-image="false" data-pdf-title="Hóa đơn &amp; Biên nhận thanh toán (PDF)">Xem hóa đơn (PDF)</a>
                                        <a class="adm-doc-btn" href="${pageContext.request.contextPath}/admissions/payments/${entry.id}/invoice-pdf?download=1">Tải PDF</a>
                                    </div>
                                </div>
                                <c:if test="${entry.invoice.paid}">
                                    <p class="adm-callout adm-callout--ok" style="margin-top:.75rem;">
                                        ${entry.invoiceKind == 'TRANSFER'
                                            ? 'Đã thanh toán đủ phí nâng cấp phòng. Hệ thống đã hoàn tất chuyển sang giường mới.'
                                            : 'Đã thanh toán đủ. Bộ phận Tiếp nhận có thể tiếp tục check-in khi người cao tuổi đến.'}
                                    </p>
                                </c:if>
                                <c:if test="${not entry.invoice.collectible}"><p class="adm-callout adm-callout--error" style="margin-top:.75rem;">Hóa đơn này không đủ điều kiện để ghi nhận thanh toán.</p></c:if>
                            </section>

                            <c:if test="${entry.invoice.collectible and not entry.invoice.paid}">
                                <section class="adm-card">
                                    <div class="adm-card-head">
                                        <h2>Thu tiền tự động qua SePay</h2>
                                        <c:if test="${entry.sepayGatewayConfigured}"><span class="status-badge status-badge--teal">Cổng SePay (${entry.sepayEnv})</span></c:if>
                                    </div>
                                    <c:if test="${entry.sepayGatewayConfigured}">
                                        <p class="workflow-hint" style="margin-top:0;">Cổng thanh toán SePay (<code><c:out value="${entry.sepayEnv}"/></code>) đã bật cho người thân thanh toán trực tuyến tại trang chi tiết hồ sơ.</p>
                                    </c:if>
                                    <c:choose>
                                        <c:when test="${entry.sepayConfigured and not empty entry.invoice.qrUrl}">
                                            <div class="sepay-layout" style="margin-top:.85rem;">
                                                <div class="sepay-qr-box">
                                                    <img class="sepay-qr-img" src="${fn:escapeXml(entry.invoice.qrUrl)}" alt="Mã VietQR SePay ${fn:escapeXml(entry.invoice.paymentCode)}">
                                                </div>
                                                <div>
                                                    <dl class="workflow-facts" style="margin-top:0;">
                                                        <dt>Ngân hàng</dt><dd><c:out value="${entry.sepayBank}"/></dd>
                                                        <dt>Số tài khoản</dt><dd><c:out value="${entry.sepayAccount}"/></dd>
                                                        <c:if test="${not empty entry.sepayAccountName}"><dt>Chủ tài khoản</dt><dd><c:out value="${entry.sepayAccountName}"/></dd></c:if>
                                                        <dt>Số tiền</dt><dd><strong><fmt:formatNumber value="${entry.invoice.balance}"/> ₫</strong></dd>
                                                        <dt>Nội dung CK</dt><dd><code class="sepay-code-pill"><c:out value="${entry.invoice.paymentCode}"/></code></dd>
                                                    </dl>
                                                    <p class="workflow-hint">SePay tự động gọi Webhook hoặc Thu ngân bấm đồng bộ ngay bên dưới.</p>
                                                </div>
                                            </div>
                                        </c:when>
                                        <c:when test="${not entry.sepayGatewayConfigured}">
                                            <p class="workflow-hint">Cấu hình <code>SEPAY_MERCHANT_ID</code> &amp; <code>SEPAY_SECRET_KEY</code> hoặc <code>SEPAY_BANK</code> &amp; <code>SEPAY_ACCOUNT</code> trong <code>.env</code>.</p>
                                        </c:when>
                                    </c:choose>
                                    <c:choose>
                                        <c:when test="${entry.sepaySyncConfigured}">
                                            <form method="post" class="actions" style="margin-top:1rem;">
                                                <input type="hidden" name="csrf" value="${csrf}">
                                                <button class="button button-outline" type="submit" name="action" value="syncSepay">Kiểm tra giao dịch SePay ngay</button>
                                            </form>
                                        </c:when>
                                        <c:otherwise>
                                            <p class="workflow-hint">IPN / Webhook nhận giao dịch tại <code>/webhooks/sepay</code>.</p>
                                        </c:otherwise>
                                    </c:choose>
                                </section>
                            </c:if>
                        </c:if>
                    </div>

                    <aside class="adm-sticky">
                        <c:choose>
                            <c:when test="${entry.invoice.conflict}">
                                <section class="adm-card adm-action-card adm-action-card--danger">
                                    <div class="adm-card-head"><h2>Cảnh báo dữ liệu hóa đơn</h2></div>
                                    <p class="adm-action-lead">Có nhiều hóa đơn trong tháng tiếp nhận. Kiểm tra lại dữ liệu trước khi đối soát.</p>
                                </section>
                            </c:when>
                            <c:when test="${empty entry.invoice}">
                                <form class="workflow-card adm-card adm-action-card workflow-action" style="margin-top:0;" method="post">
                                    <div class="adm-card-head" style="margin-bottom:0;"><h2>Lập hóa đơn ban đầu</h2></div>
                                    <p class="adm-action-lead">Nhập số tiền gốc theo hợp đồng (Phòng <fmt:formatNumber value="${entry.roomRate}"/> ₫ + Dịch vụ <fmt:formatNumber value="${entry.careRate}"/> ₫). Hệ thống tự cộng thêm <strong>10% thuế VAT</strong> (tổng dự kiến <fmt:formatNumber value="${entry.totalRateWithVat}"/> ₫).</p>
                                    <input type="hidden" name="csrf" value="${csrf}">
                                    <label>Tiền phòng cần thu (VND)<input name="room" inputmode="numeric" pattern="[0-9]{1,12}" maxlength="12" value="<c:out value='${param.room}'/>" required></label>
                                    <label>Tiền dịch vụ cần thu (VND)<input name="care" inputmode="numeric" pattern="[0-9]{1,12}" maxlength="12" value="<c:out value='${param.care}' default='0'/>" required></label>
                                    <button class="button adm-btn-full" name="action" value="issue">Lập hóa đơn</button>
                                </form>
                            </c:when>
                            <c:when test="${entry.invoice.collectible and not entry.invoice.paid}">
                                <form class="workflow-card adm-card adm-action-card workflow-action" style="margin-top:0;" method="post">
                                    <div class="adm-card-head" style="margin-bottom:0;">
                                        <h2>Ghi nhận thanh toán</h2>
                                        <span class="status-badge status-badge--amber">Thủ công</span>
                                    </div>
                                    <p class="adm-action-lead">Đối chiếu chứng từ nhận tiền trước khi xác nhận nếu thu tiền mặt hoặc chuyển khoản ngoài SePay.</p>
                                    <input type="hidden" name="csrf" value="${csrf}">
                                    <button type="button" class="button button-outline adm-btn-full" id="fill-remaining-amount"
                                            data-balance="<fmt:formatNumber value='${entry.invoice.balance}' groupingUsed='false' maxFractionDigits='0'/>">
                                        Điền nhanh số tiền còn thiếu (<fmt:formatNumber value="${entry.invoice.balance}"/> ₫)
                                    </button>
                                    <label>Số tiền thực nhận (VND)<input id="cashier-amount-input" name="amount" inputmode="numeric" pattern="[0-9]{1,12}" maxlength="12" placeholder="Ví dụ: 10000000" value="<c:out value='${param.amount}'/>" required></label>
                                    <label>Phương thức<select name="method" required>
                                        <option value="BANK_TRANSFER" ${param.method == 'BANK_TRANSFER' ? 'selected' : ''}>Chuyển khoản</option>
                                        <option value="CASH" ${param.method == 'CASH' ? 'selected' : ''}>Tiền mặt</option>
                                    </select></label>
                                    <label>Mã giao dịch hoặc số phiếu thu<input name="reference" maxlength="100" placeholder="Ví dụ: FT261208001 / PT-001" value="<c:out value='${param.reference}'/>" required></label>
                                    <label class="adm-check-card"><input type="checkbox" name="verified" value="yes" required> Đã đối chiếu và xác nhận khoản tiền thực nhận</label>
                                    <button class="button adm-btn-full" name="action" value="record">Xác minh khoản thanh toán</button>
                                </form>
                            </c:when>
                            <c:otherwise>
                                <section class="adm-card adm-waiting-card">
                                    <div class="adm-card-head">
                                        <h2>Hoàn tất đối soát</h2>
                                        <span class="status-badge status-badge--success">Đã thu đủ</span>
                                    </div>
                                    <p class="adm-action-lead" style="margin:0;">
                                        ${entry.invoiceKind == 'TRANSFER'
                                            ? 'Hóa đơn nâng cấp phòng đã thanh toán đủ và cư dân đã được chuyển sang giường mới.'
                                            : 'Hóa đơn ban đầu đã được xác minh đủ. Nhân viên tiếp nhận có thể thực hiện check-in cho cư dân.'}
                                    </p>
                                </section>
                            </c:otherwise>
                        </c:choose>
                    </aside>
                </div>
                <div class="adm-print-signatures">
                    <div>
                        <strong>Người nộp tiền / Đại diện gia đình</strong>
                        <span>(Ký và ghi rõ họ tên)</span>
                        <p><c:out value="${entry.familyClean}" default="${entry.family}"/></p>
                    </div>
                    <div>
                        <strong>Thu ngân lập phiếu</strong>
                        <span>(Ký và ghi rõ họ tên)</span>
                        <p><c:out value="${account.fullName}"/></p>
                    </div>
                </div>
            </c:otherwise>
        </c:choose>
    </main>
    <%@ include file="adm-pdf-modal.jspf" %>
    <%@ include file="admission-footer.jspf" %>

    <script>
        (function () {
            var fillBtn = document.getElementById('fill-remaining-amount');
            var amountInput = document.getElementById('cashier-amount-input');
            if (fillBtn && amountInput) {
                fillBtn.addEventListener('click', function () {
                    amountInput.value = fillBtn.getAttribute('data-balance') || '';
                    amountInput.focus();
                });
            }
        })();
    </script>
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
