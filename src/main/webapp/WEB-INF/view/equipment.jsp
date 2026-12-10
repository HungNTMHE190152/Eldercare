<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" session="false" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<c:set var="root" value="${pageContext.request.contextPath}/equipment"/>
<c:set var="listing" value="${not creating and empty item}"/>
<!doctype html>
<html lang="vi">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>Thiết bị và bảo trì | ElderCare</title>
    <%@ include file="stylesheet.jspf" %>
</head>
<body>
<%@ include file="app-header.jspf" %>
<main class="shell portal">
    <div class="workflow-toolbar">
        <div>
            <p class="eyebrow">${manager ? 'Quản lý' : 'Nhân viên'}</p>
            <h1><c:choose>
                <c:when test="${creating}">Thêm thiết bị</c:when>
                <c:when test="${listing}">Thiết bị và bảo trì</c:when>
                <c:otherwise><c:out value="${item.name}"/></c:otherwise>
            </c:choose></h1>
        </div>
        <c:choose>
            <c:when test="${not listing}"><a class="quiet-link" href="${root}">← Danh sách thiết bị</a></c:when>
            <c:when test="${manager}"><a class="button" href="${root}/new">Thêm thiết bị <span aria-hidden="true">+</span></a></c:when>
        </c:choose>
    </div>
    <c:if test="${not empty error}"><p class="error" role="alert"><c:out value="${error}"/></p></c:if>

    <c:if test="${listing}">
        <nav class="workflow-tabs" aria-label="Lọc thiết bị">
            <a href="${root}" ${filter == 'all' ? 'aria-current="page"' : ''}>Tất cả thiết bị</a>
            <a href="${root}?filter=open" ${filter == 'open' ? 'aria-current="page"' : ''}>Phiếu đang mở <strong>${openCount}</strong></a>
            <c:if test="${not manager}"><a href="${root}?filter=mine" ${filter == 'mine' ? 'aria-current="page"' : ''}>Được giao cho tôi <strong>${mineCount}</strong></a></c:if>
        </nav>
        <c:choose>
            <c:when test="${empty items}"><p class="workflow-card">Chưa có thiết bị trong danh sách này.</p></c:when>
            <c:otherwise>
                <div class="workflow-table-wrap"><table class="workflow-table">
                    <thead><tr><th scope="col">Thiết bị</th><th scope="col">Vị trí</th><th scope="col">Trạng thái</th><th scope="col">Phiếu bảo trì</th></tr></thead>
                    <tbody><c:forEach items="${items}" var="row"><tr>
                        <th scope="row"><a href="${root}/${row.id}"><c:out value="${row.name}"/></a><br><small><c:out value="${row.category}"/></small></th>
                        <td><c:out value="${row.location}" default="Chưa phân bổ"/></td>
                        <td><span class="workflow-status"><c:out value="${labels[row.status]}" default="${row.status}"/></span></td>
                        <td><c:out value="${empty row.ticketStatus ? '—' : labels[row.ticketStatus]}"/><c:if test="${not empty row.assigneeName}"><br><small><c:out value="${row.assigneeName}"/></small></c:if></td>
                    </tr></c:forEach></tbody>
                </table></div>
            </c:otherwise>
        </c:choose>
    </c:if>

    <c:if test="${not empty item}">
        <section class="workflow-card workflow-action">
            <h2>Thông tin thiết bị</h2>
            <dl class="workflow-facts">
                <dt>Mã thiết bị</dt><dd>#${item.id}</dd>
                <dt>Nhóm thiết bị</dt><dd><c:out value="${item.category}" default="—"/></dd>
                <dt>Vị trí</dt><dd><c:out value="${item.location}" default="Chưa phân bổ"/></dd>
                <dt>Trạng thái</dt><dd><span class="workflow-status"><c:out value="${labels[item.status]}" default="${item.status}"/></span></dd>
                <c:if test="${not empty item.ticket}">
                    <dt>Phiếu hiện tại</dt><dd>#${item.ticket} · <c:out value="${labels[item.ticketStatus]}"/></dd>
                    <dt>Người phụ trách</dt><dd><c:out value="${item.assigneeName}" default="Chưa phân công"/></dd>
                </c:if>
            </dl>
        </section>
    </c:if>

    <c:if test="${manager and (creating or (not empty item and empty item.ticket))}">
        <c:set var="selected" value=""/>
        <c:if test="${not empty item.roomId}"><c:set var="selected" value="room:${item.roomId}"/></c:if>
        <c:if test="${not empty item.floorId}"><c:set var="selected" value="floor:${item.floorId}"/></c:if>
        <c:if test="${saveFailed}"><c:set var="selected" value="${param.location}"/></c:if>
        <form class="workflow-card workflow-action" method="post">
            <h2>${creating ? 'Thông tin thiết bị mới' : 'Cập nhật và phân bổ thiết bị'}</h2>
            <input type="hidden" name="csrf" value="${csrf}">
            <div class="workflow-fields">
                <label>Tên thiết bị<input name="name" maxlength="150" value="<c:out value='${saveFailed ? param.name : item.name}'/>" required></label>
                <label>Nhóm thiết bị<input name="category" list="equipment-categories" maxlength="80" value="<c:out value='${saveFailed ? param.category : item.category}'/>" required></label>
                <datalist id="equipment-categories"><c:forEach items="${categories}" var="category"><option value="<c:out value='${category}'/>"></option></c:forEach></datalist>
                <label>Vị trí<select name="location">
                    <option value="">Chưa phân bổ</option>
                    <optgroup label="Khu vực theo tầng"><c:forEach items="${floors}" var="floor">
                        <c:set var="key" value="floor:${floor.id}"/>
                        <option value="${key}" ${selected == key ? 'selected' : ''}><c:out value="${floor.label}"/></option>
                    </c:forEach></optgroup>
                    <optgroup label="Phòng"><c:forEach items="${rooms}" var="room">
                        <c:set var="key" value="room:${room.id}"/>
                        <option value="${key}" ${selected == key ? 'selected' : ''}><c:out value="${room.label}"/></option>
                    </c:forEach></optgroup>
                </select></label>
                <label>Trạng thái<select name="status">
                    <c:forEach items="${['AVAILABLE','IN_USE','OUT_OF_SERVICE','RETIRED']}" var="status">
                        <option value="${status}" ${(saveFailed ? param.status : item.status) == status ? 'selected' : ''}><c:out value="${labels[status]}"/></option>
                    </c:forEach>
                </select></label>
            </div>
            <button class="button" name="action" value="save">Lưu thiết bị</button>
        </form>
    </c:if>

    <c:if test="${not empty item}">
        <c:choose>
            <c:when test="${not manager and empty item.ticket and (item.status == 'AVAILABLE' or item.status == 'IN_USE')}">
                <form class="workflow-card workflow-action" method="post">
                    <h2>Báo cáo sự cố</h2>
                    <input type="hidden" name="csrf" value="${csrf}">
                    <label>Mô tả sự cố<textarea name="note" maxlength="2000" required><c:out value="${param.note}"/></textarea></label>
                    <button class="button" name="action" value="report">Gửi báo cáo</button>
                </form>
            </c:when>
            <c:when test="${manager and (item.ticketStatus == 'REPORTED' or item.ticketStatus == 'ASSIGNED')}">
                <form class="workflow-card workflow-action" method="post">
                    <h2>Điều phối bảo trì</h2>
                    <input type="hidden" name="csrf" value="${csrf}">
                    <label>Người phụ trách<select name="assignee" required>
                        <option value="">Chọn nhân viên</option>
                        <c:forEach items="${staff}" var="person"><option value="${person.id}" ${item.assignee == person.id ? 'selected' : ''}><c:out value="${person.name}"/> · <c:out value="${person.email}"/></option></c:forEach>
                    </select></label>
                    <label>Hướng dẫn xử lý<textarea name="note" maxlength="2000" required><c:out value="${param.note}"/></textarea></label>
                    <button class="button" name="action" value="assign">${item.ticketStatus == 'ASSIGNED' ? 'Cập nhật phân công' : 'Giao sửa chữa'}</button>
                </form>
            </c:when>
            <c:when test="${not manager and item.ticketStatus == 'ASSIGNED' and item.assignee == actorId}">
                <form class="workflow-card workflow-action" method="post">
                    <h2>Ghi kết quả sửa chữa</h2>
                    <input type="hidden" name="csrf" value="${csrf}">
                    <label>Công việc đã thực hiện và kết quả<textarea name="note" maxlength="2000" required><c:out value="${param.note}"/></textarea></label>
                    <button class="button" name="action" value="repair">Gửi kết quả cho Manager</button>
                </form>
            </c:when>
            <c:when test="${manager and item.ticketStatus == 'REVIEW'}">
                <form class="workflow-card workflow-action" method="post">
                    <h2>Kiểm tra kết quả sửa chữa</h2>
                    <input type="hidden" name="csrf" value="${csrf}">
                    <label>Nhận xét sau kiểm tra<textarea name="note" maxlength="2000" required><c:out value="${param.note}"/></textarea></label>
                    <div class="actions">
                        <button class="button" name="action" value="approve">Xác nhận và đóng phiếu</button>
                        <button class="button button-outline" name="action" value="rework">Yêu cầu sửa lại</button>
                    </div>
                </form>
            </c:when>
        </c:choose>
        <section class="workflow-card workflow-action">
            <h2>Lịch sử bảo trì</h2>
            <c:if test="${empty item.history}"><p>Thiết bị chưa có lịch sử bảo trì.</p></c:if>
            <c:forEach items="${item.history}" var="entry"><article class="workflow-card">
                <h3><c:out value="${events[entry.event]}"/> · Phiếu #${entry.ticket}</h3>
                <p><c:out value="${entry.actor}"/> · ${entry.happened} (giờ Việt Nam)</p>
                <c:if test="${not empty entry.assignedName}"><p>Giao cho <c:out value="${entry.assignedName}"/></p></c:if>
                <p class="workflow-terms"><c:out value="${entry.note}"/></p>
            </article></c:forEach>
        </section>
    </c:if>
</main>
</body>
</html>
