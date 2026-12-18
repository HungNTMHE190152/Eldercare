<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" session="false" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fmt" uri="jakarta.tags.fmt" %>
<%@ taglib prefix="fn" uri="jakarta.tags.functions" %>
<fmt:setLocale value="vi_VN"/>
<c:set var="ctx" value="${pageContext.request.contextPath}"/>
<c:set var="root" value="${pageContext.request.contextPath}/residents"/>
<!doctype html>
<html lang="vi">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>Quản lý lưu trú | ElderCare</title>
    <%@ include file="stylesheet.jspf" %>
</head>
<body class="adm-body">
<%@ include file="app-header.jspf" %>
<main class="shell adm-main stay-workspace resident-workspace">
    <div class="adm-page-head">
        <div><p class="eyebrow">Quản lý cư dân</p>
            <h1><c:choose>
                <c:when test="${not empty entry}"><c:out value="${types[entry.type]}"/></c:when>
                <c:when test="${not empty stay}"><c:out value="${stay.name}"/></c:when>
                <c:otherwise>Quá trình lưu trú</c:otherwise>
            </c:choose></h1>
            <c:choose>
                <c:when test="${not empty stay}">
                    <p class="adm-page-sub"><c:out value="${stay.code}"/>
                        <c:if test="${not empty stay.gender}"> · <c:out value="${stay.gender}"/></c:if>
                        <c:if test="${not empty stay.birthVi}"> · Sinh ngày <c:out value="${stay.birthVi}"/></c:if>
                        <c:if test="${not empty stay.age}"> (${stay.age} tuổi)</c:if>
                    </p>
                </c:when>
                <c:otherwise><p class="adm-page-sub">${not empty entry ? 'Theo dõi xét duyệt và hoàn tất thủ tục cho cư dân.' : 'Theo dõi hợp đồng và xử lý gia hạn, bàn giao cho từng cư dân.'}</p></c:otherwise>
            </c:choose>
        </div>
        <c:choose>
            <c:when test="${not empty entry}"><a class="quiet-link" href="${root}/stay/${entry.root}">← Hồ sơ lưu trú</a></c:when>
            <c:when test="${not empty stay}"><a class="quiet-link" href="${root}">← Danh sách cư dân</a></c:when>
        </c:choose>
    </div>
    <c:if test="${not empty error}"><p class="adm-callout adm-callout--error" role="alert"><c:out value="${error}"/></p></c:if>
    <c:choose>
        <c:when test="${not empty entry}">
            <section class="stay-panel rd-context">
                <div><strong><c:out value="${entry.stay.code}"/> · <c:out value="${entry.stay.name}"/></strong>
                    <small><c:out value="${entry.stay.location}"/></small></div>
                <div><small>Hạn hợp đồng</small><strong><c:out value="${entry.stay.endsVi}" default="Chưa cập nhật"/></strong></div>
                <c:if test="${entry.stay.canViewDossier}">
                    <div><small>Còn phải thu</small><a href="${ctx}/billing/${entry.root}"><fmt:formatNumber value="${entry.stay.balance}"/> ₫</a></div>
                </c:if>
            </section>
            <div class="stay-request-layout">
            <section class="stay-panel workflow-action">
                <h2>Yêu cầu #${entry.id}</h2>
                <p><span class="stay-badge">
                    <c:choose>
                        <c:when test="${entry.type == 'TRANSFER' and entry.status == 'PENDING'}">Chờ nhân viên chọn giường</c:when>
                        <c:when test="${entry.type == 'TRANSFER' and entry.status == 'APPROVED'}">Đã chuyển phòng</c:when>
                        <c:when test="${entry.status == 'APPROVED'}">Chờ nhân viên hoàn tất thủ tục</c:when>
                        <c:otherwise><c:out value="${labels[entry.status]}" default="${entry.status}"/></c:otherwise>
                    </c:choose>
                </span></p>
                <dl class="stay-facts">
                    <dt>Ngày gửi</dt><dd><fmt:formatDate value="${entry.created}" pattern="HH:mm · dd/MM/yyyy"/></dd>
                    <dt>Người gửi</dt><dd><c:choose><c:when test="${entry.automated}">Hệ thống · hợp đồng hết hạn</c:when><c:otherwise><c:out value="${entry.requester}"/></c:otherwise></c:choose></dd>
                    <dt>Lý do</dt><dd><c:out value="${entry.reason}"/></dd>
                    <c:if test="${entry.type == 'EXTENSION'}">
                        <dt>Ngày hết hạn cũ</dt><dd><fmt:parseDate value="${entry.priorEnd}" pattern="yyyy-MM-dd" var="displayEnd"/><fmt:formatDate value="${displayEnd}" pattern="dd/MM/yyyy"/></dd>
                        <dt>Ngày hết hạn đề nghị</dt><dd><fmt:parseDate value="${entry.requestedEnd}" pattern="yyyy-MM-dd" var="displayEnd"/><fmt:formatDate value="${displayEnd}" pattern="dd/MM/yyyy"/></dd>
                    </c:if>
                    <c:if test="${entry.type == 'TRANSFER'}"><dt>Loại phòng đề nghị</dt><dd><c:out value="${entry.roomType}"/></dd></c:if>
                    <c:if test="${not empty entry.reviewer}">
                        <dt>Người xét duyệt</dt><dd><c:out value="${entry.reviewer}"/></dd>
                        <c:if test="${not empty entry.reviewed}"><dt>Ngày xét duyệt</dt><dd><fmt:formatDate value="${entry.reviewed}" pattern="HH:mm · dd/MM/yyyy"/></dd></c:if>
                        <dt>Phản hồi xét duyệt</dt><dd><c:out value="${entry.reviewNote}" default="Không có ghi chú"/></dd>
                    </c:if>
                    <c:if test="${not empty entry.processor}"><dt>Người xử lý</dt><dd><c:out value="${entry.processor}"/></dd></c:if>
                    <c:if test="${not empty entry.processed}"><dt>Thời điểm xử lý</dt><dd><fmt:formatDate value="${entry.processed}" pattern="dd/MM/yyyy HH:mm"/></dd></c:if>
                    <c:if test="${role != 'FAMILY' and not empty entry.processingNote}"><dt>Ghi chú xử lý</dt><dd><c:out value="${entry.processingNote}"/></dd></c:if>
                </dl>
            </section>
            <c:choose>
                <c:when test="${entry.type == 'TRANSFER'}">
                    <a class="button" href="${pageContext.request.contextPath}/admissions/transfers?transferId=${entry.id}">Mở yêu cầu chuyển giường</a>
                </c:when>
                <c:when test="${role == 'MANAGER' and entry.status == 'PENDING'}">
                    <form class="stay-panel workflow-action" method="post">
                        <h2>Xét duyệt yêu cầu</h2>
                        <input type="hidden" name="csrf" value="${csrf}">
                        <label>Phản hồi cho gia đình<textarea name="note" maxlength="500" required><c:out value="${param.note}"/></textarea></label>
                        <div class="actions">
                            <button class="button" name="action" value="approve">Phê duyệt</button>
                            <button class="button button-outline" name="action" value="reject">Từ chối</button>
                        </div>
                    </form>
                </c:when>
                <c:when test="${role == 'MANAGER' and entry.status == 'APPROVED'}">
                    <form class="stay-panel workflow-action" method="post">
                        <h2>Hủy phê duyệt</h2>
                        <input type="hidden" name="csrf" value="${csrf}">
                        <label>Lý do hủy<textarea name="note" maxlength="500" required><c:out value="${param.note}"/></textarea></label>
                        <button class="button button-outline" name="action" value="revoke">Hủy yêu cầu đã duyệt</button>
                    </form>
                </c:when>
                <c:when test="${role == 'STAFF' and entry.status == 'APPROVED'}">
                    <form class="stay-panel workflow-action" method="post">
                        <h2>${entry.type == 'EXTENSION' ? 'Cập nhật thủ tục gia hạn' : 'Thủ tục check-out'}</h2>
                        <input type="hidden" name="csrf" value="${csrf}">
                        <c:if test="${entry.type == 'EXTENSION'}"><p>Ghi lại thủ tục hoặc mã phụ lục đã đối chiếu. Hệ thống cập nhật ngày hết hạn của hợp đồng và hồ sơ lưu trú.</p></c:if>
                        <c:if test="${entry.type == 'DISCHARGE'}">
                            <c:choose>
                                <c:when test="${empty entry.balances}"><p class="notice">Các hóa đơn đã phát hành không còn số tiền phải thu.</p></c:when>
                                <c:otherwise><div class="error"><strong>Còn số tiền phải đối soát</strong>
                                    <ul><c:forEach items="${entry.balances}" var="invoice"><li><a href="${ctx}/billing/${entry.root}#bill-${invoice.id}"><c:out value="${invoice.code}"/></a> · <fmt:formatNumber value="${invoice.balance}"/> ₫</li></c:forEach></ul>
                                </div></c:otherwise>
                            </c:choose>
                            <label class="workflow-check"><input type="checkbox" name="confirmed" value="yes" required> Đã kiểm tra bàn giao, giấy tờ và các nghĩa vụ còn lại</label>
                        </c:if>
                        <label>Ghi chú thủ tục<textarea name="note" maxlength="500" required><c:out value="${param.note}"/></textarea></label>
                        <button class="button" name="action" value="complete" ${(entry.type == 'DISCHARGE' and not empty entry.balances) ? 'disabled' : ''}>${entry.type == 'DISCHARGE' ? 'Hoàn tất check-out' : 'Hoàn tất thủ tục'}</button>
                    </form>
                </c:when>
            </c:choose>
            </div>
        </c:when>
        <c:when test="${not empty stay}">
            <%@ include file="resident-stay-detail.jspf" %>
        </c:when>
        <c:otherwise>
            <c:set var="activeResidents" value="0"/><c:set var="pendingResidents" value="0"/>
            <c:forEach items="${residents}" var="r">
                <c:if test="${r.stayStatus == 'ACTIVE'}"><c:set var="activeResidents" value="${activeResidents + 1}"/></c:if>
                <c:if test="${not empty r.pendingId}"><c:set var="pendingResidents" value="${pendingResidents + 1}"/></c:if>
            </c:forEach>
            <section class="stay-kpis" aria-label="Tổng quan lưu trú">
                <div><span>Tổng hồ sơ</span><strong>${fn:length(residents)}</strong><small>Cư dân đã tiếp nhận</small></div>
                <div><span>Đang lưu trú</span><strong>${activeResidents}</strong><small>Hợp đồng và giường đang sử dụng</small></div>
                <div class="has-attention"><span>Có yêu cầu đang mở</span><strong>${pendingResidents}</strong><small>Cần theo dõi thủ tục</small></div>
            </section>
            <section class="stay-panel" data-workspace-list>
                <header class="stay-panel-head"><div><h2>Danh sách cư dân</h2><p>Chọn cư dân để xem quá trình lưu trú.</p></div><span class="stay-count" data-workspace-count>${fn:length(residents)} hồ sơ</span></header>
                <div class="stay-filters">
                    <label class="stay-search"><svg class="adm-icon" viewBox="0 0 24 24" aria-hidden="true"><circle cx="10" cy="10" r="6"/><path d="m15 15 6 6"/></svg><input type="search" data-workspace-search placeholder="Tìm cư dân, mã hồ sơ hoặc phòng…" aria-label="Tìm hồ sơ lưu trú"></label>
                    <select data-workspace-filter aria-label="Lọc hồ sơ lưu trú"><option value="">Tất cả hồ sơ</option><option value="active">Đang lưu trú</option><option value="pending">Có yêu cầu đang mở</option></select>
                </div>
                <div class="stay-table-wrap"><table class="stay-table">
                    <thead><tr><th scope="col">Cư dân</th><th scope="col">Vị trí lưu trú</th><th scope="col">Hết hạn</th><th scope="col">Trạng thái</th><th scope="col">Yêu cầu đang mở</th><th scope="col"><span class="visually-hidden">Thao tác</span></th></tr></thead>
                    <tbody><c:forEach items="${residents}" var="row"><tr data-workspace-row data-flags="${row.stayStatus == 'ACTIVE' ? 'active' : ''} ${not empty row.pendingId ? 'pending' : ''}">
                        <th scope="row"><div class="stay-person"><span class="stay-avatar" aria-hidden="true"><c:out value="${fn:substring(fn:trim(row.name),0,1)}"/></span><div><a href="${root}/stay/${row.id}"><c:out value="${row.name}"/></a><small>HS-${row.id}</small></div></div></th>
                        <td data-label="Vị trí"><c:out value="${row.location}" default="Chưa ghi nhận"/></td>
                        <td data-label="Hết hạn" class="stay-nowrap"><fmt:parseDate value="${row.ends}" pattern="yyyy-MM-dd" var="displayEnd"/><fmt:formatDate value="${displayEnd}" pattern="dd/MM/yyyy"/></td>
                        <td data-label="Trạng thái"><span class="stay-badge ${row.stayStatus == 'ACTIVE' ? 'is-green' : ''}"><c:out value="${labels[row.stayStatus]}" default="${row.stayStatus}"/></span></td>
                        <td data-label="Yêu cầu"><c:choose><c:when test="${not empty row.pendingId}"><a class="stay-request" href="${root}/request/${row.pendingId}"><c:out value="${types[row.pendingType]}"/></a><small><c:out value="${labels[row.pendingStatus]}"/></small></c:when><c:otherwise><span class="stay-muted">Không có yêu cầu</span></c:otherwise></c:choose></td>
                        <td><a class="stay-open" href="${root}/stay/${row.id}" aria-label="Xem lưu trú của ${fn:escapeXml(row.name)}">Chi tiết <span aria-hidden="true">→</span></a></td>
                    </tr></c:forEach></tbody>
                </table></div>
                <p class="stay-empty" data-workspace-empty ${not empty residents ? 'hidden' : ''}>Không có hồ sơ phù hợp.</p>
            </section>
        </c:otherwise>
    </c:choose>
</main>
<%@ include file="admission-footer.jspf" %>
<%@ include file="stay-list-filter.jspf" %>
</body>
</html>
