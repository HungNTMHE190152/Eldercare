<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" session="false" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<!doctype html>
<html lang="vi">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>Quản lý tài khoản | ElderCare</title>
    <%@ include file="stylesheet.jspf" %>
</head>
<body>
    <%@ include file="app-sidebar.jspf" %>
    <header class="site-header">
        <div class="shell header-inner">
            <%@ include file="brand.jspf" %>
            <a class="quiet-link" href="${pageContext.request.contextPath}/portal">← Khu vực quản trị</a>
            <form method="post" action="${pageContext.request.contextPath}/logout">
                <input type="hidden" name="csrf" value="${csrf}">
                <button type="submit" class="button button-outline">Đăng xuất</button>
            </form>
        </div>
    </header>
    <main class="shell portal">
        <section class="portal-banner">
            <p class="eyebrow">Quản trị viên</p>
            <h1>Quản lý tài khoản</h1>
            <p>Cấp tài khoản nội bộ, phân công chức vụ cho nhân viên và quản lý quyền đăng nhập.</p>
        </section>
        <c:if test="${not empty error}"><p class="error" role="alert"><c:out value="${error}"/></p></c:if>
        <c:if test="${not empty notice}"><p class="notice" role="status"><c:out value="${notice}"/></p></c:if>
        <section class="workflow-card workflow-action">
            <h2>Cấp tài khoản nội bộ</h2>
            <form class="workflow-action-form" method="post">
                <input type="hidden" name="csrf" value="${csrf}">
                <div class="workflow-fields">
                    <label>Họ và tên<input name="name" autocomplete="off" maxlength="150" value="<c:out value='${param.name}'/>" required></label>
                    <label>Email<input name="email" type="email" autocomplete="off" maxlength="254" value="<c:out value='${param.email}'/>" required></label>
                    <label>Vai trò<select name="role" required>
                        <c:forEach items="${internalRoles}" var="role"><option value="${role}" ${param.role == role ? 'selected' : ''}><c:out value="${roleLabels[role]}"/></option></c:forEach>
                    </select></label>
                    <label>Chức vụ <small>Dành cho vai trò Nhân viên</small><select name="position">
                        <c:forEach items="${positions}" var="position"><option value="${position}" ${param.position == position ? 'selected' : ''}><c:out value="${positionLabels[position]}"/></option></c:forEach>
                    </select></label>
                    <label>Số điện thoại <small>Không bắt buộc</small><input name="phone" type="tel" maxlength="20" value="<c:out value='${param.phone}'/>"></label>
                    <div class="workflow-wide workflow-fields">
                        <label>Mật khẩu <small>15 đến 128 ký tự</small><input name="password" type="password" autocomplete="new-password" minlength="15" maxlength="128" required></label>
                        <label>Nhập lại mật khẩu<input name="confirmPassword" type="password" autocomplete="new-password" minlength="15" maxlength="128" required></label>
                    </div>
                </div>
                <button class="button" name="action" value="create">Tạo tài khoản</button>
            </form>
        </section>
        <section class="workflow-card workflow-action">
            <h2>Cấp tài khoản cư dân</h2>
            <c:choose>
                <c:when test="${empty unlinkedResidents}"><p>Chưa có cư dân đã check-in cần cấp tài khoản.</p></c:when>
                <c:otherwise>
                    <form class="workflow-action-form" method="post">
                        <input type="hidden" name="csrf" value="${csrf}">
                        <div class="workflow-fields">
                            <label>Hồ sơ cư dân<select name="id" required>
                                <option value="">Chọn cư dân</option>
                                <c:forEach items="${unlinkedResidents}" var="resident">
                                    <option value="${resident.id}" ${param.id == resident.id ? 'selected' : ''}><c:out value="${resident.name}"/> · #${resident.id}</option>
                                </c:forEach>
                            </select></label>
                            <label>Email đăng nhập<input name="email" type="email" maxlength="254" autocomplete="off" required></label>
                            <label>Mật khẩu <small>15 đến 128 ký tự</small><input name="password" type="password" autocomplete="new-password" minlength="15" maxlength="128" required></label>
                            <label>Nhập lại mật khẩu<input name="confirmPassword" type="password" autocomplete="new-password" minlength="15" maxlength="128" required></label>
                        </div>
                        <button class="button" name="action" value="createResident">Tạo tài khoản cư dân</button>
                    </form>
                </c:otherwise>
            </c:choose>
        </section>
        <section class="workflow-action">
            <div class="workflow-toolbar">
                <h2>Danh sách tài khoản</h2>
                <form class="workflow-search" method="get">
                    <label for="account-q">Tên hoặc email</label>
                    <input id="account-q" name="q" type="search" maxlength="254" value="<c:out value='${param.q}'/>">
                    <button class="button button-outline" type="submit">Tìm</button>
                </form>
            </div>
            <c:choose>
                <c:when test="${empty accounts}"><p class="workflow-card">Không tìm thấy tài khoản phù hợp.</p></c:when>
                <c:otherwise>
                    <div class="workflow-table-wrap">
                        <table class="workflow-table">
                            <thead><tr><th scope="col">Tên và email</th><th scope="col">Vai trò</th><th scope="col">Chức vụ</th><th scope="col">Trạng thái</th><th scope="col">Thao tác</th></tr></thead>
                            <tbody>
                                <c:forEach items="${accounts}" var="user">
                                    <tr>
                                        <th scope="row"><c:out value="${user.name}"/><br><small><c:out value="${user.email}"/></small></th>
                                        <td><c:out value="${roleLabels[user.role]}" default="${user.role}"/></td>
                                        <td>
                                            <c:choose>
                                                <c:when test="${user.role == 'Staff'}">
                                                    <form class="workflow-inline" method="post">
                                                        <input type="hidden" name="csrf" value="${csrf}">
                                                        <input type="hidden" name="id" value="${user.id}">
                                                        <select name="position" aria-label="Chức vụ nhân viên">
                                                            <c:forEach items="${positions}" var="position"><option value="${position}" ${user.position == position or (empty user.position and position == 'Receptionist') ? 'selected' : ''}><c:out value="${positionLabels[position]}"/></option></c:forEach>
                                                        </select>
                                                        <button class="button button-outline" name="action" value="position">Lưu</button>
                                                    </form>
                                                </c:when>
                                                <c:otherwise>—</c:otherwise>
                                            </c:choose>
                                        </td>
                                        <td><span class="workflow-status"><c:choose>
                                            <c:when test="${user.status == 'ACTIVE'}">Hoạt động</c:when>
                                            <c:when test="${user.status == 'LOCKED'}">Đã khóa</c:when>
                                            <c:otherwise><c:out value="${user.status}"/></c:otherwise>
                                        </c:choose></span></td>
                                        <td>
                                            <c:if test="${user.role != 'Administrator' and (user.status == 'ACTIVE' or user.status == 'LOCKED')}">
                                                <form method="post">
                                                    <input type="hidden" name="csrf" value="${csrf}">
                                                    <input type="hidden" name="id" value="${user.id}">
                                                    <button class="button button-outline" name="action" value="${user.status == 'ACTIVE' ? 'lock' : 'unlock'}">${user.status == 'ACTIVE' ? 'Khóa' : 'Mở khóa'}</button>
                                                </form>
                                            </c:if>
                                        </td>
                                    </tr>
                                </c:forEach>
                            </tbody>
                        </table>
                    </div>
                    <%@ include file="pagination.jspf" %>
                </c:otherwise>
            </c:choose>
        </section>
    </main>
</body>
</html>
