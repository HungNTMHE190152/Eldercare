<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" session="false" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fmt" uri="jakarta.tags.fmt" %>
<%@ taglib prefix="fn" uri="jakarta.tags.functions" %>
<fmt:setLocale value="vi_VN"/>
<c:set var="ctx" value="${pageContext.request.contextPath}"/>
<!doctype html>
<html lang="vi">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>Thuốc | ElderCare</title>
    <%@ include file="stylesheet.jspf" %>
</head>
<body>
<%@ include file="app-header.jspf" %>
<main class="shell portal">
    <div class="workflow-toolbar workflow-toolbar-compact">
        <div>
            <p class="eyebrow">${role == 'FAMILY' ? 'Người thân' : role == 'DOCTOR' ? 'Bác sĩ' : nurse ? 'Điều dưỡng' : 'Nhân viên chăm sóc'}</p>
            <h1>${role == 'FAMILY' ? 'Đơn thuốc của người thân' : role == 'DOCTOR' ? 'Câu hỏi về đơn thuốc' : 'Thuốc và lịch dùng thuốc'}</h1>
        </div>
    </div>
    <c:if test="${not empty error}"><p class="error" role="alert"><c:out value="${error}"/></p></c:if>
    <c:if test="${empty error and not empty param.done}">
        <p class="notice" role="status">${param.done == 'confirm' ? 'Đã xác nhận đơn thuốc. Điều dưỡng đã được thông báo để chuẩn bị nhận thuốc.'
            : param.done == 'ask' ? 'Đã gửi câu hỏi cho bác sĩ. Bạn sẽ nhận thông báo khi bác sĩ trả lời.'
            : param.done == 'answer' ? 'Đã gửi câu trả lời cho gia đình.'
            : param.done == 'accept' ? 'Đã nhận thuốc và cộng vào tồn kho.'
            : param.done == 'reject' ? 'Đã từ chối thuốc và thông báo gia đình bổ sung hoặc thay thế.'
            : param.done == 'give' ? 'Đã ghi nhận cư dân dùng thuốc.'
            : param.done == 'refuse' ? 'Đã ghi nhận cư dân từ chối thuốc.'
            : param.done == 'miss' ? 'Đã ghi nhận lượt thuốc bị bỏ lỡ.' : ''}
            <c:if test="${not empty param.missing}"> Còn thiếu <c:out value="${param.missing}"/> cho cả đợt, gia đình đã được thông báo.</c:if></p>
    </c:if>

    <%-- Family and doctor: prescriptions grouped by exam --%>
    <c:if test="${role == 'FAMILY' or role == 'DOCTOR'}">
        <c:if test="${role == 'FAMILY'}">
            <p class="notice">Gia đình kiểm tra đơn, xác nhận rồi tự mua thuốc theo đơn tại nhà thuốc và gửi cho điều dưỡng của trung tâm.
                Điều dưỡng sẽ kiểm tra tên thuốc, hàm lượng, bao bì và hạn dùng khi nhận.</p>
        </c:if>
        <c:if test="${empty orders}"><p>${role == 'FAMILY' ? 'Chưa có đơn thuốc nào.' : 'Không có câu hỏi nào đang chờ bạn trả lời.'}</p></c:if>
        <div class="med-order">
        <c:forEach items="${orders}" var="order">
            <section class="workflow-card workflow-action">
                <h2><c:out value="${order.elderly}"/></h2>
                <p>Khám ngày <fmt:formatDate value="${order.examined}" pattern="dd/MM/yyyy"/> · <c:out value="${order.doctor}" default="—"/>
                    · <span class="workflow-status${order.status == 'WAITING_FAMILY' or order.status == 'QUESTION' ? ' status-warn' : ''}"><c:out value="${medStatuses[order.status]}"/></span></p>
                <p><strong>Chẩn đoán:</strong> <c:out value="${order.findings}" default="—"/></p>
                <div class="workflow-table-wrap"><table class="workflow-table">
                    <thead><tr><th scope="col">Thuốc</th><th scope="col">Cách dùng</th><th scope="col">Hướng dẫn</th><th scope="col">Trạng thái</th></tr></thead>
                    <tbody><c:forEach items="${order.items}" var="med"><tr>
                        <th scope="row"><c:out value="${med.name}"/> <c:out value="${med.strength}"/></th>
                        <td><c:out value="${med.line}"/><br><small>Cần mua: ${med.needed} <c:out value="${med.unit}"/></small></td>
                        <td><c:out value="${med.instructions}" default="—"/></td>
                        <td><span class="workflow-status"><c:out value="${medStatuses[med.status]}"/></span>
                            <c:if test="${med.status == 'ACTIVE'}"><br><small>Còn ${med.stock} <c:out value="${med.unit}"/></small></c:if></td>
                    </tr></c:forEach></tbody>
                </table></div>
                <c:if test="${not empty order.question}">
                    <dl class="workflow-facts">
                        <dt>Câu hỏi của gia đình</dt><dd><c:out value="${order.question}"/></dd>
                        <dt>Bác sĩ trả lời</dt><dd><c:out value="${order.answer}" default="Đang chờ bác sĩ trả lời."/></dd>
                    </dl>
                </c:if>
                <c:if test="${role == 'FAMILY' and order.status == 'WAITING_FAMILY'}">
                    <form method="post" class="workflow-action-form">
                        <input type="hidden" name="csrf" value="${csrf}"><input type="hidden" name="exam" value="${order.exam}">
                        <label>Có thắc mắc về đơn thuốc? Gửi câu hỏi cho bác sĩ<textarea name="question" maxlength="2000"><c:out value="${param.exam == order.exam.toString() ? param.question : ''}"/></textarea></label>
                        <div class="actions">
                            <button class="button" name="action" value="confirm" formnovalidate>Xác nhận đơn và mua thuốc</button>
                            <button class="button button-outline" name="action" value="ask">Gửi câu hỏi cho bác sĩ</button>
                        </div>
                    </form>
                </c:if>
                <c:if test="${role == 'DOCTOR' and order.status == 'QUESTION'}">
                    <form method="post" class="workflow-action-form">
                        <input type="hidden" name="csrf" value="${csrf}"><input type="hidden" name="exam" value="${order.exam}">
                        <label>Trả lời gia đình<textarea name="answer" maxlength="2000" required><c:out value="${param.exam == order.exam.toString() ? param.answer : ''}"/></textarea></label>
                        <button class="button" name="action" value="answer">Gửi câu trả lời</button>
                    </form>
                </c:if>
            </section>
        </c:forEach>
        </div>
    </c:if>

    <%-- Nurse and caregiver: today's doses --%>
    <c:if test="${role == 'STAFF'}">
        <section class="workflow-card workflow-action">
            <h2>Thuốc hôm nay</h2>
            <c:if test="${not nurse}"><p>Chỉ điều dưỡng ghi nhận cho uống thuốc. Bạn có thể xem giờ uống để nhắc cư dân.</p></c:if>
            <c:choose>
                <c:when test="${empty doses}"><p>Hôm nay không có lượt dùng thuốc nào.</p></c:when>
                <c:otherwise>
                    <div class="workflow-table-wrap"><table class="workflow-table">
                        <thead><tr><th scope="col">Giờ</th><th scope="col">Cư dân</th><th scope="col">Thuốc và liều</th><th scope="col">Trạng thái</th>${nurse ? '<th scope="col">Ghi nhận</th>' : ''}</tr></thead>
                        <tbody><c:forEach items="${doses}" var="dose">
                            <tr class="${dose.status == 'PENDING' and dose.late ? 'dose-late' : ''}">
                                <th scope="row"><fmt:formatDate value="${dose.scheduled}" pattern="HH:mm"/>
                                    <c:if test="${dose.status == 'PENDING' and dose.late}"><br><small>Quá giờ</small></c:if></th>
                                <td><c:out value="${dose.elderly}"/><br><small><c:out value="${dose.room}" default=""/></small></td>
                                <td><strong><c:out value="${dose.name}"/> <c:out value="${dose.strength}"/></strong><br>
                                    ${dose.dosage} <c:out value="${dose.unit}"/> · <c:out value="${routes[dose.route]}"/>
                                    <c:if test="${not empty dose.instructions}"><br><small><c:out value="${dose.instructions}"/></small></c:if></td>
                                <td><span class="workflow-status${dose.status == 'GIVEN' ? '' : dose.status == 'PENDING' ? ' status-muted' : ' status-alert'}"><c:out value="${doseStatuses[dose.status]}"/></span>
                                    <c:if test="${dose.status != 'PENDING'}"><br><small><fmt:formatDate value="${dose.given}" pattern="HH:mm"/> · <c:out value="${dose.nurse}"/></small>
                                        <c:if test="${not empty dose.notes}"><br><small><c:out value="${dose.notes}"/></small></c:if></c:if></td>
                                <c:if test="${nurse}"><td>
                                    <c:choose>
                                        <c:when test="${dose.status == 'PENDING' and dose.due}">
                                            <form method="post" class="med-dose-actions">
                                                <input type="hidden" name="csrf" value="${csrf}"><input type="hidden" name="dose" value="${dose.id}">
                                                <input name="note" maxlength="500" placeholder="Ghi chú hoặc lý do từ chối" aria-label="Ghi chú">
                                                <button class="button" name="action" value="give">Đã uống</button>
                                                <button class="button button-outline" name="action" value="refuse">Từ chối</button>
                                                <button class="button button-outline" name="action" value="miss">Bỏ lỡ</button>
                                            </form>
                                        </c:when>
                                        <c:when test="${dose.status == 'PENDING'}"><small>Chưa đến giờ</small></c:when>
                                        <c:otherwise>—</c:otherwise>
                                    </c:choose>
                                </td></c:if>
                            </tr>
                        </c:forEach></tbody>
                    </table></div>
                    <p><small>Lượt chưa ghi nhận sau giờ uống 2 tiếng tự chuyển sang Bỏ lỡ. Từ chối 3 lượt liên tiếp sẽ báo bác sĩ và gia đình.</small></p>
                </c:otherwise>
            </c:choose>
        </section>

        <c:if test="${nurse}">
            <section class="workflow-card workflow-action">
                <h2>Tiếp nhận thuốc và tồn kho</h2>
                <c:choose>
                    <c:when test="${empty stock}"><p>Chưa có đơn thuốc nào đã được gia đình xác nhận.</p></c:when>
                    <c:otherwise><div class="exam-list"><c:forEach items="${stock}" var="med">
                        <details class="exam-item" ${param.prescription == med.id.toString() ? 'open' : ''}>
                            <summary>
                                <strong><c:out value="${med.elderly}"/></strong>
                                <span><c:out value="${med.name}"/> <c:out value="${med.strength}"/></span>
                                <span class="workflow-status${med.status == 'CONFIRMED' ? ' status-warn' : ''}"><c:out value="${medStatuses[med.status]}"/></span>
                                <span class="exam-doctor">Tồn ${med.stock} / cần ${med.needed} <c:out value="${med.unit}"/></span>
                                <c:if test="${not empty med.shortage}"><span class="workflow-status status-alert">Thiếu ${med.shortage} <c:out value="${med.unit}"/></span></c:if>
                                <span class="exam-edit">Nhận thuốc</span>
                            </summary>
                            <form method="post" class="workflow-action-form">
                                <p><c:out value="${med.line}"/><c:if test="${not empty med.instructions}"> · <c:out value="${med.instructions}"/></c:if></p>
                                <input type="hidden" name="csrf" value="${csrf}"><input type="hidden" name="prescription" value="${med.id}">
                                <div class="workflow-fields">
                                    <label>Người giao thuốc<select name="supplier" required>
                                        <c:forEach items="${med.suppliers}" var="family"><option value="${family.id}" ${param.prescription == med.id.toString() and param.supplier == family.id.toString() ? 'selected' : ''}><c:out value="${family.name}"/></option></c:forEach>
                                    </select></label>
                                    <label>Số lượng nhận (<c:out value="${med.unit}"/>)<input name="quantity" inputmode="decimal" required value="<c:out value='${param.prescription == med.id.toString() ? param.quantity : ""}'/>"></label>
                                    <label>Hạn sử dụng<input name="expiry" type="date" required value="<c:out value='${param.prescription == med.id.toString() ? param.expiry : ""}'/>"></label>
                                </div>
                                <fieldset class="med-section">
                                    <legend>Kiểm tra trước khi nhận (đối chiếu nhãn thuốc với đơn)</legend>
                                    <%-- Keeps the ticks of this prescription when the form comes back with an error. --%>
                                    <c:set var="ticked" value="${param.prescription == med.id.toString() and not empty paramValues.check ? fn:join(paramValues.check, ',') : ''}"/>
                                    <label class="med-check"><input type="checkbox" name="check" value="name" ${fn:contains(ticked, 'name') ? 'checked' : ''}> Đúng tên thuốc: <c:out value="${med.name}"/></label>
                                    <label class="med-check"><input type="checkbox" name="check" value="strength" ${fn:contains(ticked, 'strength') ? 'checked' : ''}> Đúng hàm lượng: <c:out value="${med.strength}" default="theo đơn"/></label>
                                    <label class="med-check"><input type="checkbox" name="check" value="package" ${fn:contains(ticked, 'package') ? 'checked' : ''}> Bao bì nguyên vẹn, nhãn rõ ràng</label>
                                    <p><small>Hạn sử dụng phải từ ngày kết thúc đơn <fmt:formatDate value="${med.ends}" pattern="dd/MM/yyyy"/> trở đi.</small></p>
                                </fieldset>
                                <label>Lý do từ chối (bắt buộc khi từ chối)<textarea name="reason" maxlength="500"><c:out value="${param.prescription == med.id.toString() ? param.reason : ''}"/></textarea></label>
                                <div class="actions">
                                    <button class="button" name="action" value="accept">Chấp nhận và nhập kho</button>
                                    <button class="button button-outline" name="action" value="reject">Từ chối thuốc</button>
                                </div>
                                <c:if test="${not empty med.receipts}">
                                    <h3>Lịch sử nhận thuốc</h3>
                                    <ul class="workflow-services"><c:forEach items="${med.receipts}" var="receipt"><li>
                                        <fmt:formatDate value="${receipt.received}" pattern="dd/MM/yyyy HH:mm"/> · ${receipt.quantity.stripTrailingZeros().toPlainString()} <c:out value="${med.unit}"/>
                                        · <c:out value="${receipt.supplier}"/> giao · <c:out value="${receipt.receiver}"/> nhận
                                        · <span class="workflow-status${receipt.status == 'REJECTED' ? ' status-alert' : ''}">${receipt.status == 'ACCEPTED' ? 'Đã nhận' : 'Từ chối'}</span>
                                        <c:if test="${not empty receipt.notes}"> · <c:out value="${receipt.notes}"/></c:if>
                                    </li></c:forEach></ul>
                                </c:if>
                            </form>
                        </details>
                    </c:forEach></div></c:otherwise>
                </c:choose>
            </section>
        </c:if>
    </c:if>
</main>
</body>
</html>
