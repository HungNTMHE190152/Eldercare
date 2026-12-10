<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" session="false" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<c:set var="root" value="${pageContext.request.contextPath}/equipment"/>
<c:set var="listing" value="${not creating and empty item}"/>
<!doctype html>
<html lang="vi">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>Danh mục thiết bị | ElderCare</title>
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
                <c:when test="${listing}">Danh mục thiết bị</c:when>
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
        <c:choose>
            <c:when test="${empty items}"><p class="workflow-card">Chưa có thiết bị trong danh sách này.</p></c:when>
            <c:otherwise>
                <div class="workflow-table-wrap"><table class="workflow-table">
                    <thead><tr><th scope="col">Thiết bị</th><th scope="col">Vị trí</th><th scope="col">Trạng thái</th></tr></thead>
                    <tbody><c:forEach items="${items}" var="row"><tr>
                        <th scope="row"><a href="${root}/${row.id}"><c:out value="${row.name}"/></a><br><small><c:out value="${row.category}"/></small></th>
                        <td><c:out value="${row.location}" default="Chưa phân bổ"/></td>
                        <td><span class="workflow-status"><c:out value="${labels[row.status]}" default="${row.status}"/></span></td>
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
            </dl>
        </section>
    </c:if>

    <c:if test="${manager and (creating or not empty item)}">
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
</main>
</body>
</html>
