<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" session="false" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fmt" uri="jakarta.tags.fmt" %>
<fmt:setLocale value="vi_VN"/>
<!doctype html>
<html lang="vi">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>Báo cáo thiết bị | ElderCare</title>
    <%@ include file="stylesheet.jspf" %>
</head>
<body>
<%@ include file="app-header.jspf" %>
<main class="shell portal">
    <div class="workflow-toolbar">
        <div>
            <p class="eyebrow">Quản lý cơ sở vật chất</p>
            <h1>Báo cáo thiết bị cần kiểm tra</h1>
            <p>Nhân viên gửi báo cáo sẽ tạm ngưng thiết bị. Sau khi kiểm tra, chọn trạng thái sử dụng tiếp theo.</p>
        </div>
        <a class="button button-outline" href="${pageContext.request.contextPath}/equipment">← Danh mục thiết bị</a>
    </div>
    <c:if test="${resolved}"><p class="workflow-status" role="status">Đã ghi nhận kết quả kiểm tra và cập nhật trạng thái thiết bị.</p></c:if>
    <c:if test="${not empty error}"><p class="error" role="alert"><c:out value="${error}"/></p></c:if>
    <c:choose>
        <c:when test="${empty issues}">
            <section class="workflow-card"><h2>Không có báo cáo đang chờ</h2><p>Mọi báo cáo thiết bị đã được xử lý.</p></section>
        </c:when>
        <c:otherwise>
            <div class="workflow-list">
                <c:forEach items="${issues}" var="issue">
                    <article class="workflow-card workflow-action">
                        <div>
                            <p class="eyebrow">Báo cáo #${issue.id}</p>
                            <h2><c:out value="${issue.equipmentName}"/></h2>
                            <p class="notice-meta"><c:out value="${issue.category}"/> · Báo bởi <c:out value="${issue.reporterName}"/>
                                · <fmt:formatDate value="${issue.created}" pattern="dd/MM/yyyy HH:mm"/></p>
                        </div>
                        <p><strong>Tình trạng được báo:</strong><br><c:out value="${issue.details}"/></p>
                        <p><strong>Trạng thái hiện tại:</strong>
                            <span class="workflow-status"><c:out value="${labels[issue.displayStatus]}" default="${issue.displayStatus}"/></span>
                        </p>
                        <form class="workflow-action" method="post">
                            <input type="hidden" name="csrf" value="${csrf}">
                            <input type="hidden" name="issueId" value="${issue.id}">
                            <label>Trạng thái sau khi kiểm tra
                                <select name="status" required>
                                    <c:forEach items="${['AVAILABLE','IN_USE','OUT_OF_SERVICE','RETIRED']}" var="status">
                                        <option value="${status}" ${issue.displayStatus == status ? 'selected' : ''}><c:out value="${labels[status]}"/></option>
                                    </c:forEach>
                                </select>
                            </label>
                            <label>Ghi chú kiểm tra (không bắt buộc)
                                <textarea name="resolution" rows="2" maxlength="1000" placeholder="Ví dụ: đã thay pin; cần chờ linh kiện; kiểm tra không phát hiện lỗi"></textarea>
                            </label>
                            <button class="button" type="submit" name="action" value="resolveIssue">Ghi nhận kết quả kiểm tra</button>
                        </form>
                    </article>
                </c:forEach>
            </div>
        </c:otherwise>
    </c:choose>
    <section class="workflow-card workflow-action" style="margin-top:1rem;">
        <h2>Lịch sử kiểm tra gần đây</h2>
        <c:choose>
            <c:when test="${empty issueHistory}"><p>Chưa có báo cáo nào được xử lý.</p></c:when>
            <c:otherwise>
                <div class="workflow-list">
                    <c:forEach items="${issueHistory}" var="issue">
                        <article>
                            <strong><c:out value="${issue.equipmentName}"/></strong>
                            <p class="notice-meta"><fmt:formatDate value="${issue.created}" pattern="dd/MM/yyyy HH:mm"/> · Báo bởi <c:out value="${issue.reporterName}"/></p>
                            <p><c:out value="${issue.details}"/></p>
                            <p>Trạng thái sau kiểm tra: <span class="workflow-status"><c:out value="${labels[issue.resolvedStatus]}" default="${issue.resolvedStatus}"/></span>
                                · Xử lý bởi <c:out value="${issue.resolvedBy}"/></p>
                            <c:if test="${not empty issue.resolution}"><p>Ghi chú: <c:out value="${issue.resolution}"/></p></c:if>
                        </article>
                    </c:forEach>
                </div>
            </c:otherwise>
        </c:choose>
    </section>
</main>
</body>
</html>
