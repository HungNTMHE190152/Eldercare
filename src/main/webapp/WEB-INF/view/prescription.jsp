<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" session="false" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fmt" uri="jakarta.tags.fmt" %>
<%@ taglib prefix="fn" uri="jakarta.tags.functions" %>
<fmt:setLocale value="vi_VN" />
<!doctype html>
<html lang="vi">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>Đơn thuốc <c:out value="${code}" /> | ElderCare</title>
    <style>
        @page { size: A4; margin: 15mm 18mm; }
        body { margin: 0; background: #e5e5e5; color: #000; font: 15px/1.5 "Times New Roman", Times, serif; }
        .toolbar { display: flex; gap: .6rem; justify-content: center; padding: .8rem; font-family: Arial, sans-serif; }
        .toolbar a, .toolbar button { padding: .45rem 1rem; border: 1px solid #000; border-radius: 4px; background: #fff;
            color: #000; font: inherit; text-decoration: none; cursor: pointer; }
        .sheet { box-sizing: border-box; width: 210mm; min-height: 297mm; margin: 0 auto 1.5rem; padding: 15mm 18mm; background: #fff; }
        .head { display: flex; justify-content: space-between; gap: 1rem; }
        .head strong { font-size: 16px; }
        .head p, .row { margin: 0; }
        h1 { margin: 2.2rem 0 1.8rem; font-size: 26px; text-align: center; }
        .row { margin: .25rem 0; }
        .label { font-weight: bold; }
        .gap { margin-left: 2rem; }
        .section { margin-top: 1.5rem; }
        .meds { margin: .4rem 0 0; padding-left: 1.4rem; }
        .meds li { margin-bottom: .6rem; }
        .med-name { display: flex; justify-content: space-between; gap: 1rem; font-weight: bold; }
        .med-use { font-style: italic; }
        .sign { width: 50%; margin: 2.5rem 0 0 auto; text-align: center; }
        .sign-name { margin-top: 5rem; font-weight: bold; }
        .foot { margin-top: 3rem; }
        @media print {
            body { background: #fff; }
            .toolbar { display: none; }
            .sheet { width: auto; min-height: 0; margin: 0; padding: 0; }
        }
    </style>
</head>
<body>
<div class="toolbar">
    <a href="javascript:history.back()">Quay lại</a>
    <button type="button" onclick="window.print()">In / Lưu PDF</button>
</div>
<main class="sheet">
    <div class="head">
        <div>
            <strong>TRUNG TÂM CHĂM SÓC NGƯỜI CAO TUỔI ELDERCARE</strong>
            <p>Địa chỉ: Khu Đô thị Hòa Lạc, Hà Nội</p>
            <p>Điện thoại: 1900 6868</p>
        </div>
        <p>Mã đơn thuốc: <strong><c:out value="${code}" /></strong></p>
    </div>

    <h1>ĐƠN THUỐC</h1>

    <p class="row"><span class="label">Họ tên:</span> <c:out value="${fn:toUpperCase(sheet.elderly)}" /></p>
    <p class="row"><span class="label">Số định danh cá nhân/ số căn cước/ số hộ chiếu:</span>
        <c:out value="${sheet.citizenId}" default="……" /></p>
    <p class="row"><span class="label">Ngày sinh:</span>
        <c:choose><c:when test="${not empty sheet.born}"><fmt:formatDate value="${sheet.born}" pattern="dd/MM/yyyy" /></c:when><c:otherwise>……</c:otherwise></c:choose>
        <span class="gap label">Cân nặng:</span> ……
        <span class="gap label">Giới tính:</span>
        ${sheet.gender == 'Nam' ? '☒' : '☐'} Nam ${sheet.gender == 'Nữ' ? '☒' : '☐'} Nữ</p>
    <p class="row"><span class="label">Mã số bảo hiểm y tế:</span> ……</p>
    <p class="row"><span class="label">Nơi thường trú/nơi tạm trú/nơi ở hiện tại:</span>
        <c:out value="${sheet.address}" default="……" /></p>
    <p class="row"><span class="label">Chẩn đoán:</span> <c:out value="${sheet.findings}" default="……" /></p>

    <p class="row label section">Thuốc điều trị:</p>
    <ol class="meds">
        <c:forEach items="${items}" var="med">
            <li>
                <div class="med-name">
                    <span><c:out value="${med.name}" /> <c:out value="${med.strength}" /></span>
                    <span>SL: ${med.needed} <c:out value="${med.unit}" /></span>
                </div>
                <div class="med-use">
                    <c:out value="${routes[med.route]}" />: ${med.dosage} <c:out value="${med.unit}" />
                    × ${med.perDay} lần/ngày (<c:out value="${med.times}" />) × ${med.days} ngày<c:if
                        test="${not empty med.instructions}">; <c:out value="${med.instructions}" /></c:if>
                </div>
            </li>
        </c:forEach>
    </ol>

    <p class="row section"><span class="label">Lời dặn:</span>
        <c:out value="${sheet.advice}" default="……" /></p>

    <div class="sign">
        <p class="row"><em>Ngày <fmt:formatDate value="${sheet.examined}" pattern="dd" /> tháng
            <fmt:formatDate value="${sheet.examined}" pattern="MM" /> năm
            <fmt:formatDate value="${sheet.examined}" pattern="yyyy" /></em></p>
        <p class="row label">Bác sĩ/Y sỹ khám bệnh</p>
        <p class="row"><em>(Ký, ghi rõ họ tên)</em></p>
        <p class="sign-name"><c:out value="${sheet.doctor}" default="……" /></p>
    </div>

    <div class="foot">
        <p class="row">- Khám bệnh lại xin mang theo đơn này.</p>
        <p class="row">- Số điện thoại liên hệ: 1900 6868</p>
    </div>
</main>
</body>
</html>
