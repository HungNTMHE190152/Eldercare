<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" session="false" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fmt" uri="jakarta.tags.fmt" %>
<fmt:setLocale value="vi_VN"/>
<c:set var="serviceNames" value="${{'Basic Daily Care':'Chăm sóc sinh hoạt hằng ngày','Nursing Care':'Chăm sóc điều dưỡng 24/7','Physical Rehabilitation':'Vật lý trị liệu & phục hồi','Special Nutrition':'Chế độ dinh dưỡng chuyên biệt','Guided Excursions & Travel':'Du lịch & dã ngoại định kỳ','Wellness & Therapeutic Spa':'Xông hơi, massage & thư giãn','Hospital Escort & Transport':'Xe đưa đón & hộ tống khám viện','Social Clubs & Recreation':'Câu lạc bộ & giải trí tinh thần'}}"/>
<!doctype html>
<html lang="vi">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <meta name="description" content="Tìm hiểu quy trình tiếp nhận, chăm sóc và đồng hành cùng người cao tuổi tại ElderCare Center.">
    <title>ElderCare Center | Chăm sóc người cao tuổi</title>
    <%@ include file="stylesheet.jspf" %>
</head>
<body>
    <a class="skip-link" href="#main">Đến nội dung chính</a>
    <%@ include file="public-header.jspf" %>
    <main id="main">
        <section class="shell hero" aria-labelledby="hero-title">
            <div class="hero-copy">
                <p class="eyebrow">Lưu trú và chăm sóc</p>
                <h1 id="hero-title">Chăm sóc người cao tuổi, <em>đồng hành cùng gia đình</em></h1>
                <p class="lead">ElderCare đồng hành với người cao tuổi trong sinh hoạt hằng ngày và giúp gia đình theo sát từng giai đoạn chăm sóc.</p>
                <div class="actions">
                    <a class="button" href="${pageContext.request.contextPath}/prices">Xem phòng và bảng giá <span aria-hidden="true">→</span></a>
                    <c:if test="${not signedIn}">
                        <a class="quiet-link" href="${pageContext.request.contextPath}/register">Tạo tài khoản người thân <span aria-hidden="true">↗</span></a>
                    </c:if>
                </div>
            </div>
            <figure class="hero-image">
                <img src="${pageContext.request.contextPath}/assets/images/care-garden.jpg" alt="Người cao tuổi trò chuyện với nhân viên chăm sóc trong vườn" fetchpriority="high">
            </figure>
        </section>

        <section id="care" class="care-band">
            <div class="shell section-space">
                <div class="section-heading">
                    <p class="eyebrow">Chăm sóc tại ElderCare</p>
                    <h2>Từ sinh hoạt đến sức khỏe</h2>
                </div>
                <c:choose>
                    <c:when test="${catalogUnavailable}"><p class="notice">Danh mục dịch vụ tạm thời chưa tải được.</p></c:when>
                    <c:when test="${empty catalog.services}"><p class="notice">Chưa có dịch vụ được mở đăng ký.</p></c:when>
                    <c:otherwise><div class="care-grid">
                        <c:forEach items="${catalog.services}" var="service"><article class="care-card public-card">
                            <h3><c:out value="${serviceNames[service.name]}" default="${service.name}"/></h3>
                            <c:if test="${not empty service.description}"><p><c:out value="${service.description}"/></p></c:if>
                            <p class="public-price"><strong><fmt:formatNumber value="${service.price}"/> ₫</strong> / tháng</p>
                        </article></c:forEach>
                    </div>
                    <p>Có thể chọn nhiều dịch vụ cùng lúc. Giá dịch vụ chưa gồm tiền phòng.</p></c:otherwise>
                </c:choose>
            </div>
        </section>

        <section id="team" class="shell section-space public-section">
            <div class="section-heading"><p class="eyebrow">Đội ngũ</p><h2>Bác sĩ và nhân viên chăm sóc</h2></div>
            <div class="care-grid">
                <article class="care-card public-card"><h3>Bác sĩ</h3><p>Khám, ghi nhận kết quả và đưa ra khuyến nghị chăm sóc cho từng cư dân.</p>
                    <c:if test="${not empty catalog.specialties}"><ul class="public-pills">
                        <c:forEach items="${catalog.specialties}" var="specialty"><li><c:out value="${specialty.name}"/></li></c:forEach>
                    </ul></c:if>
                </article>
                <article class="care-card public-card"><h3>Điều dưỡng và chăm sóc</h3><p>Điều dưỡng theo dõi sức khỏe. Nhân viên chăm sóc hỗ trợ sinh hoạt hằng ngày theo kế hoạch và ca được giao.</p></article>
                <article class="care-card public-card"><h3>Nhân viên tiếp nhận</h3><p>Hướng dẫn hồ sơ, trao đổi với gia đình về phòng và giường, hỗ trợ hợp đồng và thủ tục check-in.</p></article>
            </div>
        </section>

        <section id="admission" class="shell section-space admission">
            <div class="section-heading">
                <p class="eyebrow">Quy trình tiếp nhận</p>
                <h2>Từ hồ sơ đến ngày nhập trung tâm</h2>
                <p>Nhân viên hướng dẫn gia đình chuẩn bị giấy tờ, thống nhất chỗ ở và hoàn tất thủ tục lưu trú.</p>
            </div>
            <ol class="step-list">
                <li><span class="step-number" aria-hidden="true">01</span><div><h3>Gia đình gửi yêu cầu lưu trú</h3><p>Người thân tạo hồ sơ, chọn loại phòng và dịch vụ, ghi thời gian dự kiến rồi đính kèm giấy tờ chứng minh mối quan hệ.</p></div></li>
                <li><span class="step-number" aria-hidden="true">02</span><div><h3>Xác minh và xét duyệt</h3><p>Nhân viên xác minh giấy tờ và yêu cầu bổ sung khi cần. Hồ sơ đầy đủ được chuyển cho quản lý xét duyệt.</p></div></li>
                <li><span class="step-number" aria-hidden="true">03</span><div><h3>Thống nhất phòng và giường</h3><p>Sau khi yêu cầu được duyệt, nhân viên trao đổi với gia đình về các phòng và giường còn trống.</p></div></li>
                <li><span class="step-number" aria-hidden="true">04</span><div><h3>Xác nhận hợp đồng và tiếp nhận</h3><p>Gia đình xác nhận hợp đồng đã được quản lý phê duyệt. Nhân viên làm thủ tục tiếp nhận và quản lý sắp xếp lịch khám ban đầu.</p></div></li>
            </ol>
        </section>

        <section id="faq" class="care-band">
            <div class="shell section-space faq">
                <div class="section-heading">
                    <p class="eyebrow">Hỏi đáp</p>
                    <h2>Trước khi đến trung tâm</h2>
                </div>
                <div class="questions">
                    <details><summary>Tôi gửi yêu cầu lưu trú ở đâu?</summary><p>Đăng nhập bằng tài khoản người thân, mở Hồ sơ lưu trú và chọn Tạo yêu cầu lưu trú. Bạn có thể theo dõi trạng thái ở cùng khu vực.</p></details>
                    <details><summary>Gia đình cần chuẩn bị những gì?</summary><p>Chuẩn bị thông tin người liên hệ, thông tin người cao tuổi và giấy tờ chứng minh mối quan hệ. Nhân viên sẽ hướng dẫn nếu hồ sơ cần bổ sung.</p></details>
                    <details><summary>Khi nào gia đình có thể chọn phòng?</summary><p>Sau khi quản lý duyệt yêu cầu lưu trú, nhân viên sẽ trao đổi với gia đình về phòng và giường đang còn trống.</p></details>
                </div>
            </div>
        </section>
    </main>
    <footer class="site-footer">
        <div class="shell footer-inner">
            <%@ include file="brand.jspf" %>
            <a href="#admission">Quy trình tiếp nhận</a>
            <a href="#faq">Hỏi đáp</a>
            <a href="#main">Về đầu trang <span aria-hidden="true">↑</span></a>
        </div>
    </footer>
</body>
</html>
