<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" session="false" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fn" uri="jakarta.tags.functions" %>
<c:set var="root" value="${pageContext.request.contextPath}/equipment"/>
<c:set var="listing" value="${not creating and empty item}"/>
<!doctype html>
<html lang="vi">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>Danh mục thiết bị | ElderCare</title>
    <%@ include file="stylesheet.jspf" %>
</head>
<body>
<%@ include file="app-header.jspf" %>
<main class="shell portal">
    <div class="workflow-toolbar">
        <div>
            <p class="eyebrow">${manager ? 'Quản lý' : 'Nhân viên'}</p>
            <h1><c:choose>
                <c:when test="${creating}">Thêm thiết bị</c:when>
                <c:when test="${listing}">Danh mục thiết bị</c:when>
                <c:otherwise><c:out value="${item.name}"/></c:otherwise>
            </c:choose></h1>
        </div>
        <c:choose>
            <c:when test="${not listing}">
                <div class="workflow-toolbar-actions">
                    <a class="quiet-link" href="${root}">← Danh sách thiết bị</a>
                    <c:if test="${not manager and not creating}"><a class="button button-outline" href="${root}/report?asset=EQUIPMENT:${item.id}">Báo sự cố thiết bị</a></c:if>
                </div>
            </c:when>
            <c:when test="${manager}">
                <div class="workflow-toolbar-actions">
                    <a class="button button-outline" href="${root}/issues">Báo cáo cần xử lý</a>
                    <a class="button" href="${root}/new">Thêm thiết bị <span aria-hidden="true">+</span></a>
                </div>
            </c:when>
            <c:otherwise><a class="button" href="${root}/report">Báo sự cố thiết bị hoặc giường</a></c:otherwise>
        </c:choose>
    </div>
    <c:if test="${not empty error}"><p class="error" role="alert" style="white-space:pre-line"><c:out value="${error}"/></p></c:if>
    <c:if test="${not empty importedCount}"><p class="workflow-status" role="status">Đã nhập <c:out value="${importedCount}"/> thiết bị từ file.</p></c:if>
    <c:if test="${deleted}"><p class="workflow-status" role="status">Đã xóa thiết bị.</p></c:if>

    <c:if test="${listing and manager}">
        <section class="workflow-card workflow-action">
            <h2>Nhập danh sách thiết bị từ Excel</h2>
            <p>Mỗi dòng là một thiết bị mới; nhập file sẽ bổ sung vào danh sách hiện tại, không xóa thiết bị cũ. Hệ thống kiểm tra toàn bộ file trước khi lưu; số serial đã có sẽ bị từ chối để tránh nhập trùng.</p>
            <p><a class="button button-outline button-compact" href="${root}/template">Tải mẫu Excel (.xlsx)</a></p>
            <form method="post" action="${root}/import" enctype="multipart/form-data" class="workflow-action-form">
                <input type="hidden" name="csrf" value="${csrf}">
                <label>Chọn file Excel (.xlsx) hoặc CSV
                    <input type="file" name="file" accept=".xlsx,.csv" required>
                </label>
            <p class="notice-meta">Tối đa 500 thiết bị và 2 MB. Ngày mua, hạn bảo hành: YYYY-MM-DD hoặc dd/MM/yyyy. Thiết bị nhập từ Excel sẽ mặc định ở trạng thái Sẵn sàng và chưa được phân bổ vị trí; Manager có thể chỉnh trạng thái và chọn vị trí sau khi mở thông tin thiết bị.</p>
                <button class="button" name="action" value="import">Kiểm tra và nhập thiết bị</button>
            </form>
        </section>
    </c:if>

    <c:if test="${listing}">
        <c:choose>
            <c:when test="${empty items}"><p class="workflow-card">Chưa có thiết bị trong danh sách này.</p></c:when>
            <c:otherwise>
                <section class="workflow-card" aria-label="Bộ lọc thiết bị">
                    <div class="workflow-fields">
                        <label>Tìm thiết bị<input type="search" id="equipment-search" placeholder="Tên, nhóm, hãng, model, serial hoặc vị trí"></label>
                        <label>Nhóm thiết bị<select id="equipment-category"><option value="">Tất cả nhóm</option>
                            <c:set var="seenCategories" value="|"/>
                            <c:forEach items="${items}" var="row">
                                <c:set var="categoryToken" value="|${row.category}|"/>
                                <c:if test="${not fn:contains(seenCategories, categoryToken)}">
                                    <option value="<c:out value='${row.category}'/>"><c:out value="${row.category}"/></option>
                                    <c:set var="seenCategories" value="${seenCategories}${row.category}|"/>
                                </c:if>
                            </c:forEach>
                        </select></label>
                        <label>Trạng thái<select id="equipment-status"><option value="">Tất cả trạng thái</option>
                            <c:forEach items="${labels}" var="status"><option value="${status.key}"><c:out value="${status.value}"/></option></c:forEach>
                        </select></label>
                    </div>
                    <p class="notice-meta" id="equipment-count" aria-live="polite"></p>
                </section>
                <div class="workflow-table-wrap"><table class="workflow-table" id="equipment-table">
                    <thead><tr><th scope="col">Thiết bị</th><th scope="col">Vị trí</th><th scope="col">Trạng thái</th><th scope="col">Thao tác</th></tr></thead>
                    <tbody><c:forEach items="${items}" var="row"><tr>
                        <th scope="row" data-equipment-search="${fn:escapeXml(fn:toLowerCase(empty row.name ? '' : row.name))} ${fn:escapeXml(fn:toLowerCase(empty row.category ? '' : row.category))} ${fn:escapeXml(fn:toLowerCase(empty row.manufacturer ? '' : row.manufacturer))} ${fn:escapeXml(fn:toLowerCase(empty row.model ? '' : row.model))} ${fn:escapeXml(fn:toLowerCase(empty row.serialNumber ? '' : row.serialNumber))} ${fn:escapeXml(fn:toLowerCase(empty row.location ? '' : row.location))}"
                            data-equipment-category="<c:out value='${row.category}'/>" data-equipment-status="${row.status}">
                            <c:out value="${row.name}"/><br><small><c:out value="${row.category}"/></small>
                            <c:if test="${not empty row.manufacturer or not empty row.model or not empty row.serialNumber}"><br><small>
                                <c:if test="${not empty row.manufacturer}"><c:out value="${row.manufacturer}"/> </c:if>
                                <c:if test="${not empty row.model}"><c:out value="${row.model}"/> </c:if>
                                <c:if test="${not empty row.serialNumber}">· SN <c:out value="${row.serialNumber}"/></c:if>
                            </small></c:if></th>
                        <td data-equipment-location><c:out value="${row.location}" default="Chưa phân bổ"/></td>
                        <td><span class="workflow-status"><c:out value="${labels[row.status]}" default="${row.status}"/></span></td>
                        <td>
                            <a class="button button-outline button-compact" href="${root}/${row.id}">Xem thiết bị</a>
                            <c:if test="${manager}">
                                <form method="post" action="${root}/${row.id}" style="display:inline"
                                      onsubmit="return confirm('Xóa thiết bị này khỏi danh mục? Thao tác không thể hoàn tác.');">
                                    <input type="hidden" name="csrf" value="${csrf}">
                                    <button class="button button-outline button-compact adm-btn-danger-outline" name="action" value="delete">Xóa</button>
                                </form>
                            </c:if>
                        </td>
                    </tr></c:forEach></tbody>
                </table></div>
                <p class="workflow-card" id="equipment-empty" hidden>Không có thiết bị khớp với bộ lọc.</p>
                <nav class="pagination" id="equipment-pagination" aria-label="Phân trang thiết bị" hidden>
                    <p id="equipment-page-summary"></p>
                    <div class="pagination-controls">
                        <button type="button" class="button button-outline button-compact" id="equipment-previous">← Trước</button>
                        <span class="pagination-current" id="equipment-page-number" aria-live="polite"></span>
                        <button type="button" class="button button-outline button-compact" id="equipment-next">Tiếp →</button>
                    </div>
                </nav>
            </c:otherwise>
        </c:choose>
    </c:if>

    <c:if test="${not empty item}">
        <section class="workflow-card workflow-action">
            <h2>Thông tin thiết bị</h2>
            <dl class="workflow-facts">
                <dt>Mã thiết bị</dt><dd>#${item.id}</dd>
                <dt>Nhóm thiết bị</dt><dd><c:out value="${item.category}" default="—"/></dd>
                <dt>Hãng</dt><dd><c:out value="${item.manufacturer}" default="—"/></dd>
                <dt>Model</dt><dd><c:out value="${item.model}" default="—"/></dd>
                <dt>Số serial</dt><dd><c:out value="${item.serialNumber}" default="—"/></dd>
                <dt>Ngày mua</dt><dd><c:out value="${item.purchaseDate}" default="—"/></dd>
                <dt>Hạn bảo hành</dt><dd><c:out value="${item.warrantyExpiry}" default="—"/></dd>
                <dt>Vị trí</dt><dd><c:out value="${item.location}" default="Chưa phân bổ"/></dd>
                <dt>Trạng thái</dt><dd><span class="workflow-status"><c:out value="${labels[item.status]}" default="${item.status}"/></span></dd>
            </dl>
        </section>
    </c:if>

    <c:if test="${reported}"><p class="workflow-status" role="status">Đã gửi báo cáo đến Manager. Thiết bị được tạm ngưng sử dụng để chờ xử lý.</p></c:if>
    <c:if test="${saved}"><p class="workflow-status" role="status">Đã lưu thông tin thiết bị.</p></c:if>

    <c:if test="${manager and (creating or not empty item)}">
        <c:set var="selected" value=""/>
        <c:if test="${not empty item.roomId}"><c:set var="selected" value="room:${item.roomId}"/></c:if>
        <c:if test="${not empty item.floorId}"><c:set var="selected" value="floor:${item.floorId}"/></c:if>
        <c:if test="${saveFailed}"><c:set var="selected" value="${param.location}"/></c:if>
        <form class="workflow-card workflow-action" method="post">
            <h2>${creating ? 'Thông tin thiết bị mới' : 'Cập nhật và phân bổ thiết bị'}</h2>
            <input type="hidden" name="csrf" value="${csrf}">
            <div class="workflow-fields">
                <label for="equipment-name">Tên thiết bị
    <input id="equipment-name" name="name" maxlength="150"
           value="<c:out value='${saveFailed ? param.name : item.name}'/>"
           required>
