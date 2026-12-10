<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" session="false" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<!doctype html>
<html lang="vi">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>Phòng và giường | ElderCare</title>
    <%@ include file="stylesheet.jspf" %>
</head>
<body>
    <%@ include file="admission-header.jspf" %>
    <main class="shell portal">
        <div class="workflow-toolbar">
            <div><p class="eyebrow">Dành cho quản lý</p><h1>Phòng và giường</h1></div>
            <a class="quiet-link" href="${pageContext.request.contextPath}/admissions">← Danh sách hồ sơ</a>
        </div>
        <c:if test="${not empty error}"><p class="error" role="alert"><c:out value="${error}"/></p></c:if>
        <form class="workflow-card workflow-action" method="post">
            <h2>Thêm giường</h2>
            <p>Chọn loại phòng và điền vị trí. Hệ thống tạo tầng và phòng nếu chưa có.</p>
            <input type="hidden" name="csrf" value="${csrf}">
            <div class="workflow-fields">
                <label>Tòa nhà<input name="building" maxlength="100" value="<c:out value='${param.building}'/>" required></label>
                <label>Tầng<input name="floor" type="number" min="0" max="99" value="<c:out value='${param.floor}'/>" required></label>
                <label>Số phòng<input name="room" maxlength="20" value="<c:out value='${param.room}'/>" required></label>
                <label>Số giường<input name="bed" maxlength="20" value="<c:out value='${param.bed}'/>" required></label>
                <label class="workflow-wide">Loại phòng<select name="roomType" required>
                    <option value="">Chọn loại phòng</option>
                    <c:forEach items="${roomTypes}" var="room"><option value="${room.id}" ${param.roomType == room.id.toString() ? 'selected' : ''}><c:out value="${room.label}"/></option></c:forEach>
                </select></label>
            </div>
            <button class="button" type="submit">Thêm giường</button>
        </form>
        <section class="workflow-action">
            <h2>Danh sách giường</h2>
            <c:choose>
                <c:when test="${empty beds}"><p class="workflow-card">Chưa có giường trong danh mục.</p></c:when>
                <c:otherwise>
                    <div class="workflow-table-wrap">
                        <table class="workflow-table">
                            <thead><tr><th scope="col">Vị trí</th><th scope="col">Giường</th><th scope="col">Loại phòng</th><th scope="col">Trạng thái</th></tr></thead>
                            <tbody><c:forEach items="${beds}" var="bed"><tr>
                                <td><c:out value="${bed.building}"/> · Tầng ${bed.floor} · Phòng <c:out value="${bed.room}"/></td>
                                <th scope="row"><c:out value="${bed.bed}"/></th>
                                <td><c:out value="${bed.roomType}"/></td>
                                <td><span class="workflow-status">${bed.status == 'AVAILABLE' ? 'Còn trống' : bed.status == 'RESERVED' ? 'Đang giữ chỗ' : bed.status == 'OCCUPIED' ? 'Đang sử dụng' : ''}<c:if test="${bed.status != 'AVAILABLE' and bed.status != 'RESERVED' and bed.status != 'OCCUPIED'}"><c:out value="${bed.status}"/></c:if></span></td>
                            </tr></c:forEach></tbody>
                        </table>
                    </div>
                    <%@ include file="pagination.jspf" %>
                </c:otherwise>
            </c:choose>
        </section>
    </main>
</body>
</html>
