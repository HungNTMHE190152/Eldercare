<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" session="false" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fmt" uri="jakarta.tags.fmt" %>
<fmt:setLocale value="vi_VN"/>
<c:set var="status" value="${entry.status}"/>
<!doctype html>
<html lang="vi">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>Hồ sơ lưu trú · <c:out value="${entry.elderly}"/> | ElderCare</title>
    <%@ include file="stylesheet.jspf" %>
</head>
<body>
    <%@ include file="admission-header.jspf" %>
    <main class="shell portal">
        <div class="workflow-toolbar">
            <div><p class="eyebrow">Hồ sơ lưu trú<c:if test="${navUser.role != 'FAMILY'}"> #${entry.id}</c:if></p><h1><c:out value="${entry.elderly}"/></h1></div>
            <a class="quiet-link" href="${pageContext.request.contextPath}/admissions">← Danh sách hồ sơ</a>
        </div>
        <p class="workflow-status"><c:out value="${statuses[status]}" default="${status}"/></p>
        <c:if test="${not empty error}"><p class="error" role="alert"><c:out value="${error}"/></p></c:if>
        <c:if test="${not empty entry.reviewNote}"><p class="notice"><strong>Ghi chú hồ sơ</strong><br><c:out value="${entry.reviewNote}"/></p></c:if>

        <div class="workflow-columns">
            <section class="workflow-card">
                <h2>Thông tin người cao tuổi</h2>
                <dl class="workflow-facts">
                    <dt>Ngày sinh</dt><dd><c:if test="${not empty entry.birth}"><fmt:parseDate parseLocale="en" value="${entry.birth}" pattern="yyyy-MM-dd" var="birthDate" type="date"/><fmt:formatDate value="${birthDate}" pattern="dd/MM/yyyy"/></c:if></dd>
                    <dt>Giới tính</dt><dd><c:out value="${entry.gender}"/></dd>
                    <dt>Địa chỉ</dt><dd><c:out value="${entry.address}" default="—"/></dd>
                    <dt>Tiền sử bệnh</dt><dd><c:out value="${entry.history}" default="—"/></dd>
                    <dt>Dị ứng</dt><dd><c:out value="${entry.allergies}" default="—"/></dd>
                    <dt>Nhu cầu chăm sóc</dt><dd><c:out value="${entry.care}" default="—"/></dd>
                </dl>
            </section>
            <section class="workflow-card">
                <h2>Liên hệ và giấy tờ</h2>
                <dl class="workflow-facts">
                    <dt>Người thân</dt><dd><c:out value="${entry.family}"/></dd>
                    <dt>Email</dt><dd><c:out value="${entry.email}"/></dd>
                    <dt>Điện thoại</dt><dd><c:out value="${entry.phone}" default="—"/></dd>
                    <dt>Mối quan hệ</dt><dd><c:out value="${entry.relationship}"/></dd>
                    <dt>Căn cứ đại diện</dt><dd><c:out value="${entry.authority}" default="—"/></dd>
                    <dt>Giấy tờ xác minh</dt><dd><c:if test="${not empty entry.proof}"><a href="${entry.id}/proof">Tải PDF xác minh</a></c:if><c:if test="${empty entry.proof}">—</c:if></dd>
                    <dt>Hồ sơ y tế</dt><dd><c:if test="${not empty entry.medical}"><a href="${entry.id}/medical">Tải PDF hồ sơ y tế</a></c:if><c:if test="${empty entry.medical}">—</c:if></dd>
                </dl>
            </section>
            <section class="workflow-card">
                <h2>Phòng và dịch vụ</h2>
                <dl class="workflow-facts">
                    <dt>Dự kiến lưu trú</dt><dd><c:if test="${not empty entry.starts}"><fmt:parseDate parseLocale="en" value="${entry.starts}" pattern="yyyy-MM-dd" var="detailStartDate" type="date"/><fmt:formatDate value="${detailStartDate}" pattern="dd/MM/yyyy"/></c:if> → <c:if test="${not empty entry.ends}"><fmt:parseDate parseLocale="en" value="${entry.ends}" pattern="yyyy-MM-dd" var="detailEndDate" type="date"/><fmt:formatDate value="${detailEndDate}" pattern="dd/MM/yyyy"/></c:if></dd>
                    <dt>Loại phòng</dt><dd><c:out value="${entry.roomType}"/></dd>
                    <c:if test="${not empty entry.bed}">
                        <dt>Phòng và giường</dt><dd><c:out value="${entry.building}"/> · Tầng ${entry.floor} · Phòng <c:out value="${entry.room}"/> · Giường <c:out value="${entry.bed}"/></dd>
                    </c:if>
                </dl>
                <c:if test="${not empty entry.services}">
                    <ul class="workflow-services">
                        <c:forEach items="${entry.services}" var="service">
                            <li><c:out value="${service.label}"/> <strong><fmt:formatNumber value="${service.price}"/> ₫/tháng</strong></li>
                        </c:forEach>
                    </ul>
                </c:if>
            </section>
            <c:if test="${not empty entry.contract}">
                <section class="workflow-card">
                    <h2>Hợp đồng lưu trú</h2>
                    <dl class="workflow-facts">
                        <dt>Mã hợp đồng</dt><dd><c:out value="${entry.contract.code}"/></dd>
                        <dt>Phí phòng</dt><dd><fmt:formatNumber value="${entry.contract.roomFee}"/> ₫/tháng</dd>
                        <dt>Phí dịch vụ</dt><dd><fmt:formatNumber value="${entry.contract.careFee}"/> ₫/tháng</dd>
                        <c:if test="${not empty entry.contract.confirmedAt}"><dt>Đã xác nhận lúc</dt><dd><fmt:formatDate value="${entry.contract.confirmedAt}" pattern="dd/MM/yyyy HH:mm"/></dd></c:if>
                    </dl>
                    <p class="workflow-terms"><c:out value="${entry.contract.terms}"/></p>
                    <c:if test="${role != 'FAMILY' and not empty entry.contract.note}">
                        <p class="notice"><strong>Ghi chú duyệt hợp đồng</strong><br><c:out value="${entry.contract.note}"/></p>
                    </c:if>
                </section>
            </c:if>
            <c:if test="${not empty entry.examination}">
                <section class="workflow-card"><h2>Lịch khám ban đầu</h2><p><fmt:formatDate value="${entry.examination.at}" pattern="HH:mm · dd/MM/yyyy"/></p></section>
            </c:if>
            <c:if test="${status == 'CONFIRMED' or status == 'ADMITTED'}">
                <section class="workflow-card">
                    <h2>Thanh toán ban đầu</h2>
                    <c:choose>
                        <c:when test="${entry.initialPayment.conflict}"><p class="error">Có nhiều hóa đơn trong tháng tiếp nhận. Thu ngân cần kiểm tra lại hóa đơn.</p></c:when>
                        <c:when test="${empty entry.initialPayment}"><p class="notice">Chưa có hóa đơn ban đầu. Thu ngân sẽ lập hóa đơn và đối soát khoản đã đóng.</p></c:when>
                        <c:otherwise>
                            <dl class="workflow-facts">
                                <dt>Hóa đơn</dt><dd><c:out value="${entry.initialPayment.code}"/></dd>
                                <c:if test="${not empty entry.initialPayment.paymentCode}">
                                    <dt>Mã SePay</dt><dd><code class="sepay-code-pill"><c:out value="${entry.initialPayment.paymentCode}"/></code></dd>
                                </c:if>
                                <dt>Phải thanh toán</dt><dd><fmt:formatNumber value="${entry.initialPayment.total}"/> ₫</dd>
                                <dt>Đã xác minh</dt><dd><fmt:formatNumber value="${entry.initialPayment.verified}"/> ₫</dd>
                                <dt>Còn thiếu</dt><dd><fmt:formatNumber value="${entry.initialPayment.balance > 0 ? entry.initialPayment.balance : 0}"/> ₫</dd>
                            </dl>
                            <p class="${entry.initialPayment.paid ? 'notice' : 'error'}">${entry.initialPayment.paid ? 'Đã xác minh thanh toán đủ.' : 'Chưa đủ điều kiện thanh toán để tiếp nhận vào ở.'}</p>
                            <c:if test="${role == 'FAMILY' and entry.initialPayment.collectible and not entry.initialPayment.paid}">
                                <div class="actions">
                                    <a class="button" href="${pageContext.request.contextPath}/admissions/${entry.id}/sepay">Thanh toán online qua SePay (VietQR)</a>
                                </div>
                            </c:if>
                        </c:otherwise>
                    </c:choose>
                </section>
            </c:if>
        </div>

        <c:choose>
            <c:when test="${role == 'FAMILY' and status == 'NEEDS_DOCUMENTS'}">
                <form class="workflow-card workflow-action" method="post" enctype="multipart/form-data">
                    <h2>Bổ sung giấy tờ</h2>
                    <input type="hidden" name="csrf" value="${csrf}">
                    <label>Giấy tờ xác minh mới <small>PDF, tối đa 5 MB</small><input type="file" name="proof" accept="application/pdf,.pdf" required></label>
                    <label>Hồ sơ y tế mới <small>PDF, không bắt buộc</small><input type="file" name="medical" accept="application/pdf,.pdf"></label>
                    <button class="button" name="action" value="supplement">Gửi lại để xác minh</button>
                </form>
            </c:when>
            <c:when test="${role == 'STAFF' and status == 'PENDING'}">
                <form class="workflow-card workflow-action" method="post">
                    <h2>Xác minh quan hệ</h2>
                    <p>Kiểm tra giấy tờ, mối quan hệ và căn cứ đại diện trước khi chuyển hồ sơ cho quản lý.</p>
                    <input type="hidden" name="csrf" value="${csrf}">
                    <label>Ghi chú cho người thân <small>Bắt buộc khi yêu cầu bổ sung</small><textarea name="note" maxlength="500"><c:out value="${param.note}"/></textarea></label>
                    <div class="actions">
                        <button class="button" name="action" value="verify">Xác minh và chuyển duyệt</button>
                        <button class="button button-outline" name="action" value="requestDocuments">Yêu cầu bổ sung</button>
                    </div>
                </form>
            </c:when>
            <c:when test="${role == 'MANAGER' and status == 'UNDER_REVIEW'}">
                <form class="workflow-card workflow-action" method="post">
                    <h2>Xét duyệt yêu cầu lưu trú</h2>
                    <input type="hidden" name="csrf" value="${csrf}">
                    <label>Ghi chú cho người thân <small>Bắt buộc khi từ chối</small><textarea name="note" maxlength="500"><c:out value="${param.note}"/></textarea></label>
                    <div class="actions">
                        <button class="button" name="action" value="approve">Duyệt yêu cầu</button>
                        <button class="button button-outline" name="action" value="reject">Từ chối yêu cầu</button>
                    </div>
                </form>
            </c:when>
            <c:when test="${role == 'STAFF' and status == 'APPROVED'}">
                <section class="workflow-card workflow-action">
                    <h2>Chọn phòng và giữ giường</h2>
                    <c:choose>
                        <c:when test="${empty entry.beds}"><p>Hiện chưa có giường trống phù hợp với loại phòng đã duyệt.</p></c:when>
                        <c:otherwise>
                            <form method="post" class="workflow-action-form">
                                <input type="hidden" name="csrf" value="${csrf}">
                                <label>Giường còn trống<select name="bed" required>
                                    <option value="">Chọn phòng và giường</option>
                                    <c:forEach items="${entry.beds}" var="bed"><option value="${bed.id}"><c:out value="${bed.label}"/></option></c:forEach>
                                </select></label>
                                <label class="workflow-check"><input type="checkbox" name="agreed" value="yes" required> Đã thống nhất phòng và giường với gia đình</label>
                                <button class="button" name="action" value="reserve">Giữ giường đã chọn</button>
                            </form>
                        </c:otherwise>
                    </c:choose>
                </section>
            </c:when>
            <c:when test="${role == 'STAFF' and (status == 'ROOM_SELECTED' or status == 'CONTRACT_CHANGES')}">
                <form class="workflow-card workflow-action" method="post">
                    <h2>${status == 'ROOM_SELECTED' ? 'Chuẩn bị hợp đồng' : 'Chỉnh sửa hợp đồng'}</h2>
                    <p>Hệ thống lấy phí phòng từ danh mục và phí dịch vụ từ yêu cầu lưu trú. Nhập quyền lợi, nghĩa vụ và các điều khoản đã thống nhất.</p>
                    <input type="hidden" name="csrf" value="${csrf}">
                    <label>Điều khoản hợp đồng<textarea name="note" rows="7" maxlength="12000" required><c:out value="${empty param.note ? entry.contract.terms : param.note}"/></textarea></label>
                    <button class="button" name="action" value="draft">Gửi hợp đồng cho quản lý</button>
                </form>
            </c:when>
            <c:when test="${role == 'MANAGER' and status == 'WAITING_CONTRACT_APPROVAL'}">
                <form class="workflow-card workflow-action" method="post">
                    <h2>Duyệt hợp đồng</h2>
                    <input type="hidden" name="csrf" value="${csrf}">
                    <label>Ghi chú <small>Bắt buộc khi yêu cầu chỉnh sửa</small><textarea name="note" maxlength="500"><c:out value="${param.note}"/></textarea></label>
                    <div class="actions">
                        <button class="button" name="action" value="approveContract">Duyệt và gửi người thân</button>
                        <button class="button button-outline" name="action" value="reviseContract">Yêu cầu chỉnh sửa</button>
                    </div>
                </form>
            </c:when>
            <c:when test="${role == 'FAMILY' and status == 'WAITING_CONFIRMATION'}">
                <form class="workflow-card workflow-action" method="post">
                    <h2>Xác nhận hợp đồng</h2>
                    <input type="hidden" name="csrf" value="${csrf}">
                    <label class="workflow-check"><input type="checkbox" name="agreed" value="yes" required> Tôi đã đọc và đồng ý với hợp đồng lưu trú hiển thị ở trên</label>
                    <button class="button" name="action" value="confirm">Xác nhận hợp đồng lưu trú</button>
                </form>
            </c:when>
            <c:when test="${role == 'STAFF' and status == 'CONFIRMED'}">
                <form class="workflow-card workflow-action" method="post">
                    <h2>Tiếp nhận người cao tuổi vào ở</h2>
                    <c:choose>
                        <c:when test="${entry.initialPayment.paid}"><p>Thu ngân đã đối soát đủ tiền. Xác nhận người cao tuổi đã đến để ghi nhận thời điểm tiếp nhận. Quản lý sẽ được thông báo để tạo lịch khám ban đầu.</p></c:when>
                        <c:otherwise><p>Chờ Thu ngân xác minh thanh toán đủ khoản ban đầu. Sau khi được xác minh, tải lại hồ sơ để tiếp tục.</p></c:otherwise>
                    </c:choose>
                    <input type="hidden" name="csrf" value="${csrf}">
                    <label class="workflow-check"><input type="checkbox" name="agreed" value="yes" required ${entry.initialPayment.paid ? '' : 'disabled'}> Xác nhận người cao tuổi đã đến trung tâm</label>
                    <button class="button" name="action" value="checkIn" ${entry.initialPayment.paid ? '' : 'disabled'}>Hoàn tất tiếp nhận</button>
                </form>
            </c:when>
        </c:choose>
    </main>
</body>
</html>
