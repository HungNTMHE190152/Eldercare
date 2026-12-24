<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" session="false" %>
<%@ page import="com.eldercare.service.ExamService" %>
<%@ page import="com.eldercare.service.CareService" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fmt" uri="jakarta.tags.fmt" %>
<%@ taglib prefix="fn" uri="jakarta.tags.functions" %>
<fmt:setLocale value="vi_VN"/>
<c:set var="root" value="${pageContext.request.contextPath}/care"/>
<!doctype html>
<html lang="vi">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>Hồ sơ khám · <c:out value="${patient.elderly}"/> | ElderCare</title>
    <%@ include file="stylesheet.jspf" %>
</head>
<body>
<%@ include file="app-header.jspf" %>
<main class="shell portal">
    <p><a class="quiet-link" href="${root}/exams#gan-day">← Lịch khám sức khỏe</a></p>
    <div class="workflow-toolbar workflow-toolbar-compact">
        <div>
            <p class="eyebrow">Hồ sơ khám bệnh</p>
            <h1><c:out value="${patient.elderly}"/></h1>
        </div>
    </div>

    <section class="workflow-card">
        <dl class="workflow-facts record-patient">
            <dt>Tuổi · Giới tính</dt><dd>${patient.age} tuổi · <c:out value="${patient.gender}"/></dd>
            <dt>Ngày sinh</dt><dd><fmt:formatDate value="${patient.birth}" pattern="dd/MM/yyyy"/></dd>
            <dt>CCCD</dt><dd><c:out value="${patient.citizenId}" default="—"/></dd>
            <dt>Giường</dt><dd><c:out value="${patient.bed}" default="Không còn lưu trú"/></dd>
            <dt>Địa chỉ</dt><dd><c:out value="${patient.address}" default="—"/></dd>
            <dt>Tiền sử bệnh</dt><dd><c:out value="${patient.history}" default="—"/></dd>
            <dt>Dị ứng</dt><dd><c:out value="${patient.allergies}" default="—"/></dd>
        </dl>
    </section>

    <div class="record-layout">
        <nav class="workflow-card record-list" aria-label="Các đợt khám">
            <h2>Các đợt khám (${fn:length(history)})</h2>
            <c:if test="${empty history}"><p>Chưa có đợt khám nào.</p></c:if>
            <c:forEach items="${history}" var="item">
                <a class="record-item${item.id == exam.id ? ' is-active' : ''}" href="${root}/records/${patient.id}?exam=${item.id}"
                    ${item.id == exam.id ? 'aria-current="true"' : ''}>
                    <strong><fmt:formatDate value="${item.scheduled}" pattern="dd/MM/yyyy HH:mm"/></strong>
                    <span><c:out value="${ExamService.TYPES[item.type]}" default="${item.type}"/> · <c:out value="${item.doctor}" default="—"/></span>
                    <span class="workflow-status${item.status == 'MISSED' ? ' status-alert' : item.status == 'COMPLETED' ? '' : item.status == 'SCHEDULED' ? ' status-warn' : ' status-muted'}">
                        ${item.status == 'COMPLETED' ? 'Đã khám' : item.status == 'MISSED' ? 'Bỏ lỡ' : item.status == 'CANCELLED' ? 'Đã hủy' : 'Đã lên lịch'}</span>
                </a>
            </c:forEach>
        </nav>

        <c:if test="${not empty exam}">
            <article class="record-detail">
                <section class="workflow-card">
                    <h2>Lịch khám #${exam.id} · <c:out value="${ExamService.TYPES[exam.type]}" default="${exam.type}"/></h2>
                    <dl class="workflow-facts">
                        <dt>Bác sĩ</dt><dd><c:out value="${exam.doctor}" default="—"/></dd>
                        <dt>Lịch hẹn</dt><dd><fmt:formatDate value="${exam.scheduled}" pattern="HH:mm · dd/MM/yyyy"/></dd>
                        <c:if test="${not empty exam.started}"><dt>Bắt đầu khám</dt><dd><fmt:formatDate value="${exam.started}" pattern="HH:mm · dd/MM/yyyy"/></dd></c:if>
                        <c:if test="${exam.status == 'COMPLETED'}"><dt>Hoàn tất</dt><dd><fmt:formatDate value="${exam.examined}" pattern="HH:mm · dd/MM/yyyy"/></dd></c:if>
                        <c:if test="${not empty exam.sourceId}"><dt>Tái khám theo hẹn</dt><dd><a href="${root}/records/${patient.id}?exam=${exam.sourceId}">Lần khám <fmt:formatDate value="${exam.sourceAt}" pattern="dd/MM/yyyy"/></a></dd></c:if>
                    </dl>
                </section>

                <section class="workflow-card">
                    <h2>Kết quả khám</h2>
                    <c:choose>
                        <c:when test="${exam.status == 'COMPLETED'}">
                            <dl class="workflow-facts">
                                <dt>Triệu chứng</dt><dd><c:out value="${exam.symptoms}" default="—"/></dd>
                                <dt>Chẩn đoán</dt><dd><c:out value="${exam.findings}" default="—"/></dd>
                                <dt>Hướng điều trị</dt><dd><c:out value="${exam.treatment}" default="—"/></dd>
                                <dt>Khuyến nghị chăm sóc</dt><dd><c:out value="${exam.recommendation}" default="Giữ nguyên kế hoạch chăm sóc"/></dd>
                                <dt>Hẹn tái khám</dt><dd><c:choose>
                                    <c:when test="${not empty exam.nextId}"><a href="${root}/records/${patient.id}?exam=${exam.nextId}"><fmt:formatDate value="${exam.nextAt}" pattern="HH:mm · dd/MM/yyyy"/></a><c:if test="${not empty exam.nextReason}"> · <c:out value="${exam.nextReason}"/></c:if></c:when>
                                    <c:otherwise>—</c:otherwise></c:choose></dd>
                            </dl>
                        </c:when>
                        <c:otherwise>
                            <p>${exam.status == 'MISSED' ? 'Lịch khám bị bỏ lỡ, chưa có kết quả.' : exam.status == 'CANCELLED' ? 'Lịch khám đã hủy.' : 'Chưa khám xong.'}</p>
                            <c:if test="${not empty exam.symptoms}"><p><strong>Lý do hẹn:</strong> <c:out value="${exam.symptoms}"/></p></c:if>
                        </c:otherwise>
                    </c:choose>
                </section>

                <section class="workflow-card">
                    <h2>Chỉ số sức khỏe ${CareService.READINGS_BEFORE_EXAM_HOURS} giờ trước khám</h2>
                    <c:choose>
                        <c:when test="${empty readings}"><p>Không có chỉ số nào được đo trong khoảng này.</p></c:when>
                        <c:otherwise><div class="workflow-table-wrap"><table class="workflow-table">
                            <thead><tr><th>Thời điểm</th><th>Nhịp tim</th><th>Huyết áp</th><th>SpO2</th><th>Nhiệt độ</th><th>Đường huyết</th><th>Cảnh báo</th></tr></thead>
                            <tbody><c:forEach items="${readings}" var="r"><tr class="${empty r.flagLabels ? '' : 'reading-alert'}">
                                <td><fmt:formatDate value="${r.measured}" pattern="HH:mm dd/MM"/></td>
                                <td><fmt:formatNumber value="${r.heart}" maxFractionDigits="1"/></td>
                                <td><c:if test="${not empty r.systolic}"><fmt:formatNumber value="${r.systolic}" maxFractionDigits="0"/>/<fmt:formatNumber value="${r.diastolic}" maxFractionDigits="0"/></c:if></td>
                                <td><fmt:formatNumber value="${r.spo}" maxFractionDigits="1"/></td>
                                <td><fmt:formatNumber value="${r.temperature}" maxFractionDigits="1"/></td>
                                <td><fmt:formatNumber value="${r.glucose}" maxFractionDigits="1"/></td>
                                <td><c:forEach items="${r.flagLabels}" var="flag" varStatus="s"><c:out value="${flag.value}"/><c:if test="${not s.last}">, </c:if></c:forEach></td>
                            </tr></c:forEach></tbody>
                        </table></div></c:otherwise>
                    </c:choose>
                </section>

                <section class="workflow-card">
                    <h2>Đơn thuốc</h2>
                    <c:choose>
                        <c:when test="${empty meds}"><p>Lần khám này không kê thuốc.</p></c:when>
                        <c:otherwise>
                            <div class="workflow-table-wrap"><table class="workflow-table">
                                <thead><tr><th>Thuốc</th><th>Cách dùng</th><th>Số lượng cả đợt</th><th>Hướng dẫn</th><th>Trạng thái</th></tr></thead>
                                <tbody><c:forEach items="${meds}" var="med"><tr>
                                    <th scope="row"><c:out value="${med.name}"/> <c:out value="${med.strength}"/></th>
                                    <td><c:out value="${med.line}"/></td>
                                    <td>${med.needed} <c:out value="${med.unit}"/></td>
                                    <td><c:out value="${med.instructions}" default="—"/></td>
                                    <td><span class="workflow-status${med.status == 'CONFIRMED' ? ' status-warn' : med.status == 'EXPIRED' ? ' status-alert' : med.status == 'STOPPED' ? ' status-muted' : ''}"><c:out value="${medStatuses[med.status]}"/></span></td>
                                </tr></c:forEach></tbody>
                            </table></div>
                            <p><a class="button button-outline" href="${pageContext.request.contextPath}/medications/prescription?exam=${exam.id}" target="_blank" rel="noopener">Xem và in đơn thuốc <c:out value="${prescription}"/></a></p>
                        </c:otherwise>
                    </c:choose>
                </section>
            </article>
        </c:if>
    </div>
</main>
</body>
</html>
