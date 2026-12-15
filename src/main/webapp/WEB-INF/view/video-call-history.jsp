<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" session="false" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fmt" uri="jakarta.tags.fmt" %>
<fmt:setLocale value="vi_VN"/>
<c:set var="root" value="${pageContext.request.contextPath}/video-calls"/>
<c:set var="vcNav" value="history"/>
<!doctype html>
<html lang="vi">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>Lịch sử cuộc gọi video | ElderCare</title>
    <%@ include file="stylesheet.jspf" %>
</head>
<body>
<%@ include file="video-call-header.jspf" %>
<main class="shell portal">
    <div class="workflow-toolbar">
        <div>
            <p class="eyebrow">SW05 · Lưu trữ &amp; Tra cứu</p>
            <h1>Lịch sử cuộc gọi video</h1>
        </div>
        <a class="quiet-link" href="${root}">← Về danh sách sắp tới</a>
    </div>

    <section class="vc-stats-grid" aria-label="Thống kê lịch sử gọi video">
        <article class="workflow-card vc-stat">
            <small>Tổng cuộc gọi đã đóng</small>
            <strong>${totalCount}</strong>
        </article>
        <article class="workflow-card vc-stat">
            <small>Đã hoàn thành</small>
            <strong>${completedCount}</strong>
        </article>
        <article class="workflow-card vc-stat">
            <small>Đã hủy / Từ chối</small>
            <strong>${cancelledCount}</strong>
        </article>
        <article class="workflow-card vc-stat">
            <small>Bỏ lỡ (MISSED)</small>
            <strong>${missedCount}</strong>
        </article>
        <article class="workflow-card vc-stat">
            <small>Tổng thời lượng thực tế</small>
            <strong><c:out value="${totalDurationText}"/></strong>
        </article>
    </section>

    <div class="workflow-toolbar">
        <nav class="workflow-tabs" style="margin:0" aria-label="Lọc lịch sử theo kết quả">
            <a href="${root}/history?status=all&amp;q=<c:out value='${searchQuery}'/>" ${selectedStatus == 'all' ? 'aria-current="page"' : ''}>Tất cả <strong>${totalCount}</strong></a>
            <a href="${root}/history?status=COMPLETED&amp;q=<c:out value='${searchQuery}'/>" ${selectedStatus == 'COMPLETED' ? 'aria-current="page"' : ''}>Hoàn thành <strong>${completedCount}</strong></a>
            <a href="${root}/history?status=CANCELLED&amp;q=<c:out value='${searchQuery}'/>" ${selectedStatus == 'CANCELLED' ? 'aria-current="page"' : ''}>Đã hủy <strong>${cancelledCount}</strong></a>
            <a href="${root}/history?status=MISSED&amp;q=<c:out value='${searchQuery}'/>" ${selectedStatus == 'MISSED' ? 'aria-current="page"' : ''}>Bỏ lỡ <strong>${missedCount}</strong></a>
        </nav>
        <form method="get" action="${root}/history" class="workflow-search">
            <input type="hidden" name="status" value="<c:out value='${selectedStatus}'/>">
            <input name="q" type="search" maxlength="100" placeholder="Tìm cư dân, người thân, nhân viên, mã phòng..." value="<c:out value='${searchQuery}'/>">
            <button class="button button-outline" type="submit">Tìm kiếm</button>
        </form>
    </div>

    <c:choose>
        <c:when test="${empty historyCalls}">
            <p class="workflow-card">Không có bản ghi lịch sử cuộc gọi nào khớp bộ lọc hiện tại.</p>
        </c:when>
        <c:otherwise>
            <div class="workflow-table-wrap">
                <table class="workflow-table">
                    <thead>
                    <tr>
                        <th scope="col">Cuộc gọi</th>
                        <th scope="col">Giờ hẹn &amp; Thực tế</th>
                        <th scope="col">Nhân viên hỗ trợ</th>
                        <th scope="col">Ý kiến cư dân</th>
                        <th scope="col">Kết quả</th>
                    </tr>
                    </thead>
                    <tbody>
                    <c:forEach items="${historyCalls}" var="entry">
                        <tr>
                            <th scope="row">
                                <a href="${root}/${entry.id}">#<c:out value="${entry.id}"/> · <c:out value="${entry.elderly}"/></a>
                                <br><small>Người thân: <c:out value="${entry.family}"/> (<c:out value="${entry.relationship}"/>)</small>
                                <c:if test="${not empty entry.sessionCode}">
                                    <br><small>Phòng: <code><c:out value="${entry.sessionCode}"/></code></small>
                                </c:if>
                            </th>
                            <td>
                                <c:if test="${not empty entry.scheduledAt}">
                                    Hẹn: <fmt:formatDate value="${entry.scheduledAt}" pattern="dd/MM/yyyy HH:mm"/> (${empty entry.duration ? 30 : entry.duration}p)
                                </c:if>
                                <c:if test="${not empty entry.startedAt}">
                                    <br><small>Gọi: <fmt:formatDate value="${entry.startedAt}" pattern="HH:mm:ss"/> → <fmt:formatDate value="${entry.endedAt}" pattern="HH:mm:ss"/></small>
                                </c:if>
                                <c:if test="${not empty entry.actualDurationText}">
                                    <br><small><strong>Thực tế: <c:out value="${entry.actualDurationText}"/></strong></small>
                                </c:if>
                            </td>
                            <td>
                                <c:choose>
                                    <c:when test="${entry.directCallback}">Gọi trực tiếp</c:when>
                                    <c:otherwise><c:out value="${entry.staff}" default="—"/></c:otherwise>
                                </c:choose>
                            </td>
                            <td><c:out value="${entry.elderlyConsentLabel}"/></td>
                            <td>
                                <span class="workflow-status ${entry.status == 'COMPLETED' ? '' : 'vc-status-danger'}">
                                    <c:out value="${entry.statusLabel}"/>
                                </span>
                                <br><a class="quiet-link" href="${root}/${entry.id}"><small>Xem nhật ký →</small></a>
                                <c:if test="${entry.canDirectCallback and (role == 'FAMILY' or role == 'ELDERLY')}">
                                    <form method="post" action="${root}/${entry.id}" style="margin-top:.4rem">
                                        <input type="hidden" name="csrf" value="${csrf}">
                                        <button class="button button-small" name="action" value="recall" type="submit">Gọi lại trực tiếp</button>
                                    </form>
                                </c:if>
                            </td>
                        </tr>
                    </c:forEach>
                    </tbody>
                </table>
            </div>
        </c:otherwise>
    </c:choose>
</main>
</body>
</html>
