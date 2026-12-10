package com.eldercare.constants;

/**
 * Every message shown to users. Change the wording here instead of inside controllers or services.
 */
public final class Message {
    private Message() {}

    // Common
    public static final String INVALID_ACTION = "Thao tác không hợp lệ.";
    public static final String FORBIDDEN_ACTION = "Bạn không có quyền thực hiện thao tác này.";
    public static final String INVALID_FORM_TOKEN = "Phiên biểu mẫu không hợp lệ.";
    public static final String UPLOAD_TOO_LARGE = "Tệp tải lên vượt quá dung lượng cho phép.";

    // Sign in and registration
    public static final String LOGIN_CHECK_EMAIL_PASSWORD = "Hãy kiểm tra địa chỉ email và mật khẩu.";
    public static final String REGISTER_INVALID = "Kiểm tra thông tin và nhập hai mật khẩu giống nhau, ít nhất 15 ký tự.";
    public static final String REGISTER_EMAIL_TAKEN = "Email này đã được sử dụng. Bạn có thể đăng nhập bằng email đó.";
    public static final String LOGIN_FAILED = "Email, mật khẩu hoặc trạng thái tài khoản không hợp lệ.";
    public static final String ACCOUNT_SYSTEM_UNAVAILABLE = "Tạm thời không thể kết nối hệ thống tài khoản. Vui lòng thử lại.";

    // Portal
    public static final String PORTAL_FORBIDDEN = "Bạn không có quyền truy cập khu vực này.";
    public static final String PORTAL_UNAVAILABLE = "Tạm thời không thể kiểm tra quyền truy cập.";

    // Account administration
    public static final String ADMIN_UNAVAILABLE = "Tạm thời không thể truy cập dữ liệu tài khoản.";
    public static final String ACCOUNT_FORM_INVALID = "Kiểm tra thông tin tài khoản và nhập hai mật khẩu giống nhau từ 15 đến 128 ký tự.";
    public static final String EMAIL_TAKEN = "Email này đã được sử dụng.";
    public static final String RESIDENT_ACCOUNT_CREATED = "Đã tạo và liên kết tài khoản Cư dân.";
    public static final String ACCOUNT_CREATED_PREFIX = "Đã tạo tài khoản ";
    public static final String STAFF_UNAVAILABLE = "Tài khoản nhân viên không còn khả dụng.";
    public static final String POSITION_UPDATED = "Đã cập nhật chức vụ nhân viên.";
    public static final String STATUS_CHANGE_FAILED = "Không thể đổi trạng thái tài khoản này. Vui lòng tải lại danh sách.";
    public static final String ACCOUNT_UNLOCKED = "Đã mở khóa tài khoản.";
    public static final String ACCOUNT_LOCKED = "Đã khóa tài khoản.";
    public static final String INVALID_ACCOUNT = "Tài khoản không hợp lệ.";
    public static final String INVALID_POSITION = "Vui lòng chọn chức vụ nhân viên hợp lệ.";
    public static final String RESIDENT_NOT_LINKABLE = "Cư dân đã có tài khoản hoặc chưa có hồ sơ lưu trú đang hoạt động.";

    // Profile
    public static final String PROFILE_UNAVAILABLE = "Hồ sơ tạm thời không khả dụng.";
    public static final String PROFILE_INVALID = "Kiểm tra họ tên, email và số điện thoại.";
    public static final String PROFILE_CHANGED = "Tài khoản vừa thay đổi. Vui lòng tải lại hồ sơ.";
    public static final String PROFILE_UPDATED = "Đã cập nhật hồ sơ.";
    public static final String EMAIL_CHANGE_NEEDS_PASSWORD = "Nhập đúng mật khẩu hiện tại để thay đổi email đăng nhập.";
    public static final String NEW_PASSWORD_INVALID = "Nhập mật khẩu hiện tại và dùng từ 15 đến 128 ký tự cho mật khẩu mới.";
    public static final String NEW_PASSWORD_MISMATCH = "Xác nhận mật khẩu mới chưa khớp.";
    public static final String NEW_PASSWORD_SAME = "Mật khẩu mới phải khác mật khẩu hiện tại.";
    public static final String CURRENT_PASSWORD_WRONG = "Mật khẩu hiện tại không đúng hoặc tài khoản vừa thay đổi.";
    public static final String PASSWORD_CHANGED = "Đã đổi mật khẩu. Dùng mật khẩu mới cho lần đăng nhập tiếp theo.";

