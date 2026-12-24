<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" session="false" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fmt" uri="jakarta.tags.fmt" %>
<%@ taglib prefix="fn" uri="jakarta.tags.functions" %>
<fmt:setLocale value="vi_VN"/>
<!doctype html>
<html lang="vi">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>Hồ sơ lưu trú | ElderCare</title>
    <%@ include file="stylesheet.jspf" %>
</head>
<body class="adm-body" id="top">
    <%@ include file="admission-header.jspf" %>
    <main class="shell adm-main">
        <section class="adm-page-head">
            <div>
                <p class="eyebrow">Tiếp nhận cư dân</p>
                <h1>${role == 'ELDERLY' ? 'Lưu trú của tôi' : 'Hồ sơ lưu trú'}</h1>
                <p class="adm-page-sub">${role == 'FAMILY' ? 'Theo dõi tiến độ xác minh, hợp đồng và thanh toán của các hồ sơ gia đình.' : role == 'ELDERLY' ? 'Tự đăng ký lưu trú, theo dõi duyệt hồ sơ, hợp đồng và thanh toán của bạn.' : 'Quản lý hàng chờ tiếp nhận, lọc nhanh theo trạng thái và loại phòng.'}</p>
            </div>
            <div class="adm-head-actions">
                <a class="button button-outline" href="${pageContext.request.contextPath}/admissions/transfers">
                    <svg class="adm-icon" viewBox="0 0 24 24" aria-hidden="true"><path d="M7 16l-4-4 4-4M3 12h14M17 8l4 4-4 4M21 12H7"/></svg>
                    Yêu cầu chuyển giường<c:if test="${openTransferCount > 0}"> (${openTransferCount})</c:if>
                </a>
                <c:if test="${role == 'FAMILY' or role == 'ELDERLY'}">
                    <a class="button" href="${pageContext.request.contextPath}/admissions/new">
                        <svg class="adm-icon" viewBox="0 0 24 24" aria-hidden="true"><path d="M12 5v14M5 12h14"/></svg>
                        ${role == 'ELDERLY' ? 'Tự đăng ký lưu trú' : 'Tạo yêu cầu lưu trú'}
                    </a>
                </c:if>
                <c:if test="${role == 'MANAGER'}">
                    <a class="button button-outline" href="${pageContext.request.contextPath}/admissions/inventory">
                        <svg class="adm-icon" viewBox="0 0 24 24" aria-hidden="true"><path d="M3 10h18M4 18V8a2 2 0 0 1 2-2h12a2 2 0 0 1 2 2v10M4 14h16"/></svg>
                        Danh mục phòng &amp; giường
                    </a>
                </c:if>
            </div>
        </section>

        <c:if test="${not empty notice}">
            <p class="adm-callout adm-callout--ok" role="status"><c:out value="${notice}"/></p>
        </c:if>

        <section class="adm-stat-grid" aria-label="Thống kê nhanh hồ sơ">
            <a class="adm-stat-card ${empty statusFilter and (empty selectedQueue or selectedQueue == 'all') ? 'is-active' : ''}" href="${pageContext.request.contextPath}/admissions${not empty queues ? '?queue=all' : ''}">
                <div>
                    <span class="adm-stat-label">Tổng hồ sơ</span>
                    <strong class="adm-stat-num">${kpiTotal}</strong>
                </div>
                <span class="adm-stat-icon" aria-hidden="true">
                    <svg class="adm-icon" viewBox="0 0 24 24"><path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z"/><path d="M14 2v6h6M8 13h8M8 17h5"/></svg>
                </span>
            </a>
            <a class="adm-stat-card adm-stat-card--amber ${statusFilter == 'IN_PROGRESS' ? 'is-active' : ''}" href="${pageContext.request.contextPath}/admissions?${not empty queues ? 'queue=all&' : ''}status=IN_PROGRESS">
                <div>
                    <span class="adm-stat-label">Đang xử lý</span>
                    <strong class="adm-stat-num">${kpiProcessing}</strong>
                </div>
                <span class="adm-stat-icon" aria-hidden="true">
                    <svg class="adm-icon" viewBox="0 0 24 24"><circle cx="12" cy="12" r="9"/><path d="M12 7v5l3 3"/></svg>
                </span>
            </a>
            <a class="adm-stat-card adm-stat-card--danger ${statusFilter == 'ATTENTION' ? 'is-active' : ''}" href="${pageContext.request.contextPath}/admissions?${not empty queues ? 'queue=all&' : ''}status=ATTENTION">
                <div>
                    <span class="adm-stat-label">Cần bổ sung / Từ chối</span>
                    <strong class="adm-stat-num">${kpiAttention}</strong>
                </div>
                <span class="adm-stat-icon" aria-hidden="true">
                    <svg class="adm-icon" viewBox="0 0 24 24"><circle cx="12" cy="12" r="9"/><path d="M12 8v4M12 16h.01"/></svg>
                </span>
            </a>
            <a class="adm-stat-card adm-stat-card--success ${statusFilter == 'ADMITTED' ? 'is-active' : ''}" href="${pageContext.request.contextPath}/admissions?${not empty queues ? 'queue=all&' : ''}status=ADMITTED">
                <div>
                    <span class="adm-stat-label">Đã tiếp nhận</span>
                    <strong class="adm-stat-num">${kpiAdmitted}</strong>
                </div>
                <span class="adm-stat-icon" aria-hidden="true">
                    <svg class="adm-icon" viewBox="0 0 24 24"><path d="M20 6L9 17l-5-5"/></svg>
                </span>
            </a>
        </section>

        <section class="adm-filter-card" aria-label="Bộ lọc hồ sơ lưu trú">
            <c:if test="${not empty queues}">
                <nav class="adm-queue-row" aria-label="Hàng chờ công việc">
                    <c:forEach items="${queues}" var="queue">
                        <c:url var="queueUrl" value="/admissions">
                            <c:param name="queue" value="${queue.id}"/>
                            <c:if test="${not empty q}"><c:param name="q" value="${q}"/></c:if>
                            <c:if test="${not empty roomFilter}"><c:param name="room" value="${roomFilter}"/></c:if>
                            <c:if test="${sort != 'newest'}"><c:param name="sort" value="${sort}"/></c:if>
                            <c:if test="${pageSize != 10}"><c:param name="size" value="${pageSize}"/></c:if>
                        </c:url>
                        <a class="adm-queue-tab" href="${queueUrl}" ${selectedQueue == queue.id ? 'aria-current="page"' : ''}>
                            <span><c:out value="${queue.label}"/></span>
                            <span class="adm-queue-count">${queue.count}</span>
                        </a>
                    </c:forEach>
                </nav>
            </c:if>

            <form class="adm-filter-controls" id="adm-filter-form" method="get" action="${pageContext.request.contextPath}/admissions">
                <c:if test="${not empty queues}">
                    <input type="hidden" name="queue" value="${not empty statusFilter ? 'all' : selectedQueue}">
                </c:if>
                <c:if test="${pageSize != 10}">
                    <input type="hidden" name="size" value="${pageSize}">
                </c:if>
                <div class="adm-search-box">
                    <svg class="adm-icon adm-icon--sm" viewBox="0 0 24 24" aria-hidden="true"><circle cx="11" cy="11" r="7"/><path d="M21 21l-4.35-4.35"/></svg>
                    <input name="q" type="search" maxlength="150" aria-label="Tìm kiếm hồ sơ" placeholder="Tìm mã #hồ sơ, tên cư dân, người thân, số CCCD..." value="<c:out value='${q}'/>">
                </div>
                <select class="adm-filter-select" name="status" aria-label="Lọc theo trạng thái" data-auto-submit>
                    <option value="">Tất cả trạng thái</option>
                    <option value="IN_PROGRESS" ${statusFilter == 'IN_PROGRESS' ? 'selected' : ''}>Đang xử lý</option>
                    <option value="ATTENTION" ${statusFilter == 'ATTENTION' ? 'selected' : ''}>Cần bổ sung / Từ chối</option>
                    <c:forEach items="${statusOptions}" var="stOpt">
                        <option value="${stOpt.key}" ${statusFilter == stOpt.key ? 'selected' : ''}><c:out value="${stOpt.value}"/></option>
                    </c:forEach>
                </select>
                <select class="adm-filter-select" name="room" aria-label="Lọc theo loại phòng" data-auto-submit>
                    <option value="">Tất cả loại phòng</option>
                    <c:forEach items="${roomTypeOptions}" var="rtOpt">
                        <option value="${rtOpt.key}" ${roomFilter == rtOpt.key ? 'selected' : ''}><c:out value="${rtOpt.value}"/></option>
                    </c:forEach>
                </select>
                <select class="adm-filter-select" name="sort" aria-label="Sắp xếp" data-auto-submit>
                    <option value="newest" ${sort == 'newest' ? 'selected' : ''}>Mới nhất trước</option>
                    <option value="oldest" ${sort == 'oldest' ? 'selected' : ''}>Cũ nhất trước</option>
                    <option value="start_asc" ${sort == 'start_asc' ? 'selected' : ''}>Ngày tiếp nhận gần nhất</option>
                    <option value="name_asc" ${sort == 'name_asc' ? 'selected' : ''}>Tên cư dân (A → Z)</option>
                </select>
                <div class="adm-filter-btns">
                    <button class="button" type="submit">Lọc</button>
                    <c:if test="${not empty q or not empty statusFilter or not empty roomFilter or sort != 'newest'}">
                        <a class="button button-outline" href="${pageContext.request.contextPath}/admissions${not empty queues ? '?queue=' : ''}${not empty queues ? selectedQueue : ''}">Đặt lại</a>
                    </c:if>
                </div>
            </form>

            <div class="adm-filter-meta">
                <span>
                    <c:choose>
                        <c:when test="${totalFiltered > 0}">
                            Hiển thị <strong>${pageFrom}–${pageTo}</strong> trong <strong>${totalFiltered}</strong> hồ sơ<c:if test="${totalFiltered < totalBeforeFilter}"> (lọc từ ${totalBeforeFilter})</c:if>
                        </c:when>
                        <c:otherwise>
                            Hiển thị <strong>0</strong> / ${totalBeforeFilter} hồ sơ
                        </c:otherwise>
                    </c:choose>
                </span>
                <c:if test="${totalFiltered > 0}">
                    <span>Trang <strong>${currentPage}</strong> / ${totalPages}</span>
                </c:if>
            </div>
        </section>

        <c:choose>
            <c:when test="${empty requests}">
                <div class="adm-empty-card">
                    <p>${not empty q or not empty statusFilter or not empty roomFilter ? 'Không có hồ sơ nào khớp với bộ lọc hiện tại.' : (role == 'FAMILY' or role == 'ELDERLY' or selectedQueue == 'all') ? 'Chưa có yêu cầu lưu trú nào.' : 'Không có hồ sơ cần xử lý trong hàng chờ này.'}</p>
                    <c:if test="${(role == 'FAMILY' or role == 'ELDERLY') and empty q and empty statusFilter and empty roomFilter}">
                        <div class="actions" style="justify-content:center; margin-top:1rem;">
                            <a class="button" href="${pageContext.request.contextPath}/admissions/new">${role == 'ELDERLY' ? 'Tự đăng ký lưu trú đầu tiên' : 'Tạo yêu cầu lưu trú đầu tiên'}</a>
                        </div>
                    </c:if>
                </div>
            </c:when>
            <c:otherwise>
                <div class="adm-table-wrap">
                    <table class="adm-table">
                        <thead>
                            <tr>
                                <th scope="col">Cư dân &amp; Hồ sơ</th>
                                <th scope="col">Kỳ lưu trú</th>
                                <th scope="col">Loại phòng</th>
                                <th scope="col">Trạng thái</th>
                                <th scope="col">Bước tiếp theo</th>
                                <th scope="col" style="text-align:right;">Thao tác</th>
                            </tr>
                        </thead>
                        <tbody>
                            <c:forEach items="${requests}" var="entry">
                                <c:set var="st" value="${entry.status}"/>
                                <c:set var="tone" value="${st == 'ADMITTED' ? 'success' : (st == 'REJECTED' or st == 'NEEDS_DOCUMENTS' or st == 'CONTRACT_CHANGES' or st == 'CANCELLED') ? 'danger' : (st == 'APPROVED' or st == 'ROOM_SELECTED' or st == 'CONFIRMED') ? 'teal' : 'amber'}"/>
                                <tr>
                                    <td>
                                        <div class="adm-cell-head">
                                            <span class="adm-id-chip"><c:out value="${entry.admissionCode}" default="HS-${entry.id}"/></span>
                                            <a class="adm-cell-name" href="${pageContext.request.contextPath}/admissions/${entry.id}"><c:out value="${entry.elderly}"/></a>
                                        </div>
                                        <div class="adm-cell-meta">
                                            <c:if test="${not empty entry.elderlyCccd}">
                                                <span class="adm-cccd-inline">CCCD <c:out value="${entry.elderlyCccd}"/></span>
                                            </c:if>
                                            <c:if test="${role != 'FAMILY' and role != 'ELDERLY'}">
                                                <span class="adm-rep-inline">Đại diện: <c:out value="${entry.familyClean}" default="${entry.family}"/></span>
                                            </c:if>
                                        </div>
                                    </td>
                                    <td>
                                        <span class="adm-date-range">${entry.startsVi} → ${entry.endsVi}</span>
                                        <c:if test="${not empty entry.stayDays}">
                                            <span class="adm-date-days"><c:out value="${entry.stayDurationVi}" default="${entry.stayDays} ngày"/></span>
                                        </c:if>
                                    </td>
                                    <td>
                                        <span class="adm-room-main-line"><c:out value="${entry.roomTierLine}" default="${entry.roomTypeVi}"/></span>
                                        <c:if test="${not empty entry.roomBedLine}">
                                            <span class="adm-room-sub-line"><c:out value="${entry.roomBedLine}"/></span>
                                        </c:if>
                                    </td>
                                    <td>
                                        <c:choose>
                                            <c:when test="${st == 'ADMITTED' and entry.stayStatus == 'COMPLETED'}">
                                                <span class="status-badge status-badge--neutral">Đã xuất viện</span>
                                            </c:when>
                                            <c:otherwise>
                                                <span class="status-badge status-badge--${tone}">
                                                    <c:out value="${statuses[st]}" default="${st}"/>
                                                </span>
                                                <c:if test="${entry.reservationExpired}">
                                                    <span class="status-badge status-badge--danger" style="margin-top:.28rem;">Quá hạn giữ giường</span>
                                                </c:if>
                                                <c:if test="${entry.pendingTransfers > 0}">
                                                    <span class="status-badge status-badge--amber" style="margin-top:.28rem;">Yêu cầu đổi phòng</span>
                                                </c:if>
                                            </c:otherwise>
                                        </c:choose>
                                    </td>
                                    <td>
                                        <c:choose>
                                            <c:when test="${not empty entry.nextAction}">
                                                <c:if test="${not empty entry.nextActor}">
                                                    <span class="adm-next-actor"><c:out value="${entry.nextActor}"/></span>
                                                </c:if>
                                                <span class="adm-next-action"><c:out value="${entry.nextAction}"/></span>
                                            </c:when>
                                            <c:otherwise>
                                                <span class="adm-next-none">—</span>
                                            </c:otherwise>
                                        </c:choose>
                                    </td>
                                    <td style="text-align:right;">
                                        <a class="adm-row-action" href="${pageContext.request.contextPath}/admissions/${entry.id}">
                                            Chi tiết
                                            <svg class="adm-icon adm-icon--sm" viewBox="0 0 24 24" aria-hidden="true"><path d="M5 12h14M13 6l6 6-6 6"/></svg>
                                        </a>
                                    </td>
                                </tr>
                            </c:forEach>
                        </tbody>
                    </table>
                </div>

                <div class="adm-pagination" aria-label="Phân trang danh sách hồ sơ">
                    <form class="adm-page-size" method="get" action="${pageContext.request.contextPath}/admissions">
                        <c:if test="${not empty selectedQueue}"><input type="hidden" name="queue" value="${selectedQueue}"></c:if>
                        <c:if test="${not empty q}"><input type="hidden" name="q" value="<c:out value='${q}'/>"></c:if>
                        <c:if test="${not empty statusFilter}"><input type="hidden" name="status" value="${statusFilter}"></c:if>
                        <c:if test="${not empty roomFilter}"><input type="hidden" name="room" value="<c:out value='${roomFilter}'/>"></c:if>
                        <c:if test="${sort != 'newest'}"><input type="hidden" name="sort" value="${sort}"></c:if>
                        <label for="adm-page-size-select">Hiển thị</label>
                        <select id="adm-page-size-select" class="adm-filter-select" name="size" onchange="this.form.submit()">
                            <option value="5" ${pageSize == 5 ? 'selected' : ''}>5</option>
                            <option value="10" ${pageSize == 10 ? 'selected' : ''}>10</option>
                            <option value="20" ${pageSize == 20 ? 'selected' : ''}>20</option>
                            <option value="50" ${pageSize == 50 ? 'selected' : ''}>50</option>
                        </select>
                        <span>hồ sơ / trang</span>
                    </form>

                    <c:if test="${totalPages > 1}">
                        <nav class="adm-page-nav" aria-label="Chuyển trang">
                            <c:choose>
                                <c:when test="${currentPage > 1}">
                                    <c:url var="prevUrl" value="/admissions">
                                        <c:if test="${not empty selectedQueue}"><c:param name="queue" value="${selectedQueue}"/></c:if>
                                        <c:if test="${not empty q}"><c:param name="q" value="${q}"/></c:if>
                                        <c:if test="${not empty statusFilter}"><c:param name="status" value="${statusFilter}"/></c:if>
                                        <c:if test="${not empty roomFilter}"><c:param name="room" value="${roomFilter}"/></c:if>
                                        <c:if test="${sort != 'newest'}"><c:param name="sort" value="${sort}"/></c:if>
                                        <c:if test="${pageSize != 10}"><c:param name="size" value="${pageSize}"/></c:if>
                                        <c:param name="page" value="${currentPage - 1}"/>
                                    </c:url>
                                    <a class="adm-page-btn" href="${prevUrl}" rel="prev">← Trước</a>
                                </c:when>
                                <c:otherwise>
                                    <span class="adm-page-btn is-disabled" aria-disabled="true">← Trước</span>
                                </c:otherwise>
                            </c:choose>

                            <c:forEach items="${pageNumbers}" var="pNum">
                                <c:choose>
                                    <c:when test="${pNum == 0}">
                                        <span class="adm-page-ellipsis" aria-hidden="true">…</span>
                                    </c:when>
                                    <c:when test="${pNum == currentPage}">
                                        <span class="adm-page-btn is-active" aria-current="page">${pNum}</span>
                                    </c:when>
                                    <c:otherwise>
                                        <c:url var="pageUrl" value="/admissions">
                                            <c:if test="${not empty selectedQueue}"><c:param name="queue" value="${selectedQueue}"/></c:if>
                                            <c:if test="${not empty q}"><c:param name="q" value="${q}"/></c:if>
                                            <c:if test="${not empty statusFilter}"><c:param name="status" value="${statusFilter}"/></c:if>
                                            <c:if test="${not empty roomFilter}"><c:param name="room" value="${roomFilter}"/></c:if>
                                            <c:if test="${sort != 'newest'}"><c:param name="sort" value="${sort}"/></c:if>
                                            <c:if test="${pageSize != 10}"><c:param name="size" value="${pageSize}"/></c:if>
                                            <c:param name="page" value="${pNum}"/>
                                        </c:url>
                                        <a class="adm-page-btn" href="${pageUrl}">${pNum}</a>
                                    </c:otherwise>
                                </c:choose>
                            </c:forEach>

                            <c:choose>
                                <c:when test="${currentPage < totalPages}">
                                    <c:url var="nextUrl" value="/admissions">
                                        <c:if test="${not empty selectedQueue}"><c:param name="queue" value="${selectedQueue}"/></c:if>
                                        <c:if test="${not empty q}"><c:param name="q" value="${q}"/></c:if>
                                        <c:if test="${not empty statusFilter}"><c:param name="status" value="${statusFilter}"/></c:if>
                                        <c:if test="${not empty roomFilter}"><c:param name="room" value="${roomFilter}"/></c:if>
                                        <c:if test="${sort != 'newest'}"><c:param name="sort" value="${sort}"/></c:if>
                                        <c:if test="${pageSize != 10}"><c:param name="size" value="${pageSize}"/></c:if>
                                        <c:param name="page" value="${currentPage + 1}"/>
                                    </c:url>
                                    <a class="adm-page-btn" href="${nextUrl}" rel="next">Sau →</a>
                                </c:when>
                                <c:otherwise>
                                    <span class="adm-page-btn is-disabled" aria-disabled="true">Sau →</span>
                                </c:otherwise>
                            </c:choose>
                        </nav>
                    </c:if>
                </div>
            </c:otherwise>
        </c:choose>
    </main>
    <%@ include file="admission-footer.jspf" %>
    <script>
        (function () {
            var form = document.getElementById('adm-filter-form');
            if (!form) { return; }
            form.querySelectorAll('[data-auto-submit]').forEach(function (sel) {
                sel.addEventListener('change', function () {
                    if (sel.name === 'status' && sel.value) {
                        var qInput = form.querySelector('input[name="queue"]');
                        if (qInput) { qInput.value = 'all'; }
                    }
                    form.submit();
                });
            });
        })();
    </script>
</body>
</html>
