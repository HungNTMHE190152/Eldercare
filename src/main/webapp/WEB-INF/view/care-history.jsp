<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" session="false" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fmt" uri="jakarta.tags.fmt" %>
<%@ taglib prefix="fn" uri="jakarta.tags.functions" %>
<fmt:setLocale value="vi_VN"/>
<fmt:setTimeZone value="Asia/Ho_Chi_Minh"/>
<c:set var="careRoot" value="${pageContext.request.contextPath}/care"/>
<!doctype html>
<html lang="vi">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>Lịch sử phiên bản kế hoạch | ElderCare</title>
    <%@ include file="stylesheet.jspf" %>
</head>
<body>
<%@ include file="app-header.jspf" %>
<main class="shell portal">
    <div class="workflow-toolbar workflow-toolbar-compact">
        <div>
            <p class="eyebrow">Kế hoạch chăm sóc</p>
            <h1>Lịch sử phiên bản kế hoạch</h1>
        </div>
        <a class="button button-outline" href="${careRoot}/plan/${plan.id}">Về kế hoạch</a>
    </div>
    <c:if test="${not empty error}"><p class="error" role="alert"><c:out value="${error}"/></p></c:if>
    <c:if test="${not empty versions}">
        <c:set var="latestVersion" value="${versions[versions.size() - 1]}"/>
        <header class="draft-resident history-overview">
            <div>
                <p><c:out value="${plan.elderly}"/></p>
                <h2><c:out value="${latestVersion.title}"/></h2>
                <p>${versions.size()} phiên bản · Bản mới nhất #${latestVersion.id}</p>
            </div>
            <span class="workflow-status"><c:out value="${labels[latestVersion.status]}" default="${latestVersion.status}"/></span>
        </header>
    </c:if>
    <section class="history-versions" aria-labelledby="versions-title">
        <h2 id="versions-title">Các phiên bản đã lưu</h2>
        <c:if test="${empty versions}"><p class="workflow-card">Chưa có phiên bản để hiển thị.</p></c:if>
        <c:forEach items="${versions}" var="version" varStatus="position">
            <fmt:parseDate parseLocale="en" value="${version.starts}" pattern="yyyy-MM-dd" var="versionStart"/>
            <fmt:parseDate parseLocale="en" value="${version.ends}" pattern="yyyy-MM-dd" var="versionEnd"/>
            <details class="workflow-card history-version" ${position.last or version.id == plan.id ? 'open' : ''}>
                <summary>
                    <span class="history-version-title">
                        <small>Phiên bản ${position.count} · #${version.id}${position.last ? ' · Mới nhất' : ''}</small>
                        <strong><c:out value="${version.title}"/></strong>
                    </span>
                    <span class="workflow-status ${version.status == 'WAITING_FEEDBACK' ? 'status-warn' : version.status == 'REVISION_REQUIRED' ? 'status-alert' : ''}"><c:out value="${labels[version.status]}" default="${version.status}"/></span>
                </summary>
                <div class="history-version-body">
                    <dl class="draft-fact-grid">
                        <div><dt>Bắt đầu áp dụng</dt><dd><fmt:formatDate value="${versionStart}" pattern="dd/MM/yyyy"/></dd></div>
                        <div><dt>Kết thúc dự kiến</dt><dd><c:choose><c:when test="${empty versionEnd}">Chưa xác định</c:when><c:otherwise><fmt:formatDate value="${versionEnd}" pattern="dd/MM/yyyy"/></c:otherwise></c:choose></dd></div>
                        <div><dt>Người lập</dt><dd><c:out value="${version.author}" default="—"/></dd></div>
                        <c:if test="${not empty version.confirmedAt}">
                            <div><dt>Người xác nhận</dt><dd><c:out value="${version.confirmer}" default="—"/><br><fmt:formatDate value="${version.confirmedAt}" pattern="dd/MM/yyyy HH:mm"/></dd></div>
                        </c:if>
                    </dl>
                    <div class="history-version-columns">
                        <section class="history-version-content">
                            <h3>Hoạt động chăm sóc</h3>
                            <c:set var="activityText" value="${version.description}"/>
                            <%@ include file="care-plan-activities.jspf" %>
                        </section>
                        <section class="history-feedback">
                            <h3>Phản hồi của người thân</h3>
                            <c:if test="${not empty version.feedbackAt}"><small>Phản hồi gần nhất · <fmt:formatDate value="${version.feedbackAt}" pattern="dd/MM/yyyy HH:mm"/></small></c:if>
                            <c:set var="feedbackText" value="${version.feedback}"/>
                            <c:set var="feedbackTime" value="${version.feedbackAt}"/>
                            <%@ include file="care-feedback-entries.jspf" %>
                        </section>
                    </div>
                <c:if test="${not position.first}">
                    <c:set var="previous" value="${versions[position.index - 1]}"/>
                    <c:set var="periodChanged" value="${version.starts != previous.starts or version.ends != previous.ends}"/>
                    <details class="history-panel">
                        <summary>Đối chiếu với phiên bản trước</summary>
                        <c:if test="${version.title != previous.title or version.description != previous.description or periodChanged}">
                            <p class="history-changes">
                                ${version.title != previous.title ? 'Tên kế hoạch đã thay đổi. ' : ''}
                                ${version.description != previous.description ? 'Nội dung chăm sóc đã thay đổi. ' : ''}
                                ${periodChanged ? 'Kỳ áp dụng đã thay đổi.' : ''}
                            </p>
                        </c:if>
                        <c:choose>
                            <c:when test="${version.title == previous.title and version.description == previous.description and not periodChanged}">
                                <p>Tên, kỳ áp dụng và nội dung chăm sóc giống phiên bản trước.</p>
                            </c:when>
                            <c:otherwise>
                                <div class="history-compare">
                                    <div><h3>Phiên bản ${position.index}</h3><p><c:out value="${previous.title}"/></p>
                                        <c:if test="${periodChanged}">
                                            <fmt:parseDate parseLocale="en" value="${previous.starts}" pattern="yyyy-MM-dd" var="previousStart"/>
                                            <fmt:parseDate parseLocale="en" value="${previous.ends}" pattern="yyyy-MM-dd" var="previousEnd"/>
                                            <p class="history-period"><fmt:formatDate value="${previousStart}" pattern="dd/MM/yyyy"/> – <c:choose><c:when test="${empty previousEnd}">Chưa xác định</c:when><c:otherwise><fmt:formatDate value="${previousEnd}" pattern="dd/MM/yyyy"/></c:otherwise></c:choose></p>
                                        </c:if>
                                        <p class="workflow-terms"><c:out value="${previous.description}" default="—"/></p></div>
                                    <div><h3>Phiên bản ${position.count}</h3><p><c:out value="${version.title}"/></p>
                                        <c:if test="${periodChanged}"><p class="history-period"><fmt:formatDate value="${versionStart}" pattern="dd/MM/yyyy"/> – <c:choose><c:when test="${empty versionEnd}">Chưa xác định</c:when><c:otherwise><fmt:formatDate value="${versionEnd}" pattern="dd/MM/yyyy"/></c:otherwise></c:choose></p></c:if>
                                        <p class="workflow-terms"><c:out value="${version.description}" default="—"/></p></div>
                                </div>
                            </c:otherwise>
                        </c:choose>
                    </details>
                </c:if>
                <c:if test="${role == 'MANAGER'}">
                    <c:set var="copyError" value="${not empty error and version.id == plan.id}"/>
                    <details class="history-panel workflow-action" ${copyError ? 'open' : ''}>
                        <summary>Dùng phiên bản này để tạo bản nháp</summary>
                        <p>Chọn kỳ áp dụng chưa có kế hoạch khác của người già. Bản nháp sẽ dùng tên và nội dung bên dưới.</p>
                        <form class="workflow-action-form" method="post" action="${careRoot}/plan/${version.id}/history">
                            <input type="hidden" name="csrf" value="${csrf}">
                            <label>Tên kế hoạch<input name="title" maxlength="150" required
                                value="<c:out value='${copyError ? param.title : version.title}'/>"></label>
                            <div class="workflow-fields">
                                <label>Bắt đầu<input name="starts" type="date" min="${today}" required
                                    value="<c:out value='${copyError ? param.starts : ""}'/>"></label>
                                <label>Kết thúc<input name="ends" type="date" min="${today}" required
                                    value="<c:out value='${copyError ? param.ends : ""}'/>"></label>
                            </div>
                            <label>Nội dung chăm sóc<textarea name="description" maxlength="6000" rows="5" required><c:out value="${copyError ? param.description : version.description}"/></textarea></label>
                            <button class="button" name="action" value="copyDraft">Tạo bản nháp mới</button>
                        </form>
                    </details>
                </c:if>
                    <p><a class="button button-outline button-compact" href="${careRoot}/plan/${version.id}">Mở kế hoạch #${version.id}</a></p>
                </div>
            </details>
        </c:forEach>
    </section>
</main>
</body>
</html>
