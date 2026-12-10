<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" session="false" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fmt" uri="jakarta.tags.fmt" %>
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
    <div class="workflow-toolbar">
        <div>
            <p class="eyebrow">Chăm sóc · <c:out value="${plan.elderly}"/></p>
            <h1>Lịch sử phiên bản kế hoạch</h1>
        </div>
        <a class="button button-outline" href="${careRoot}/plan/${plan.id}">Về kế hoạch</a>
    </div>
    <c:if test="${not empty error}"><p class="error" role="alert"><c:out value="${error}"/></p></c:if>
    <section class="workflow-card workflow-action" aria-labelledby="versions-title">
        <h2 id="versions-title">${versions.size()} phiên bản</h2>
        <c:forEach items="${versions}" var="version" varStatus="position">
            <details class="workflow-card workflow-action" ${position.last or version.id == plan.id ? 'open' : ''}>
                <summary>Phiên bản ${position.count} · <c:out value="${version.title}"/>
                    <span class="workflow-status"><c:out value="${labels[version.status]}" default="${version.status}"/></span>
                </summary>
                <dl class="workflow-facts">
                    <dt>Mã kế hoạch</dt><dd>#${version.id}</dd>
                    <dt>Người lập</dt><dd><c:out value="${version.author}" default="—"/></dd>
                    <dt>Thời gian áp dụng</dt><dd><c:out value="${version.starts}"/> → <c:out value="${version.ends}" default="—"/></dd>
                    <c:if test="${not empty version.feedbackAt}">
                        <dt>Phản hồi lúc</dt><dd><fmt:formatDate value="${version.feedbackAt}" pattern="dd/MM/yyyy HH:mm"/></dd>
                        <dt>Phản hồi</dt><dd><c:out value="${version.feedback}" default="Không có thêm góp ý."/></dd>
                    </c:if>
                    <c:if test="${not empty version.confirmedAt}">
                        <dt>Xác nhận lúc</dt><dd><fmt:formatDate value="${version.confirmedAt}" pattern="dd/MM/yyyy HH:mm"/></dd>
                        <dt>Người xác nhận</dt><dd><c:out value="${version.confirmer}" default="—"/></dd>
                    </c:if>
                </dl>
                <h3>Nội dung chăm sóc</h3>
                <p class="workflow-terms"><c:out value="${version.description}" default="—"/></p>
                <c:if test="${not position.first}">
                    <c:set var="previous" value="${versions[position.index - 1]}"/>
                    <details class="workflow-card">
                        <summary>Đối chiếu với phiên bản trước</summary>
                        <c:choose>
                            <c:when test="${version.title == previous.title and version.description == previous.description}">
                                <p>Tên và nội dung chăm sóc giống phiên bản trước.</p>
                            </c:when>
                            <c:otherwise>
                                <div class="workflow-columns">
                                    <div><h3>Phiên bản ${position.index}</h3><p><c:out value="${previous.title}"/></p>
                                        <p class="workflow-terms"><c:out value="${previous.description}" default="—"/></p></div>
                                    <div><h3>Phiên bản ${position.count}</h3><p><c:out value="${version.title}"/></p>
                                        <p class="workflow-terms"><c:out value="${version.description}" default="—"/></p></div>
                                </div>
                            </c:otherwise>
                        </c:choose>
                    </details>
                </c:if>
                <c:if test="${role == 'MANAGER'}">
                    <c:set var="copyError" value="${not empty error and version.id == plan.id}"/>
                    <details class="workflow-card workflow-action" ${copyError ? 'open' : ''}>
                        <summary>Dùng phiên bản này để tạo bản nháp</summary>
                        <p>Chọn kỳ áp dụng chưa có kế hoạch khác của cư dân. Bản nháp sẽ dùng tên và nội dung bên dưới.</p>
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
                <p><a class="quiet-link" href="${careRoot}/plan/${version.id}">Mở kế hoạch #${version.id}</a></p>
            </details>
        </c:forEach>
    </section>
</main>
</body>
</html>