</label>
<small id="equipment-name-error" hidden>
    Tên thiết bị phải dưới 150 ký tự.
</small>
                <label>Nhóm thiết bị<input name="category" list="equipment-categories" maxlength="80" value="<c:out value='${saveFailed ? param.category : item.category}'/>" required></label>
                <datalist id="equipment-categories"><c:forEach items="${categories}" var="category"><option value="<c:out value='${category}'/>"></option></c:forEach></datalist>
                <label>Hãng<input name="manufacturer" maxlength="120" value="<c:out value='${saveFailed ? param.manufacturer : item.manufacturer}'/>" placeholder="Ví dụ: Omron"></label>
                <label>Model<input name="model" maxlength="120" value="<c:out value='${saveFailed ? param.model : item.model}'/>" placeholder="Mã model"></label>
                <label>Số serial<input name="serialNumber" maxlength="100" value="<c:out value='${saveFailed ? param.serialNumber : item.serialNumber}'/>" placeholder="Số serial duy nhất"></label>
                <label>Ngày mua<input id="equipment-purchase-date" type="date" name="purchaseDate" value="<c:out value='${saveFailed ? param.purchaseDate : item.purchaseDate}'/>"></label>
                <label>Hạn bảo hành<input id="equipment-warranty-expiry" type="date" name="warrantyExpiry" min="<c:out value='${saveFailed ? param.purchaseDate : item.purchaseDate}'/>" value="<c:out value='${saveFailed ? param.warrantyExpiry : item.warrantyExpiry}'/>"></label>
                <small class="notice-meta">Hạn bảo hành phải cùng ngày hoặc sau ngày mua.</small>
                <label>Vị trí<select name="location">
                    <option value="">Chưa phân bổ</option>
                    <optgroup label="Khu vực theo tầng"><c:forEach items="${floors}" var="floor">
                        <c:set var="key" value="floor:${floor.id}"/>
                        <option value="${key}" ${selected == key ? 'selected' : ''}><c:out value="${floor.label}"/></option>
                    </c:forEach></optgroup>
                    <optgroup label="Phòng"><c:forEach items="${rooms}" var="room">
                        <c:set var="key" value="room:${room.id}"/>
                        <option value="${key}" ${selected == key ? 'selected' : ''}><c:out value="${room.label}"/></option>
                    </c:forEach></optgroup>
                </select></label>
                <label>Trạng thái<select name="status">
                    <c:forEach items="${['AVAILABLE','IN_USE','OUT_OF_SERVICE','RETIRED']}" var="status">
                        <option value="${status}" ${(saveFailed ? param.status : item.status) == status ? 'selected' : ''}><c:out value="${labels[status]}"/></option>
                    </c:forEach>
                </select></label>
            </div>
            <button class="button" name="action" value="save">Lưu thiết bị</button>
        </form>
    </c:if>