    // Password reset
    public static final String RESET_EMAIL_INVALID = "Vui lòng nhập email hợp lệ.";
    public static final String RESET_NOT_CONFIGURED = "Dịch vụ gửi OTP chưa được cấu hình.";
    public static final String RESET_BUSY = "Hệ thống đang bận. Vui lòng thử lại sau.";
    public static final String RESET_FORM_INVALID = "Nhập OTP gồm 6 số và hai mật khẩu mới giống nhau, từ 15 đến 128 ký tự.";
    public static final String RESET_CODE_REJECTED = "Mã OTP không đúng, đã hết hạn hoặc đã hết lượt thử.";
    public static final String RESET_UNAVAILABLE = "Đặt lại mật khẩu tạm thời không khả dụng.";

    // Admissions: form input
    public static final String ADMISSION_UNAVAILABLE = "Hệ thống hồ sơ tạm thời không khả dụng. Vui lòng thử lại.";
    public static final String ADMISSION_FIELD_INVALID = "Vui lòng điền đủ thông tin bắt buộc và kiểm tra độ dài nội dung.";
    public static final String ADMISSION_YEAR_INVALID = "Năm trong hồ sơ không hợp lệ.";
    public static final String ADMISSION_DATE_INVALID = "Vui lòng kiểm tra các trường ngày tháng.";
    public static final String ADMISSION_CHOICE_INVALID = "Vui lòng chọn một giá trị hợp lệ.";
    public static final String ADMISSION_DATES_INCONSISTENT = "Kiểm tra ngày sinh, ngày dự kiến vào và ngày dự kiến kết thúc.";
    public static final String GENDER_REQUIRED = "Vui lòng chọn giới tính.";
    public static final String CONFIRMATION_REQUIRED = "Vui lòng đánh dấu xác nhận trước khi tiếp tục.";
    public static final String FLOOR_INVALID = "Tầng phải là số từ 0 đến 99.";
    public static final String PROOF_REQUIRED = "Vui lòng đính kèm giấy tờ xác minh dạng PDF.";
    public static final String PDF_ONLY = "Chỉ nhận tệp PDF tối đa 5 MB.";

    // Admissions: business rules
    public static final String ROOM_TYPE_INVALID = "Loại phòng không hợp lệ.";
    public static final String FLOOR_INACTIVE = "Tầng đã ngừng hoạt động.";
    public static final String ROOM_CONFLICT = "Phòng đã tồn tại với loại phòng khác hoặc đang ngừng sử dụng.";
    public static final String ROOM_FULL = "Phòng đã đủ số giường theo loại phòng.";
    public static final String BED_EXISTS = "Mã giường đã tồn tại trong phòng.";
    public static final String SERVICE_UNAVAILABLE = "Một dịch vụ đã chọn không còn khả dụng.";
    public static final String STAY_EXPIRED = "Đã quá thời gian lưu trú dự kiến của hồ sơ này.";
    public static final String BED_UNAVAILABLE = "Giường không còn khả dụng. Vui lòng chọn giường khác.";
    public static final String CHECK_IN_OUTSIDE_STAY = "Chỉ check-in trong khoảng thời gian lưu trú đã xác nhận.";
    public static final String CHECK_IN_UNPAID = "Chưa xác minh thanh toán đủ hóa đơn ban đầu. Vui lòng liên hệ Thu ngân trước khi check-in.";
    public static final String ADMISSION_WRONG_STEP = "Hồ sơ đã thay đổi hoặc chưa đến bước này.";
    public static final String ADMISSION_CHANGED = "Dữ liệu hồ sơ đã thay đổi. Vui lòng mở lại hồ sơ.";

