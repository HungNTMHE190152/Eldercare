<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" session="false" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fmt" uri="jakarta.tags.fmt" %>
<fmt:setLocale value="vi_VN"/>
<!doctype html>
<html lang="vi">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>Đăng ký lưu trú | ElderCare</title>
    <%@ include file="stylesheet.jspf" %>
</head>
<body>
    <%@ include file="admission-header.jspf" %>
    <main class="shell portal">
        <div class="workflow-toolbar">
            <div><p class="eyebrow">Dành cho người thân</p><h1>Đăng ký lưu trú</h1></div>
            <a class="quiet-link" href="${pageContext.request.contextPath}/admissions">← Danh sách hồ sơ</a>
        </div>
        <p>Điền thông tin người cao tuổi, chọn dịch vụ và tải giấy tờ xác minh. Nhân viên sẽ kiểm tra trước khi chuyển yêu cầu cho quản lý.</p>
        <c:if test="${not empty error}"><p class="error" role="alert"><c:out value="${error}"/></p></c:if>
        <form class="workflow-form" method="post" enctype="multipart/form-data">
            <input type="hidden" name="csrf" value="${csrf}">
            <fieldset class="workflow-card">
                <legend>Thông tin người cao tuổi</legend>
                <div class="workflow-fields">
                    <label>Họ tên<input name="name" maxlength="150" value="<c:out value='${param.name}'/>" required></label>
                    <label>Ngày sinh<input type="date" name="birth" max="${today}" value="<c:out value='${param.birth}'/>" required></label>
                    <label>Giới tính<select name="gender" required>
                        <option value="">Chọn giới tính</option>
                        <c:forEach items="${['Nam', 'Nữ', 'Khác']}" var="gender">
                            <option value="${gender}" ${param.gender == gender ? 'selected' : ''}>${gender}</option>
                        </c:forEach>
                    </select></label>
                    <label>Địa chỉ<input name="address" maxlength="500" value="<c:out value='${param.address}'/>" required></label>
                    <label>Tiền sử bệnh <small>(nếu có)</small><textarea name="history" maxlength="4000"><c:out value="${param.history}"/></textarea></label>
                    <label>Dị ứng <small>(nếu có)</small><textarea name="allergies" maxlength="2000"><c:out value="${param.allergies}"/></textarea></label>
                </div>
            </fieldset>
            <fieldset class="workflow-card">
                <legend>Mối quan hệ và giấy tờ</legend>
                <div class="workflow-fields">
                    <label>Mối quan hệ<input name="relationship" maxlength="50" placeholder="Ví dụ: Con ruột" value="<c:out value='${param.relationship}'/>" required></label>
                    <label>Căn cứ đại diện <small>(nếu có)</small><input name="authority" maxlength="255" value="<c:out value='${param.authority}'/>"></label>
                    <label>Giấy tờ xác minh <small>PDF, tối đa 5 MB</small><input type="file" name="proof" accept="application/pdf,.pdf" required></label>
                    <label>Hồ sơ y tế <small>PDF, tối đa 5 MB, không bắt buộc</small><input type="file" name="medical" accept="application/pdf,.pdf"></label>
                </div>
                <p class="workflow-hint">Nếu có nhiều giấy tờ xác minh, hãy gộp thành một tệp PDF trước khi gửi.</p>
            </fieldset>
            <fieldset class="workflow-card">
                <legend>Nhu cầu lưu trú</legend>
                <div class="workflow-fields">
                    <label>Ngày dự kiến tiếp nhận<input type="date" name="starts" min="${today}" value="<c:out value='${param.starts}'/>" required></label>
                    <label>Ngày dự kiến kết thúc<input type="date" name="ends" min="${today}" value="<c:out value='${param.ends}'/>" required></label>
                    <label class="workflow-wide">Loại phòng<select name="roomType" required>
                        <option value="">Chọn loại phòng</option>
                        <c:forEach items="${roomTypes}" var="room">
                            <option value="${room.id}" ${param.roomType == room.id.toString() ? 'selected' : ''}><c:out value="${room.label}"/> · <fmt:formatNumber value="${room.price}"/> ₫/tháng</option>
                        </c:forEach>
                    </select></label>
                    <label class="workflow-wide">Nhu cầu chăm sóc hoặc yêu cầu đặc biệt<textarea name="care" maxlength="4000"><c:out value="${param.care}"/></textarea></label>
                </div>
                <h2 class="workflow-subheading">Dịch vụ kèm theo</h2>
                <div class="workflow-options">
                    <c:forEach items="${services}" var="service">
                        <c:set var="selected" value="${false}"/>
                        <c:forEach items="${paramValues.service}" var="choice">
                            <c:if test="${choice == service.id.toString()}"><c:set var="selected" value="${true}"/></c:if>
                        </c:forEach>
                        <label><input type="checkbox" name="service" value="${service.id}" ${selected ? 'checked' : ''}>
                            <span><c:out value="${service.label}"/><small><fmt:formatNumber value="${service.price}"/> ₫/tháng</small></span>
                        </label>
                    </c:forEach>
                </div>
            </fieldset>
            <div class="actions"><button class="button" type="submit">Gửi yêu cầu lưu trú</button></div>
        </form>
    </main>
</body>
</html>