</main>
<c:if test="${listing and not empty items}">
<script>
    (function () {
        var rows = Array.prototype.slice.call(document.querySelectorAll('#equipment-table tbody tr'));
        var search = document.getElementById('equipment-search');
        var category = document.getElementById('equipment-category');
        var status = document.getElementById('equipment-status');
        var count = document.getElementById('equipment-count');
        var pager = document.getElementById('equipment-pagination');
        var empty = document.getElementById('equipment-empty');
        var page = 1, size = 10, filtered = rows;
        function render() {
            var q = (search.value || '').trim().toLowerCase();
            filtered = rows.filter(function (row) {
                var heading = row.querySelector('th');
                return (!q || (heading.getAttribute('data-equipment-search') || '').indexOf(q) >= 0)
                    && (!category.value || heading.getAttribute('data-equipment-category') === category.value)
                    && (!status.value || heading.getAttribute('data-equipment-status') === status.value);
            });
            var pages = Math.max(1, Math.ceil(filtered.length / size));
            page = Math.min(page, pages);
            rows.forEach(function (row) { row.hidden = true; });
            filtered.slice((page - 1) * size, page * size).forEach(function (row) { row.hidden = false; });
            count.textContent = 'Hiển thị ' + filtered.length + ' / ' + rows.length + ' thiết bị';
            empty.hidden = filtered.length !== 0;
            pager.hidden = filtered.length <= size;
            document.getElementById('equipment-page-summary').textContent = 'Trang ' + page + ' / ' + pages;
            document.getElementById('equipment-page-number').textContent = page + ' / ' + pages;
            document.getElementById('equipment-previous').disabled = page <= 1;
            document.getElementById('equipment-next').disabled = page >= pages;
        }
        [search, category, status].forEach(function (input) {
            input.addEventListener(input.tagName === 'INPUT' ? 'input' : 'change', function () { page = 1; render(); });
        });
        document.getElementById('equipment-previous').addEventListener('click', function () { page--; render(); });
        document.getElementById('equipment-next').addEventListener('click', function () { page++; render(); });
        render();
    })();