    // Admissions: notifications sent to the family
    public static final String NOTICE_DOCUMENTS_NEEDED = "Cần bổ sung giấy tờ";
    public static final String NOTICE_ADMISSION_APPROVED = "Yêu cầu lưu trú đã được duyệt";
    public static final String NOTICE_ADMISSION_REJECTED = "Yêu cầu lưu trú bị từ chối";
    public static final String NOTICE_CONTRACT_APPROVED = "Hợp đồng đã được duyệt";
    public static final String NOTICE_CONTRACT_APPROVED_BODY = "Vui lòng xem và xác nhận hợp đồng trong hồ sơ lưu trú.";
    public static final String NOTICE_ADMITTED = "Đã tiếp nhận người cao tuổi";
    public static final String NOTICE_ADMITTED_BODY = "Lịch khám ban đầu được hiển thị trong hồ sơ lưu trú.";
    public static final String NOTICE_ADMISSION_PREFIX = "Hồ sơ #";

    // Initial payment
    public static final String PAYMENT_UNAVAILABLE = "Hệ thống đối soát tạm thời không khả dụng.";
    public static final String INVOICE_TOTAL_ZERO = "Tổng khoản phải thu ban đầu phải lớn hơn 0.";
    public static final String PAYMENT_FORM_INVALID = "Nhập số tiền, phương thức, mã giao dịch hoặc số phiếu thu và xác nhận đã đối soát.";
    public static final String AMOUNT_INVALID = "Nhập số tiền nguyên theo VND, không dùng dấu phân cách.";
    public static final String INVOICE_EXISTS = "Hồ sơ đã có hóa đơn của tháng tiếp nhận.";
    public static final String INVOICE_MISSING = "Chưa có hóa đơn hợp lệ để đối soát.";
    public static final String PAYMENT_AMOUNT_OUT_OF_RANGE = "Số tiền xác minh phải lớn hơn 0 và không vượt số tiền còn thiếu.";
    public static final String PAYMENT_REFERENCE_TAKEN = "Mã giao dịch hoặc số phiếu thu này đã được ghi nhận.";
    public static final String PAYMENT_WRONG_STEP = "Hồ sơ chưa xác nhận hợp đồng hoặc đã check-in.";

    // Care planning: form input
    public static final String CARE_UNAVAILABLE = "Hệ thống chăm sóc và nhật ký cư dân tạm thời không khả dụng.";
    public static final String CARE_FIELD_INVALID = "Kiểm tra các trường bắt buộc và độ dài nội dung.";
    public static final String CARE_ID_INVALID = "Mã mục không hợp lệ.";
    public static final String TASK_TYPE_INVALID = "Loại công việc không hợp lệ.";
    public static final String TASK_TIME_INVALID = "Ngày giờ thực hiện không hợp lệ.";
    public static final String PLAN_DATES_PAST = "Ngày của kế hoạch không hợp lệ hoặc đã qua.";
    public static final String PLAN_DATES_INVALID = "Ngày của kế hoạch không hợp lệ.";

