<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" session="false" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fmt" uri="jakarta.tags.fmt" %>
<fmt:setLocale value="vi_VN"/>
<c:set var="root" value="${pageContext.request.contextPath}/residents"/>
<!doctype html>
<html lang="vi">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>Quản lý lưu trú | ElderCare</title>
    <%@ include file="stylesheet.jspf" %>
</head>
<body>
<%@ include file="app-header.jspf" %>
<main class="shell portal">
    <div class="workflow-toolbar">
        <div><p class="eyebrow">Quá trình lưu trú</p>
            <h1><c:choose>
                <c:when test="${not empty entry}"><c:out value="${types[entry.type]}"/></c:when>
                <c:when test="${not empty stay}"><c:out value="${stay.name}"/></c:when>
                <c:otherwise>Quản lý lưu trú</c:otherwise>
            </c:choose></h1>
        </div>
        <c:choose>
            <c:when test="${not empty entry}"><a class="quiet-link" href="${root}/stay/${entry.root}">← Hồ sơ lưu trú</a></c:when>
            <c:when test="${not empty stay}"><a class="quiet-link" href="${root}">← Danh sách cư dân</a></c:when>
        </c:choose>
    </div>
    <c:if test="${not empty error}"><p class="error" role="alert"><c:out value="${error}"/></p></c:if>
    <c:choose>
        <c:when test="${not empty entry}">
            <section class="workflow-card workflow-action">
                <h2>Yêu cầu #${entry.id} · <c:out value="${entry.stay.name}"/></h2>
                <p><span class="workflow-status"><c:out value="${labels[entry.status]}" default="${entry.status}"/></span></p>
                <dl class="workflow-facts">
                    <dt>Người gửi</dt><dd><c:choose><c:when test="${entry.automated}">Hệ thống · hợp đồng hết hạn</c:when><c:otherwise><c:out value="${entry.requester}"/></c:otherwise></c:choose></dd>
                    <dt>Lý do</dt><dd><c:out value="${entry.reason}"/></dd>
                    <c:if test="${entry.type == 'EXTENSION'}">
                        <dt>Ngày hết hạn cũ</dt><dd>${entry.priorEnd}</dd>
                        <dt>Ngày hết hạn đề nghị</dt><dd>${entry.requestedEnd}</dd>
                    </c:if>
                    <c:if test="${entry.type == 'TRANSFER'}"><dt>Loại phòng đề nghị</dt><dd><c:out value="${entry.roomType}"/></dd></c:if>
                    <c:if test="${not empty entry.reviewer}">
                        <dt>Quản lý xét duyệt</dt><dd><c:out value="${entry.reviewer}"/></dd>
                        <dt>Phản hồi xét duyệt</dt><dd><c:out value="${entry.reviewNote}"/></dd>
                    </c:if>
                    <c:if test="${not empty entry.processed}"><dt>Thời điểm xử lý</dt><dd><fmt:formatDate value="${entry.processed}" pattern="dd/MM/yyyy HH:mm"/></dd></c:if>
                    <c:if test="${role != 'FAMILY' and not empty entry.processingNote}"><dt>Ghi chú xử lý</dt><dd><c:out value="${entry.processingNote}"/></dd></c:if>
                </dl>
            </section>
            <c:choose>
                <c:when test="${role == 'MANAGER' and entry.status == 'PENDING'}">
                    <form class="workflow-card workflow-action" method="post">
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
                    <form class="workflow-card workflow-action" method="post">
                        <h2>Hủy phê duyệt</h2>
                        <input type="hidden" name="csrf" value="${csrf}">
                        <label>Lý do hủy<textarea name="note" maxlength="500" required><c:out value="${param.note}"/></textarea></label>
                        <button class="button button-outline" name="action" value="revoke">Hủy yêu cầu đã duyệt</button>
                    </form>
                </c:when>
                <c:when test="${role == 'STAFF' and entry.status == 'APPROVED'}">
                    <form class="workflow-card workflow-action" method="post">
                        <h2>${entry.type == 'TRANSFER' ? 'Thực hiện chuyển phòng' : entry.type == 'EXTENSION' ? 'Cập nhật thủ tục gia hạn' : 'Thủ tục check-out'}</h2>
                        <input type="hidden" name="csrf" value="${csrf}">
                        <c:if test="${entry.type == 'EXTENSION'}"><p>Ghi lại thủ tục hoặc mã phụ lục đã đối chiếu. Hệ thống cập nhật ngày hết hạn của hợp đồng và hồ sơ lưu trú.</p></c:if>
                        <c:if test="${entry.type == 'TRANSFER'}">
                            <c:choose>
                                <c:when test="${empty entry.beds}"><p class="notice">Chưa có giường trống đúng loại phòng đã duyệt.</p></c:when>
                                <c:otherwise><label>Giường mới<select name="bed" required>
                                    <option value="">Chọn giường</option>
                                    <c:forEach items="${entry.beds}" var="bed"><option value="${bed.id}" ${param.bed == bed.id ? 'selected' : ''}><c:out value="${bed.label}"/></option></c:forEach>
                                </select></label></c:otherwise>
                            </c:choose>
                        </c:if>
                        <c:if test="${entry.type == 'DISCHARGE'}">
                            <c:choose>
                                <c:when test="${empty entry.balances}"><p class="notice">Các hóa đơn đã phát hành không còn số tiền phải thu.</p></c:when>
                                <c:otherwise><div class="error"><strong>Còn số tiền phải đối soát</strong>
                                    <ul><c:forEach items="${entry.balances}" var="invoice"><li><c:out value="${invoice.code}"/> · <fmt:formatNumber value="${invoice.balance}"/> ₫</li></c:forEach></ul>
                                </div></c:otherwise>
                            </c:choose>
                            <label class="workflow-check"><input type="checkbox" name="confirmed" value="yes" required> Đã kiểm tra bàn giao, giấy tờ và các nghĩa vụ còn lại</label>
                        </c:if>
                        <label>Ghi chú thủ tục<textarea name="note" maxlength="500" required><c:out value="${param.note}"/></textarea></label>
                        <button class="button" name="action" value="complete" ${(entry.type == 'TRANSFER' and empty entry.beds) or (entry.type == 'DISCHARGE' and not empty entry.balances) ? 'disabled' : ''}>${entry.type == 'DISCHARGE' ? 'Hoàn tất check-out' : 'Hoàn tất thủ tục'}</button>
                    </form>
                </c:when>
            </c:choose>
        </c:when>
        <c:when test="${not empty stay}">
            <section class="workflow-card workflow-action">
                <h2>Hợp đồng và vị trí lưu trú</h2>
                <dl class="workflow-facts">
                    <dt>Mã hợp đồng</dt><dd><c:out value="${stay.contractCode}"/></dd>
                    <dt>Ngày hết hạn</dt><dd>${stay.ends}</dd>
                    <dt>Vị trí gần nhất</dt><dd><c:out value="${stay.location}"/></dd>
                    <dt>Trạng thái</dt><dd><span class="workflow-status"><c:out value="${labels[stay.stayStatus]}" default="${stay.stayStatus}"/></span></dd>
                </dl>
            </section>
            <c:if test="${stay.stayStatus == 'ACTIVE' and (role == 'FAMILY' or role == 'STAFF')}">
                <c:choose>
                    <c:when test="${not empty stay.pendingId}"><p class="notice">Đang có <a href="${root}/request/${stay.pendingId}">yêu cầu #${stay.pendingId}</a> cần xử lý.</p></c:when>
                    <c:otherwise>
                        <c:if test="${role == 'FAMILY'}">
                            <details class="workflow-card workflow-action">
                                <summary>Gia hạn lưu trú</summary>
                                <form class="workflow-action-form" method="post">
                                    <input type="hidden" name="csrf" value="${csrf}">
                                    <label>Ngày hết hạn mới<input type="date" name="end" value="<c:out value='${param.end}'/>" required></label>
                                    <label>Lý do gia hạn<textarea name="note" maxlength="500" required></textarea></label>
                                    <button class="button" name="action" value="EXTENSION">Gửi yêu cầu gia hạn</button>
                                </form>
                            </details>
                        </c:if>
                        <details class="workflow-card workflow-action">
                            <summary>Chuyển phòng</summary>
                            <form class="workflow-action-form" method="post">
                                <input type="hidden" name="csrf" value="${csrf}">
                                <label>Loại phòng đề nghị<select name="roomType" required>
                                    <c:forEach items="${stay.roomTypes}" var="room"><option value="${room.id}" ${stay.currentType == room.id ? 'selected' : ''}><c:out value="${room.label}"/></option></c:forEach>
                                </select></label>
                                <label>Lý do chuyển phòng<textarea name="note" maxlength="500" required></textarea></label>
                                <button class="button" name="action" value="TRANSFER">Gửi yêu cầu chuyển phòng</button>
                            </form>
                        </details>
                        <c:if test="${role == 'FAMILY'}">
                            <details class="workflow-card workflow-action">
                                <summary>Kết thúc lưu trú</summary>
                                <form class="workflow-action-form" method="post">
                                    <input type="hidden" name="csrf" value="${csrf}">
                                    <label>Lý do và ngày dự kiến bàn giao<textarea name="note" maxlength="500" required></textarea></label>
                                    <button class="button" name="action" value="DISCHARGE">Gửi yêu cầu kết thúc</button>
                                </form>
                            </details>
                        </c:if>
                    </c:otherwise>
                </c:choose>
            </c:if>
            <c:if test="${not empty stay.notifications}">
                <section class="workflow-card workflow-action workflow-notifications"><h2>Thông báo cho gia đình</h2>
                    <ul><c:forEach items="${stay.notifications}" var="message"><li><strong><c:out value="${message.title}"/></strong><p><c:out value="${message.content}"/></p></li></c:forEach></ul>
                </section>
            </c:if>
            <section class="workflow-card workflow-action">
                <h2>Yêu cầu lưu trú</h2>
                <c:if test="${empty stay.requests}"><p>Chưa có yêu cầu gia hạn, chuyển phòng hoặc kết thúc lưu trú.</p></c:if>
                <ul class="workflow-services"><c:forEach items="${stay.requests}" var="row"><li>
                    <a href="${root}/request/${row.id}"><c:out value="${types[row.type]}"/> · #${row.id}</a>
                    <span class="workflow-status"><c:out value="${labels[row.status]}" default="${row.status}"/></span>
                </li></c:forEach></ul>
            </section>
            <section class="workflow-card workflow-action">
                <h2>Lịch sử lưu trú và chuyển phòng</h2>
                <ul class="workflow-services"><c:forEach items="${stay.history}" var="row"><li>
                    <div><strong><c:out value="${row.location}"/></strong><br>
                        <fmt:formatDate value="${row.started}" pattern="dd/MM/yyyy HH:mm"/>
                        <c:if test="${not empty row.ended}"> → <fmt:formatDate value="${row.ended}" pattern="dd/MM/yyyy HH:mm"/></c:if>
                    </div>
                    <span class="workflow-status"><c:out value="${labels[row.status]}" default="${row.status}"/></span>
                </li></c:forEach></ul>
            </section>
        </c:when>
        <c:otherwise>
            <c:choose>
                <c:when test="${empty residents}"><p class="workflow-card">Chưa có hồ sơ cư dân đã check-in.</p></c:when>
                <c:otherwise>
                    <div class="workflow-table-wrap"><table class="workflow-table">
                        <thead><tr><th scope="col">Cư dân</th><th scope="col">Vị trí</th><th scope="col">Hết hạn hợp đồng</th><th scope="col">Trạng thái</th><th scope="col">Yêu cầu đang mở</th></tr></thead>
                        <tbody><c:forEach items="${residents}" var="row"><tr>
                            <th scope="row"><a href="${root}/stay/${row.id}"><c:out value="${row.name}"/></a></th>
                            <td><c:out value="${row.location}"/></td><td>${row.ends}</td>
                            <td><c:out value="${labels[row.stayStatus]}" default="${row.stayStatus}"/></td>
                            <td><c:if test="${not empty row.pendingId}">
                                <a href="${root}/request/${row.pendingId}"><c:out value="${types[row.pendingType]}"/></a><br><small><c:out value="${labels[row.pendingStatus]}"/></small>
                            </c:if></td>
                        </tr></c:forEach></tbody>
                    </table></div>
                </c:otherwise>
            </c:choose>
        </c:otherwise>
    </c:choose>
</main>
</body>
</html>