</script>
</c:if>
<c:if test="${manager and (creating or not empty item)}">
<script>
    (function () {
        var nameInput = document.getElementById("equipment-name");
        var nameError = document.getElementById("equipment-name-error");
        if (!nameInput || !nameError) return;
        function validateName() {
            var tooLong = nameInput.value.length > 149;
            nameError.hidden = !tooLong;
            nameInput.setCustomValidity(tooLong ? nameError.textContent.trim() : "");
        }
        nameInput.addEventListener("input", validateName);
        validateName();

        var purchaseDate = document.getElementById("equipment-purchase-date");
        var warrantyExpiry = document.getElementById("equipment-warranty-expiry");
        if (!purchaseDate || !warrantyExpiry) return;
        function syncWarrantyMinimum() {
            if (purchaseDate.value) {
                warrantyExpiry.min = purchaseDate.value;
                if (warrantyExpiry.value && warrantyExpiry.value < purchaseDate.value) {
                    warrantyExpiry.value = "";
                }
            } else {
                warrantyExpiry.removeAttribute("min");
            }
        }
        purchaseDate.addEventListener("input", syncWarrantyMinimum);
        purchaseDate.addEventListener("change", syncWarrantyMinimum);
        warrantyExpiry.addEventListener("input", syncWarrantyMinimum);
        warrantyExpiry.addEventListener("change", syncWarrantyMinimum);
        syncWarrantyMinimum();
    })();
</script>
</c:if>
</body>
</html>
