<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" session="false" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fmt" uri="jakarta.tags.fmt" %>
<fmt:setLocale value="vi_VN"/>
<c:set var="roomNames" value="${{'SINGLE':'Phòng đơn','DOUBLE':'Phòng đôi','TRIPLE':'Phòng 3 giường','QUAD':'Phòng 4 giường','STANDARD':'Phòng tiêu chuẩn','DELUXE':'Phòng cao cấp','LUXURY':'Phòng hạng sang'}}"/>
<c:set var="qualities" value="${{'STANDARD':'Tiêu chuẩn (Standard)','PREMIUM':'Cao cấp (Deluxe)','DELUXE':'Cao cấp (Deluxe)','LUXURY':'Hạng sang (Luxury)'}}"/>
<!doctype html>
<html lang="vi">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>${publicPage == 'prices' ? 'Bảng giá lưu trú' : 'Cơ sở vật chất'} | ElderCare Center</title>
    <%@ include file="stylesheet.jspf" %>
</head>
<body>
    <a class="skip-link" href="#main">Đến nội dung chính</a>
    <%@ include file="public-header.jspf" %>
    <main id="main" class="catalog-page">
        <c:choose>
            <c:when test="${publicPage == 'facilities'}">
                <%@ include file="public-facilities.jspf" %>
            </c:when>
            <c:otherwise>
                <%@ include file="public-prices.jspf" %>
            </c:otherwise>
        </c:choose>
        <div class="shell catalog-actions">
            <a class="quiet-link" href="${pageContext.request.contextPath}/">← Về trang chủ</a>
            <a class="button button-outline" href="${pageContext.request.contextPath}${publicPage == 'prices' ? '/facilities' : '/prices'}">
                ${publicPage == 'prices' ? 'Xem cơ sở vật chất' : 'Xem phòng và bảng giá'} <span aria-hidden="true">→</span>
            </a>
        </div>
    </main>
</body>
</html>