    // Care planning: business rules
    public static final String EXAM_TAKEN = "Lịch khám đã hoàn tất hoặc được bác sĩ khác phụ trách.";
    public static final String PLAN_OUTSIDE_STAY = "Thời gian kế hoạch phải nằm trong kỳ lưu trú đang hoạt động.";
    public static final String PLAN_NEEDS_RECOMMENDATION = "Cần khuyến nghị của bác sĩ trước khi lập kế hoạch.";
    public static final String PLAN_OVERLAPS = "Đã có kế hoạch chăm sóc trùng thời gian cho cư dân này.";
    public static final String PLAN_NO_FAMILY = "Chưa có tài khoản người thân đang hoạt động và đã xác minh.";
    public static final String PLAN_NOT_CONFIRMED = "Cần xác nhận kế hoạch trước khi phân công.";
    public static final String TASK_OUTSIDE_PLAN = "Thời điểm thực hiện phải nằm trong kế hoạch và chưa qua.";
    public static final String RESIDENT_NOT_STAYING = "Cư dân không có lịch lưu trú đang hoạt động vào ngày này.";
    public static final String EMPLOYEE_UNAVAILABLE = "Nhân viên không khả dụng hoặc không đúng chức vụ cho loại công việc.";
    public static final String EMPLOYEE_BUSY = "Nhân viên đã có công việc vào cùng thời điểm.";
    public static final String SHIFT_INVALID = "Ca làm việc không hợp lệ.";
    public static final String TASK_OUTSIDE_SHIFT = "Giờ thực hiện không nằm trong ca đã chọn.";
    public static final String SHIFT_CONFLICT = "Ca làm việc bị trùng hoặc khác khu vực đã phân công.";
    public static final String PLAN_WRONG_STEP = "Kế hoạch đã thay đổi hoặc chưa đến bước này.";
    public static final String TASK_REPORT_INVALID = "Chọn trạng thái và ghi nhận kết quả công việc phù hợp.";
    public static final String TASK_NOT_DUE = "Chưa đến giờ thực hiện công việc này.";
    public static final String TASK_ALREADY_REPORTED = "Báo cáo công việc đã được gửi hoặc công việc không còn chờ thực hiện.";
    public static final String TASK_START_INVALID = "Chỉ nhân viên được phân công mới có thể bắt đầu công việc đang chờ.";
    public static final String TASK_REPORT_REQUIRED = "Cần ghi kết quả nếu công việc đã hoàn thành.";
    public static final String TASK_REMINDER_UNAVAILABLE = "Công việc đã có báo cáo hoặc không còn chờ xử lý nên không thể gửi nhắc nhở.";
    public static final String TASK_CATEGORY_INVALID = "Chọn nhóm chăm sóc hợp lệ.";
    public static final String MEDICATION_NEEDS_NURSE = "Công việc sử dụng thuốc phải giao cho Điều dưỡng theo chỉ định của Bác sĩ.";
    public static final String DIARY_WRONG_STEP = "Nhật ký đã được xử lý hoặc chưa đến bước này.";
    public static final String DIARY_RETURN_NOTE_REQUIRED = "Nêu nội dung cần nhân viên bổ sung trước khi trả nhật ký.";
    public static final String DIARY_REVISION_NOT_UPDATED = "Cần chỉnh sửa nội dung nhật ký theo yêu cầu của Manager trước khi gửi lại.";
    public static final String DIARY_ENTRY_REQUIRED = "Cần ghi tình trạng ăn uống, sử dụng thuốc và tinh thần trước khi gửi nhật ký.";
    public static final String DIARY_FEEDBACK_REQUIRED = "Nhập góp ý cho nhật ký, tối đa 4000 ký tự.";
    public static final String DIARY_ALREADY_SUBMITTED = "Ngày này đã gửi hoặc công bố nhật ký, không thể thêm công việc mới.";
    public static final String DIARY_NO_MANAGER = "Chưa có tài khoản quản lý đang hoạt động để duyệt nhật ký.";

    // Care planning: notifications
    public static final String NOTICE_PLAN_FEEDBACK = "Kế hoạch chăm sóc cần phản hồi";
    public static final String NOTICE_PLAN_FEEDBACK_BODY = "Vui lòng xem kế hoạch chăm sóc #%d trong khu vực của bạn.";
    public static final String NOTICE_NEW_TASK = "Công việc chăm sóc mới";
    public static final String NOTICE_DIARY_REVIEW = "Nhật ký chăm sóc chờ duyệt";
    public static final String NOTICE_DIARY_RETURNED = "Nhật ký chăm sóc cần bổ sung";
    public static final String NOTICE_TASK_REMINDER = "Nhắc nhở: công việc chăm sóc quá hạn";
    public static final String NOTICE_DAILY_DIARY_REVIEW = "Nhật ký cư dân chờ quản lý kiểm tra";
    public static final String NOTICE_DIARY_PUBLISHED = "Nhật ký chăm sóc đã công bố";
    public static final String NOTICE_DAILY_DIARY_FEEDBACK = "Người thân đã góp ý nhật ký chăm sóc";
}
