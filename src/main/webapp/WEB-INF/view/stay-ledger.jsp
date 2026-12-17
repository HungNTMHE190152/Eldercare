<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" session="false" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fmt" uri="jakarta.tags.fmt" %>
<fmt:setLocale value="vi_VN"/>
<c:set var="ctx" value="${pageContext.request.contextPath}"/>
<!doctype html>
<html lang="vi">
<head>
    <meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1">
    <title>Hóa đơn và phụ lục | ElderCare</title>
    <%@ include file="stylesheet.jspf" %>
</head>
<body class="adm-body">
<%@ include file="admission-header.jspf" %>
<main class="shell adm-main stay-workspace ledger">
    <header class="adm-page-head">
        <div><p class="eyebrow">Lưu trú</p><h1>Hóa đơn và phụ lục</h1><p class="adm-page-sub">Theo dõi các kỳ thu, đối soát và thay đổi hợp đồng lưu trú.</p></div>
        <c:if test="${not empty entry}"><a class="quiet-link" href="${ctx}/billing">← Danh sách hồ sơ</a></c:if>
    </header>
    <c:if test="${not empty error}"><p class="adm-callout adm-callout--error" role="alert"><c:out value="${error}"/></p></c:if>
    <c:if test="${not empty notice}"><p class="adm-callout adm-callout--ok" role="status"><c:out value="${notice}"/></p></c:if>
    <c:choose>
        <c:when test="${empty entry}">
            <c:set var="allBalance" value="0"/><c:set var="allReview" value="0"/><c:set var="allBills" value="0"/>
            <c:forEach items="${dossiers}" var="d">
                <c:set var="allBalance" value="${allBalance + d.balance}"/><c:set var="allReview" value="${allReview + d.review}"/><c:set var="allBills" value="${allBills + d.bills}"/>
            </c:forEach>
            <section class="stay-kpis" aria-label="Tổng quan hóa đơn">
                <div><span>Tổng hóa đơn</span><strong>${allBills}</strong><small>Trong ${fn:length(dossiers)} hồ sơ lưu trú</small></div>
                <div class="has-attention"><span>Số tiền còn thu</span><strong><fmt:formatNumber value="${allBalance}"/> <em>₫</em></strong><small>Theo các hóa đơn hiện có</small></div>
                <div><span>Cần đối soát hoàn tiền</span><strong>${allReview}</strong><small>Khoản cần kiểm tra</small></div>
            </section>
            <section class="stay-panel" data-workspace-list>
                <header class="stay-panel-head"><div><h2>Hồ sơ thanh toán</h2><p>Xem hóa đơn và phụ lục theo từng cư dân.</p></div><span class="stay-count" data-workspace-count>${fn:length(dossiers)} hồ sơ</span></header>
                <div class="stay-filters">
                    <label class="stay-search"><svg class="adm-icon" viewBox="0 0 24 24" aria-hidden="true"><circle cx="10" cy="10" r="6"/><path d="m15 15 6 6"/></svg><input type="search" data-workspace-search placeholder="Tìm tên cư dân hoặc mã hồ sơ…" aria-label="Tìm hồ sơ thanh toán"></label>
                    <select data-workspace-filter aria-label="Lọc hồ sơ thanh toán"><option value="">Tất cả hồ sơ</option><option value="debt">Còn tiền phải thu</option><option value="review">Cần đối soát hoàn tiền</option><option value="settled">Đã thu đủ</option></select>
                </div>
                <div class="stay-table-wrap"><table class="stay-table">
                    <thead><tr><th scope="col">Cư dân</th><th scope="col">Hóa đơn</th><th scope="col">Đối soát</th><th scope="col" class="stay-money">Còn thu</th><th scope="col"><span class="visually-hidden">Thao tác</span></th></tr></thead>
                    <tbody><c:forEach items="${dossiers}" var="d"><tr data-workspace-row data-flags="${d.balance > 0 ? 'debt' : 'settled'} ${d.review > 0 ? 'review' : ''}">
                        <th scope="row"><div class="stay-person"><span class="stay-avatar" aria-hidden="true"><c:out value="${fn:substring(fn:trim(d.elderly),0,1)}"/></span><div><a href="${ctx}/billing/${d.id}"><c:out value="${d.elderly}"/></a><small>HS-${d.id}</small></div></div></th>
                        <td data-label="Hóa đơn">${d.bills} hóa đơn</td>
                        <td data-label="Đối soát"><c:choose><c:when test="${d.review gt 0}"><span class="stay-badge is-amber">${d.review} khoản cần kiểm tra</span></c:when><c:otherwise><span class="stay-muted">Không có khoản chờ hoàn</span></c:otherwise></c:choose></td>
                        <td data-label="Còn thu" class="stay-money"><strong class="${d.balance > 0 ? 'stay-warning' : ''}"><fmt:formatNumber value="${d.balance}"/> ₫</strong></td>
                        <td><a class="stay-open" href="${ctx}/billing/${d.id}" aria-label="Xem hóa đơn của ${fn:escapeXml(d.elderly)}">Xem hồ sơ <span aria-hidden="true">→</span></a></td>
                    </tr></c:forEach></tbody>
                </table></div>
                <p class="stay-empty" data-workspace-empty ${not empty dossiers ? 'hidden' : ''}>Không có hồ sơ phù hợp.</p>
            </section>
        </c:when>
        <c:otherwise>
            <div class="stay-profile line">
                <div class="stay-person"><span class="stay-avatar" aria-hidden="true"><c:out value="${fn:substring(fn:trim(entry.elderly),0,1)}"/></span><div><h2><c:out value="${entry.elderly}"/></h2><small>Hồ sơ HS-${entry.id}</small></div></div>
                <c:if test="${not account.cashier}"><a href="${ctx}/admissions/${entry.id}">Xem hồ sơ lưu trú</a></c:if>
            </div>
            <nav class="stay-subnav" aria-label="Nội dung hồ sơ"><a href="#ledger-invoices">Hóa đơn (${fn:length(entry.bills)})</a><a href="#ledger-annexes">Phụ lục (${fn:length(entry.annexes)})</a><c:if test="${not empty entry.events}"><a href="#ledger-events">Nhật ký xử lý</a></c:if></nav>
            <h2 class="stay-section-title" id="ledger-invoices">Hóa đơn lưu trú</h2>
            <c:if test="${empty entry.bills}"><p class="sheet">Chưa phát hành hóa đơn.</p></c:if>
            <c:forEach items="${entry.bills}" var="i">
                <section class="sheet bill-card" id="bill-${i.invoiceId}">
                    <div class="line">
                        <h3>${i.kind == 'TRANSFER' ? 'Nâng hạng phòng' : i.kind == 'MONTHLY' ? 'Phí định kỳ' : 'Đầu kỳ'} · #${i.invoiceId}</h3>
                        <span class="stay-badge ${i.invoiceStatus == 'CANCELLED' ? '' : i.paid ? 'is-green' : 'is-amber'}">${i.invoiceStatus == 'CANCELLED' ? 'Đã hủy' : i.paid ? 'Đã thanh toán' : i.partial ? 'Đã thu một phần' : 'Chưa thanh toán'}</span>
                    </div>
                    <p class="muted"><c:out value="${i.code}"/> · Hạn <fmt:formatDate value="${i.due}" pattern="dd/MM/yyyy"/></p>
                    <c:if test="${not empty i.ends}">Kỳ từ <fmt:formatDate value="${i.starts}" pattern="dd/MM/yyyy"/> đến trước <fmt:formatDate value="${i.ends}" pattern="dd/MM/yyyy"/></c:if>
                    <div class="figures">
                        <div>Tổng hóa đơn<strong><fmt:formatNumber value="${i.total}"/> ₫</strong></div>
                        <div>Đã nhận<strong><fmt:formatNumber value="${i.verified}"/> ₫</strong></div>
                        <div>Đã hoàn<strong><fmt:formatNumber value="${i.refunded}"/> ₫</strong></div>
                        <div>Còn thu<strong><fmt:formatNumber value="${i.balance}"/> ₫</strong></div>
                    </div>
                    <div class="line bill-actions">
                        <c:if test="${i.invoiceStatus != 'CANCELLED'}">
                            <a class="button button-outline" href="${ctx}/billing/${entry.id}/${i.invoiceId}.pdf" target="_blank" rel="noopener">Xem hóa đơn PDF</a>
                            <a class="quiet-link" href="${ctx}/billing/${entry.id}/${i.invoiceId}.pdf?download=1">Tải PDF</a>
                        </c:if>
                        <c:if test="${i.collectible and i.kind != 'MONTHLY'}">
                            <c:if test="${account.cashier}"><a class="button" href="${ctx}/admissions/payments/${entry.id}">Đối soát</a></c:if>
                            <c:if test="${role=='FAMILY' or role=='ELDERLY'}"><a class="button" href="${ctx}/admissions/${entry.id}/sepay">Thanh toán SePay</a></c:if>
                        </c:if>
                    </div>
                    <c:if test="${i.collectible and i.kind == 'MONTHLY' and (role=='FAMILY' or role=='ELDERLY')}">
                        <c:choose><c:when test="${not empty i.qrUrl}">
                            <details><summary>Quét mã SePay · <c:out value="${i.paymentCode}"/></summary>
                                <img loading="lazy" width="280" alt="QR thanh toán hóa đơn ${i.invoiceId}" src="<c:out value='${i.qrUrl}'/>">
                                <p>Giữ nguyên nội dung chuyển khoản. Tải lại trang sau khi thanh toán.</p>
                            </details>
                        </c:when><c:otherwise><p>Liên hệ thu ngân để thanh toán tại quầy.</p></c:otherwise></c:choose>
                    </c:if>
                    <c:if test="${i.refundable gt 0}"><p class="warning">Cần hoàn <fmt:formatNumber value="${i.refundable}"/> ₫</p></c:if>
                    <details><summary>Lịch sử thu và hoàn tiền</summary>
                        <c:if test="${i.verified == 0}">Chưa có giao dịch.</c:if>
                        <c:forEach items="${entry.receipts}" var="p"><c:if test="${p.id == i.invoiceId}">
                            <p>Thu · <fmt:formatDate value="${p.stamp}" pattern="dd/MM/yyyy HH:mm"/> · <c:out value="${p.code}"/> · <fmt:formatNumber value="${p.amount}"/> ₫</p>
                        </c:if></c:forEach>
                        <c:forEach items="${entry.refunds}" var="p"><c:if test="${p.id == i.invoiceId}">
                            <p>${empty p.stamp ? 'Chờ chi hoàn' : 'Đã hoàn'} · <fmt:formatDate value="${empty p.stamp ? p.approved : p.stamp}" pattern="dd/MM/yyyy HH:mm"/> · <c:out value="${p.code}"/> · <fmt:formatNumber value="${p.amount}"/> ₫</p>
                        </c:if></c:forEach>
                    </details>
                    <c:set var="collect" value="${account.cashier and i.kind == 'MONTHLY' and i.collectible}"/>
                    <c:set var="payout" value="${account.cashier and not empty i.pending}"/>
                    <c:set var="approve" value="${role=='MANAGER' and empty i.pending and (i.refundable gt 0 or i.canClose)}"/>
                    <c:if test="${collect or payout or approve}">
                        <details>
                            <summary>${collect ? 'Ghi nhận thu định kỳ' : payout ? 'Ghi nhận đã chi hoàn' : i.canClose ? 'Hủy giữ giường và duyệt hoàn toàn bộ khoản đã thu' : 'Duyệt hoàn khoản dư'}</summary>
                            <form method="post" class="workflow-action-form">
                                <input type="hidden" name="csrf" value="${csrf}">
                                <input type="hidden" name="invoice" value="${i.invoiceId}">
                                <input type="hidden" name="action" value="${collect ? 'collect' : payout ? 'paidRefund' : i.canClose ? 'closePartial' : 'approveRefund'}">
                                <c:if test="${collect}">
                                    <label>Số tiền thực thu (₫)<input type="number" min="1" max="${i.balance}" name="amount" required></label>
                                    <label>Hình thức<select name="method"><option value="CASH">Tiền mặt</option><option value="BANK_TRANSFER">Chuyển khoản</option></select></label>
                                </c:if>
                                <c:if test="${payout}"><p>Chi hoàn <fmt:formatNumber value="${i.waiting}"/> ₫ bên ngoài hệ thống trước khi xác nhận.</p></c:if>
                                <label>${approve ? 'Lý do hoàn tiền' : 'Mã chứng từ'}<input name="reference" maxlength="100" required></label>
                                <label><input type="checkbox" name="confirmed" value="yes" required> ${approve ? 'Đã kiểm tra lý do và số tiền hoàn' : 'Đã đối chiếu giao dịch thực tế'}</label>
                                <button class="button">${approve ? 'Duyệt hoàn' : 'Ghi nhận giao dịch'}</button>
                            </form>
                        </details>
                    </c:if>
                </section>
            </c:forEach>
            <h2 class="stay-section-title" id="ledger-annexes">Phụ lục hợp đồng</h2>
            <c:if test="${empty entry.annexes}"><p class="stay-empty sheet">Chưa phát sinh phụ lục.</p></c:if>
            <c:forEach items="${entry.annexes}" var="x">
                <section class="sheet annex-card"><h3>Phụ lục #${x.id} · ${x.kind=='TRANSFER' ? 'Chuyển phòng' : 'Gia hạn'}</h3>
                    <p>Hợp đồng <c:out value="${x.contractCode}"/></p>
                    <p>Hiệu lực từ <fmt:formatDate value="${x.stamp}" pattern="dd/MM/yyyy HH:mm"/> · Người duyệt <c:out value="${x.reviewer}"/></p>
                    <c:choose><c:when test="${x.kind=='TRANSFER'}">
                        <c:if test="${not empty x.acceptedAt}">
                            <p>Gia đình xác nhận · <c:out value="${x.acceptedBy}"/> · <fmt:formatDate value="${x.acceptedAt}" pattern="dd/MM/yyyy HH:mm"/></p>
                        </c:if>
                        <p>Từ <c:out value="${x.oldLocation}"/> · <fmt:formatNumber value="${x.oldFee}"/> ₫/kỳ</p>
                        <p>Sang <c:out value="${x.newLocation}"/> · <fmt:formatNumber value="${x.newFee}"/> ₫/kỳ</p>
                        <c:if test="${not empty x.invoiceId}"><a href="#bill-${x.invoiceId}">Chênh lệch <fmt:formatNumber value="${x.difference}"/> ₫ · Hóa đơn #${x.invoiceId}</a></c:if>
                    </c:when><c:otherwise><p>Ngày hết hạn đổi từ <fmt:formatDate value="${x.oldEnd}" pattern="dd/MM/yyyy"/> sang <fmt:formatDate value="${x.newEnd}" pattern="dd/MM/yyyy"/>.</p></c:otherwise></c:choose>
                </section>
            </c:forEach>
            <c:if test="${not empty entry.events}"><details class="sheet" id="ledger-events"><summary>Nhật ký xử lý</summary>
                <c:forEach items="${entry.events}" var="e"><p class="record"><fmt:formatDate value="${e.stamp}" pattern="dd/MM/yyyy HH:mm"/> · <c:out value="${e.actor}" default="Hệ thống"/> · <c:out value="${e.action}"/> · <c:out value="${e.detail}"/></p></c:forEach>
            </details></c:if>
        </c:otherwise>
    </c:choose>
</main>
<%@ include file="admission-footer.jspf" %>
<%@ include file="stay-list-filter.jspf" %>
</body></html>
