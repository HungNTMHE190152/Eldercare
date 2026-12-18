<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" session="false" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fmt" uri="jakarta.tags.fmt" %>
<fmt:setLocale value="vi_VN"/>
<!doctype html>
<html lang="vi">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>Báo cáo thiết bị và giường | ElderCare</title>
    <%@ include file="stylesheet.jspf" %>
</head>
<body>
<%@ include file="app-header.jspf" %>
<main class="shell portal">
    <div class="workflow-toolbar">
        <div>
            <p class="eyebrow">Quản lý cơ sở vật chất</p>
            <h1>Báo cáo thiết bị và giường cần xử lý</h1>
            <p>Tiếp nhận và phân công xử lý, ghi nhận sửa chữa, sau đó kiểm tra an toàn trước khi đóng báo cáo và đưa thiết bị trở lại sử dụng.</p>
        </div>
        <a class="button button-outline" href="${pageContext.request.contextPath}/equipment">← Danh mục thiết bị</a>
    </div>
    <c:if test="${updated}"><p class="workflow-status" role="status">Đã cập nhật bước xử lý báo cáo.</p></c:if>
    <c:if test="${not empty error}"><p class="error" role="alert"><c:out value="${error}"/></p></c:if>
    <c:choose>
        <c:when test="${empty issues}">
            <section class="workflow-card"><h2>Không có sự cố đang xử lý</h2><p>Các báo cáo đang mở đã được xử lý hoặc xác nhận xong.</p></section>
        </c:when>
        <c:otherwise>
            <div class="workflow-list">
                <c:forEach items="${issues}" var="issue">
                    <article class="workflow-card workflow-action">
                        <div>
                            <p class="eyebrow">Báo cáo #${issue.id}</p>
                            <h2><c:out value="${issue.assetName}"/></h2>
                            <p class="notice-meta"><c:out value="${issue.category}"/> · Báo bởi <c:out value="${issue.reporterName}"/>
                                · <fmt:formatDate value="${issue.created}" pattern="dd/MM/yyyy HH:mm"/></p>
                            <c:if test="${not empty issue.location}"><p>Vị trí: <c:out value="${issue.location}"/></p></c:if>
                            <p><span class="workflow-status ${issue.severity == 'CRITICAL' or issue.severity == 'HIGH' ? 'status-alert' : ''}">Mức độ: <c:out value="${issuePriorities[issue.severity]}" default="Chưa phân loại"/></span>
                                <span class="workflow-status"><c:out value="${issueStatuses[issue.issueStatus]}" default="Đang xử lý"/></span></p>
                        </div>
                        <p><strong>Tình trạng được báo:</strong><br><c:out value="${issue.details}"/></p>
                        <p><strong>Biện pháp an toàn ban đầu:</strong><br><c:out value="${issue.immediateAction}" default="Chưa ghi nhận"/></p>
                        <c:if test="${issue.assetType == 'BED' and not empty issue.residentAtReport}"><p>Người già tại thời điểm báo hỏng: <c:out value="${issue.residentAtReport}"/>.</p></c:if>
                        <c:if test="${issue.assetType == 'BED' and not empty issue.currentResidentName}"><p class="notice status-alert"><strong>Hiện giường vẫn có người:</strong> <c:out value="${issue.currentResidentName}"/>. Hãy chuyển người già qua luồng lưu trú trước khi bắt đầu sửa.</p></c:if>
                        <c:if test="${issue.assetType == 'BED' and issue.bedStatus == 'RESERVED'}"><p class="notice status-alert">Giường hiện vẫn được giữ chỗ. Hãy xử lý việc giữ chỗ trong luồng lưu trú trước khi bắt đầu sửa.</p></c:if>
                        <c:if test="${issue.assetType == 'BED' and issue.bedStatus == 'OCCUPIED'}"><p class="notice status-alert">Giường hiện đang có người và đã bị khóa khỏi phân bổ mới. Chuyển người già qua luồng lưu trú trước khi bắt đầu sửa.</p></c:if>
                        <c:if test="${issue.assetType != 'BED'}"><p>Trạng thái thiết bị: <span class="workflow-status"><c:out value="${labels[issue.displayStatus]}" default="Tạm ngưng sử dụng"/></span></p></c:if>
                        <c:if test="${not empty issue.repairParty}"><p><strong>Phụ trách sửa:</strong> <c:out value="${issue.repairParty}"/>
                            <c:if test="${not empty issue.expectedCompletion}"> · Dự kiến xong: <c:out value="${issue.expectedCompletion}"/></c:if></p></c:if>
                        <c:if test="${not empty issue.actionPlan}"><p><strong>Phương án:</strong><br><c:out value="${issue.actionPlan}"/></p></c:if>
                        <c:if test="${not empty issue.relocationPlan}"><p><strong>Bố trí an toàn:</strong><br><c:out value="${issue.relocationPlan}"/></p></c:if>
                        <c:if test="${not empty issue.acceptedBy}"><p class="notice-meta">Tiếp nhận bởi <c:out value="${issue.acceptedBy}"/> · <c:out value="${issue.acceptedAt}"/></p></c:if>
                        <c:if test="${not empty issue.repairNotes}"><p><strong>Việc sửa chữa đã ghi nhận:</strong><br><c:out value="${issue.repairNotes}"/></p></c:if>
                        <c:if test="${not empty issue.inspectionNotes}"><p class="notice status-alert"><strong>Kiểm tra lần trước chưa đạt:</strong><br><c:out value="${issue.inspectionNotes}"/> · <c:out value="${issue.inspectionBy}"/> · <c:out value="${issue.inspectionAt}"/></p></c:if>
                        <c:if test="${not empty issue.repairedBy}"><p class="notice-meta">Sửa chữa được ghi nhận bởi <c:out value="${issue.repairedBy}"/> · <c:out value="${issue.repairedAt}"/></p></c:if>
                        <c:choose>
                            <c:when test="${issue.issueStatus == 'PENDING'}">
                                <form class="workflow-action-form" method="post">
                                    <input type="hidden" name="csrf" value="${csrf}">
                                    <input type="hidden" name="issueId" value="${issue.id}">
                                    <h3>1. Tiếp nhận và lập phương án</h3>
                                    <div class="workflow-fields">
                                        <label>Người / đơn vị sửa chữa
                                            <input name="repairParty" maxlength="160" required placeholder="Ví dụ: nhân viên kỹ thuật hoặc nhà cung cấp">
                                        </label>
                                        <label>Ngày dự kiến hoàn tất
                                            <input type="date" name="expectedCompletion">
                                        </label>
                                        <label>Phương án xử lý và kiểm soát an toàn
                                            <textarea name="actionPlan" rows="3" maxlength="1500" required placeholder="Nêu việc cần làm, mức độ ưu tiên và cách hạn chế nguy cơ"></textarea>
                                        </label>
                                    </div>
                                    <c:if test="${issue.assetType == 'BED' and (not empty issue.residentAtReport or not empty issue.currentResidentName or issue.reportedBedStatus == 'OCCUPIED' or issue.reportedBedStatus == 'RESERVED' or issue.bedStatus == 'OCCUPIED' or issue.bedStatus == 'RESERVED')}">
                                        <label>Vị trí / giường thay thế hoặc phương án xử lý giữ chỗ
                                            <input name="relocationPlan" maxlength="500" required placeholder="Ghi nơi thay thế hoặc cách giải quyết việc giữ chỗ">
                                        </label>
                                    </c:if>
                                    <div class="equipment-issue-actions">
                                        <c:if test="${issue.assetType == 'BED' and (not empty issue.residentAtReport or not empty issue.currentResidentName or issue.reportedBedStatus == 'OCCUPIED' or issue.reportedBedStatus == 'RESERVED' or issue.bedStatus == 'OCCUPIED' or issue.bedStatus == 'RESERVED')}">
                                            <label class="equipment-safety-confirm"><input type="checkbox" name="residentSafetyConfirmed" value="1" required><span>Tôi xác nhận đã chuyển người già / xử lý giữ chỗ qua luồng lưu trú và bảo đảm an toàn trước khi sửa giường.</span></label>
                                        </c:if>
                                        <button class="button" type="submit" name="action" value="acceptIssue">Tiếp nhận và bắt đầu xử lý</button>
                                    </div>
                                </form>
                            </c:when>
                            <c:when test="${issue.issueStatus == 'IN_PROGRESS'}">
                                <form class="workflow-action-form" method="post">
                                    <input type="hidden" name="csrf" value="${csrf}">
                                    <input type="hidden" name="issueId" value="${issue.id}">
                                    <h3>2. Ghi nhận sửa chữa</h3>
                                    <label>Công việc đã làm / kết quả sửa chữa
                                        <textarea name="repairNotes" rows="3" maxlength="1500" required placeholder="Ghi linh kiện đã thay, việc đã sửa hoặc kết luận của đơn vị kỹ thuật"></textarea>
                                    </label>
                                    <button class="button" type="submit" name="action" value="completeRepair">Chuyển sang chờ kiểm tra an toàn</button>
                                </form>
                            </c:when>
                            <c:otherwise>
                                <form class="workflow-action-form" method="post">
                                    <input type="hidden" name="csrf" value="${csrf}">
                                    <input type="hidden" name="issueId" value="${issue.id}">
                                    <h3>3. Kiểm tra trước khi đóng báo cáo</h3>
                                    <c:choose>
                                        <c:when test="${issue.assetType == 'BED'}">
                                            <input type="hidden" name="status" value="BED_REPAIRED">
                                            <p>Chỉ đóng báo cáo sau khi đã kiểm tra giường an toàn. Trạng thái đang có người già sẽ được giữ nguyên.</p>
                                        </c:when>
                                        <c:otherwise>
                                            <label>Trạng thái thiết bị sau kiểm tra
                                                <select name="status" required>
                                                    <c:forEach items="${['AVAILABLE','IN_USE','OUT_OF_SERVICE','RETIRED']}" var="status">
                                                        <option value="${status}" ${issue.displayStatus == status ? 'selected' : ''}><c:out value="${labels[status]}"/></option>
                                                    </c:forEach>
                                                </select>
                                            </label>
                                        </c:otherwise>
                                    </c:choose>
                                    <label>Kết quả kiểm tra an toàn
                                        <textarea name="resolution" rows="3" maxlength="1000" required placeholder="Ghi kết quả chạy thử và lý do đưa thiết bị trở lại sử dụng hoặc tiếp tục ngừng dùng"></textarea>
                                    </label>
                                    <button class="button" type="submit" name="action" value="verifyIssue">Xác nhận kiểm tra và đóng báo cáo</button>
                                </form>
                                <form class="workflow-action-form" method="post">
                                    <input type="hidden" name="csrf" value="${csrf}">
                                    <input type="hidden" name="issueId" value="${issue.id}">
                                    <h3>Kiểm tra chưa đạt?</h3>
                                    <label>Hạng mục cần khắc phục trước khi kiểm tra lại
                                        <textarea name="inspectionNotes" rows="3" maxlength="1500" required placeholder="Ghi rõ điểm chưa an toàn; báo cáo vẫn mở và tài sản tiếp tục bị khóa"></textarea>
                                    </label>
                                    <button class="button button-outline" type="submit" name="action" value="retryRepair">Yêu cầu sửa tiếp</button>
                                </form>
                            </c:otherwise>
                        </c:choose>
                    </article>
                </c:forEach>
            </div>
        </c:otherwise>
    </c:choose>
    <section class="workflow-card workflow-action" style="margin-top:1rem;">
        <h2>Lịch sử kiểm tra gần đây</h2>
        <c:choose>
            <c:when test="${empty issueHistory}"><p>Chưa có báo cáo nào được xử lý.</p></c:when>
            <c:otherwise>
                <div class="workflow-list">
                    <c:forEach items="${issueHistory}" var="issue">
                        <article>
                            <strong><c:out value="${issue.assetName}"/></strong>
                            <p class="notice-meta"><fmt:formatDate value="${issue.created}" pattern="dd/MM/yyyy HH:mm"/> · Báo bởi <c:out value="${issue.reporterName}"/> · <c:out value="${issuePriorities[issue.severity]}" default="Chưa phân loại"/></p>
                            <c:if test="${not empty issue.location}"><p>Vị trí: <c:out value="${issue.location}"/></p></c:if>
                            <p><c:out value="${issue.details}"/></p>
                            <c:if test="${not empty issue.immediateAction}"><p><strong>An toàn ban đầu:</strong> <c:out value="${issue.immediateAction}"/></p></c:if>
                            <c:if test="${not empty issue.actionPlan}"><p><strong>Phương án:</strong> <c:out value="${issue.actionPlan}"/></p></c:if>
                            <c:if test="${not empty issue.repairParty}"><p><strong>Phụ trách:</strong> <c:out value="${issue.repairParty}"/></p></c:if>
                            <c:if test="${not empty issue.relocationPlan}"><p><strong>Bố trí thay thế:</strong> <c:out value="${issue.relocationPlan}"/></p></c:if>
                            <c:if test="${not empty issue.repairNotes}"><p><strong>Sửa chữa:</strong> <c:out value="${issue.repairNotes}"/></p></c:if>
                            <c:if test="${not empty issue.inspectionNotes}"><p><strong>Khắc phục sau kiểm tra chưa đạt:</strong> <c:out value="${issue.inspectionNotes}"/></p></c:if>
                            <c:if test="${not empty issue.acceptedBy}"><p>Tiếp nhận bởi <c:out value="${issue.acceptedBy}"/> · <c:out value="${issue.acceptedAt}"/></p></c:if>
                            <c:if test="${not empty issue.repairedAt}"><p>Sửa xong · <c:out value="${issue.repairedAt}"/></p></c:if>
                            <p>Trạng thái sau kiểm tra: <span class="workflow-status"><c:out value="${issue.resolvedStatus == 'BED_REPAIRED' ? 'Đã sửa chữa' : labels[issue.resolvedStatus]}" default="${issue.resolvedStatus}"/></span>
                                · Xác nhận bởi <c:out value="${issue.resolvedBy}"/><c:if test="${not empty issue.resolvedAt}"> · <c:out value="${issue.resolvedAt}"/></c:if></p>
                            <c:if test="${not empty issue.resolution}"><p>Ghi chú: <c:out value="${issue.resolution}"/></p></c:if>
                        </article>
                    </c:forEach>
                </div>
            </c:otherwise>
        </c:choose>
    </section>
</main>
</body>
</html>
