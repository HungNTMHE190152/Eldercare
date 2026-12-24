package com.eldercare.constants;

/**
 * Every message shown to users. Change the wording here instead of inside
 * controllers or services.
 */
public final class Message {
    private Message() {
    }

    // Common
    public static final String INVALID_ACTION = "Không thực hiện được thao tác này. Vui lòng tải lại trang rồi thử lại.";
    public static final String FORBIDDEN_ACTION = "Bạn không có quyền thực hiện thao tác này.";
    public static final String INVALID_FORM_TOKEN = "Trang đã mở quá lâu. Vui lòng tải lại trang rồi thử lại.";

    // Sign in and registration
    public static final String LOGIN_CHECK_EMAIL_PASSWORD = "Hãy kiểm tra địa chỉ email và mật khẩu.";
    public static final String REGISTER_INVALID = "Kiểm tra thông tin và nhập hai mật khẩu giống nhau, tối thiểu %d ký tự, có ít nhất 1 chữ hoa và 1 ký tự đặc biệt.";
    public static final String REGISTER_ELDERLY_INVALID = "Kiểm tra họ tên, email, số CCCD 12 chữ số và nhập hai mật khẩu giống nhau, từ %d đến %d ký tự, có ít nhất 1 chữ hoa và 1 ký tự đặc biệt.";
    public static final String REGISTER_EMAIL_TAKEN = "Email này đã được sử dụng. Bạn có thể đăng nhập bằng email đó.";
    public static final String CCCD_ELDERLY_USER_TAKEN = "Số CCCD này đã được đăng ký cho một tài khoản cư dân khác.";
    public static final String LOGIN_FAILED = "Email hoặc mật khẩu chưa đúng, hoặc tài khoản đang bị khóa.";
    public static final String ACCOUNT_SYSTEM_UNAVAILABLE = "Tạm thời không thể kết nối hệ thống tài khoản. Vui lòng thử lại.";

    // Portal
    public static final String PORTAL_FORBIDDEN = "Bạn không có quyền truy cập khu vực này.";
    public static final String PORTAL_UNAVAILABLE = "Tạm thời không thể kiểm tra quyền truy cập.";

    // Account administration
    public static final String ADMIN_UNAVAILABLE = "Tạm thời không thể truy cập dữ liệu tài khoản.";
    public static final String ACCOUNT_FORM_INVALID = "Kiểm tra thông tin tài khoản và nhập hai mật khẩu giống nhau từ %d đến %d ký tự, có ít nhất 1 chữ hoa và 1 ký tự đặc biệt.";
    public static final String EMAIL_TAKEN = "Email này đã được sử dụng.";
    public static final String PHONE_TAKEN = "Số điện thoại này đã được sử dụng cho tài khoản khác.";
    public static final String CCCD_TAKEN = "Số CCCD này đã được sử dụng cho tài khoản khác.";
    public static final String ACCOUNT_CREATED_PREFIX = "Đã tạo tài khoản ";
    public static final String STAFF_UNAVAILABLE = "Tài khoản nhân viên không còn khả dụng.";
    public static final String POSITION_UPDATED = "Đã cập nhật chức vụ nhân viên.";
    public static final String STATUS_CHANGE_FAILED = "Không thể đổi trạng thái tài khoản này. Vui lòng tải lại danh sách.";
    public static final String ACCOUNT_UNLOCKED = "Đã mở khóa tài khoản.";
    public static final String ACCOUNT_LOCKED = "Đã khóa tài khoản.";
    public static final String INVALID_ACCOUNT = "Không tìm thấy tài khoản này. Vui lòng tải lại danh sách.";
    public static final String INVALID_POSITION = "Vui lòng chọn chức vụ nhân viên hợp lệ.";

    // Profile
    public static final String PROFILE_UNAVAILABLE = "Hồ sơ tạm thời không khả dụng.";
    public static final String PROFILE_INVALID = "Kiểm tra họ tên, email và số điện thoại.";
    public static final String NAME_INVALID = "Họ tên từ 2 đến 150 ký tự, chỉ gồm chữ cái, khoảng trắng và dấu . ' -";
    public static final String EMAIL_INVALID = "Email không đúng định dạng, ví dụ ten@gmail.com.";
    public static final String PHONE_INVALID = "Số điện thoại bắt đầu bằng 0, gồm 10 chữ số (di động) hoặc 11 chữ số (bàn).";
    public static final String PROFILE_CHANGED = "Tài khoản vừa thay đổi. Vui lòng tải lại hồ sơ.";
    public static final String PROFILE_UPDATED = "Đã cập nhật hồ sơ.";
    public static final String NEW_PASSWORD_INVALID = "Nhập mật khẩu hiện tại và dùng từ %d đến %d ký tự cho mật khẩu mới, có ít nhất 1 chữ hoa và 1 ký tự đặc biệt.";
    public static final String NEW_PASSWORD_MISMATCH = "Xác nhận mật khẩu mới chưa khớp.";
    public static final String NEW_PASSWORD_SAME = "Mật khẩu mới phải khác mật khẩu hiện tại.";
    public static final String CURRENT_PASSWORD_WRONG = "Mật khẩu hiện tại không đúng hoặc tài khoản vừa thay đổi.";
    public static final String PASSWORD_CHANGED = "Đã đổi mật khẩu. Dùng mật khẩu mới cho lần đăng nhập tiếp theo.";

    // Password reset
    public static final String RESET_EMAIL_INVALID = "Vui lòng nhập email hợp lệ.";
    public static final String RESET_NOT_CONFIGURED = "Dịch vụ gửi OTP chưa được cấu hình.";
    public static final String RESET_BUSY = "Hệ thống đang bận. Vui lòng thử lại sau.";
    public static final String RESET_FORM_INVALID = "Nhập OTP gồm %d số và hai mật khẩu mới giống nhau, từ %d đến %d ký tự, có ít nhất 1 chữ hoa và 1 ký tự đặc biệt.";
    public static final String RESET_CODE_REJECTED = "Mã OTP không đúng, đã hết hạn hoặc đã hết lượt thử.";
    public static final String RESET_UNAVAILABLE = "Đặt lại mật khẩu tạm thời không khả dụng.";

    // Admissions: form input
    public static final String ADMISSION_UNAVAILABLE = "Hệ thống hồ sơ tạm thời không khả dụng. Vui lòng thử lại.";
    public static final String ADMISSION_FIELD_INVALID = "Vui lòng điền đủ thông tin bắt buộc và kiểm tra độ dài nội dung.";
    public static final String ADMISSION_NOTE_REQUIRED = "Vui lòng ghi rõ lý do hoặc nội dung cần bổ sung (tối đa %d ký tự).";
    public static final String CONTRACT_TERMS_REQUIRED = "Vui lòng nhập nội dung hợp đồng (tối đa %d ký tự).";
    public static final String ADMISSION_YEAR_INVALID = "Ngày trong hồ sơ chưa đúng. Vui lòng kiểm tra lại năm.";
    public static final String ADMISSION_DATE_INVALID = "Vui lòng kiểm tra các trường ngày tháng.";
    public static final String ADMISSION_CHOICE_INVALID = "Vui lòng chọn một giá trị hợp lệ.";
    public static final String ADMISSION_TERM_INVALID = "Vui lòng chọn thời hạn lưu trú hợp lệ (1, 2, 3, 6 tháng hoặc 1 năm).";
    public static final String ADMISSION_DATES_INCONSISTENT = "Kiểm tra ngày sinh và ngày bắt đầu lưu trú (ngày bắt đầu phải từ hôm nay trở đi).";
    public static final String ELDERLY_AGE_INVALID = "Độ tuổi người cao tuổi phải từ %d đến %d tuổi.";
    public static final String ADMISSION_START_TOO_FAR = "Ngày bắt đầu lưu trú chỉ được đặt trước tối đa %d tháng kể từ hôm nay.";
    public static final String ELDERLY_NAME_INVALID = "Họ và tên người cao tuổi chỉ được chứa chữ cái và khoảng trắng (tối thiểu 2 ký tự).";
    public static final String ADDRESS_INVALID = "Địa chỉ hiện tại cần rõ ràng (tối thiểu 5 ký tự và có chữ cái).";
    public static final String RELATIONSHIP_INVALID = "Mối quan hệ với người cao tuổi phải có chữ cái (tối thiểu 2 ký tự).";
    public static final String CCCD_INVALID = "Số CCCD phải gồm đúng 12 chữ số.";
    public static final String CCCD_DUPLICATE_SAME = "Số CCCD của người cao tuổi và người thân không được trùng nhau.";
    public static final String CCCD_DUPLICATE_PAIR = "Số CCCD của hai người cao tuổi không được trùng nhau.";
    public static final String CCCD_ELDERLY_ACTIVE = "Số CCCD người cao tuổi này đang có hồ sơ lưu trú mở hoặc đang ở tại trung tâm.";
    public static final String ELDERLY_ACCOUNT_ACTIVE = "Tài khoản cư dân của bạn đang có hồ sơ lưu trú mở hoặc đang ở tại trung tâm.";
    public static final String COMPANION_INVALID = "Hồ sơ người thân ở chung phòng không hợp lệ hoặc không còn hoạt động.";
    public static final String COMPANION_ROOM_NEEDS_MULTI = "Để ở chung cùng 1 phòng cho 2 người, vui lòng chọn loại phòng từ 2 giường trở lên.";
    public static final String GENDER_REQUIRED = "Vui lòng chọn giới tính.";
    public static final String CONFIRMATION_REQUIRED = "Vui lòng đánh dấu xác nhận trước khi tiếp tục.";
    public static final String BUILDING_INVALID = "Tòa nhà cố định chỉ hỗ trợ Tòa A hoặc Tòa B.";
    public static final String FLOOR_INVALID = "Mỗi tòa cố định gồm Tầng 1, Tầng 2 hoặc Tầng 3.";
    public static final String PROOF_REQUIRED = "Vui lòng đính kèm giấy tờ xác minh quan hệ (tệp PDF hoặc ảnh).";
    public static final String PROOF_IDENTITY_REQUIRED = "Vui lòng đính kèm giấy tờ tùy thân (CCCD / Hộ chiếu, tệp PDF hoặc ảnh).";
    public static final String MEDICAL_REQUIRED = "Vui lòng đính kèm hồ sơ y tế / bệnh án (tệp PDF hoặc ảnh).";
    public static final String PDF_ONLY = "Chỉ nhận tệp PDF hoặc ảnh (JPG, PNG, WEBP) tối đa %d MB.";

    // Admissions: business rules
    public static final String ROOM_TYPE_INVALID = "Vui lòng chọn một loại phòng trong danh sách.";
    public static final String ROOM_PRICE_INVALID = "Đơn giá phòng phải là số nguyên VND lớn hơn 0.";
    public static final String FLOOR_INACTIVE = "Tầng đã ngừng hoạt động.";
    public static final String ROOM_CONFLICT = "Phòng đã tồn tại với loại phòng khác hoặc đang ngừng sử dụng.";
    public static final String ROOM_FULL = "Phòng đã đủ số giường theo loại phòng.";
    public static final String BED_EXISTS = "Tên/số giường đã tồn tại trong phòng.";
    public static final String BED_CODE_EXISTS = "Mã định danh giường này đã tồn tại trong hệ thống.";
    public static final String BED_CODE_INVALID = "Mã định danh giường chỉ gồm chữ cái, số, dấu gạch ngang (-), gạch dưới (_) hoặc chấm (.), tối đa 40 ký tự.";
    public static final String BED_IN_USE = "Giường đang có cư dân ở hoặc đang giữ chỗ, không thể giảm hoặc xóa.";
    public static final String BED_MAINT_BUSY = "Chỉ bật bảo trì được cho giường đang trống và chưa giữ chỗ.";
    public static final String BED_NOT_FOUND = "Không tìm thấy giường này hoặc giường đã bị gỡ bỏ.";
    public static final String ROOM_NOT_FOUND = "Không tìm thấy phòng này.";
    public static final String ROOM_IN_USE = "Phòng đang có cư dân ở hoặc giữ chỗ, không thể xóa/ngưng sử dụng phòng.";
    public static final String ROOM_NUMBER_TAKEN = "Số phòng này đã tồn tại trên cùng tầng.";
    public static final String ROOM_OCCUPIED_TYPE = "Phòng đang có cư dân ở hoặc giữ chỗ, chỉ được nâng cấp hoặc đổi loại phòng khi toàn bộ giường đang trống.";
    public static final String ROOM_DOWNGRADE_CAPACITY = "Số giường trong phòng (%d) đang vượt quá sức chứa (%d giường) của loại phòng mới. Hãy giảm số giường trước.";
    public static final String ROOM_BED_COUNT_INVALID = "Số giường mục tiêu phải từ %d đến %d theo sức chứa loại phòng đã chọn.";
    public static final String SERVICE_UNAVAILABLE = "Một dịch vụ đã chọn không còn khả dụng.";
    public static final String STAY_EXPIRED = "Đã quá thời gian lưu trú dự kiến của hồ sơ này.";
    public static final String BED_UNAVAILABLE = "Giường không còn khả dụng. Vui lòng chọn giường khác.";
    public static final String BED_GENDER_CONFLICT = "Không thể xếp phòng ghép khác giới với cư dân ngoài gia đình. Chỉ hỗ trợ ở chung khác giới cho người thân cùng gia đình.";
    public static final String TRANSFER_NOT_ELIGIBLE = "Chỉ gửi được yêu cầu đổi phòng khi cư dân đang lưu trú tại trung tâm và còn trong kỳ hợp đồng.";
    public static final String TRANSFER_ALREADY_OPEN = "Hồ sơ này đang có một yêu cầu đổi phòng chờ xử lý hoặc chờ thanh toán.";
    public static final String TRANSFER_PRICE_TOO_LOW = "Hiện chỉ hỗ trợ chuyển sang phòng có giá tháng bằng hoặc cao hơn giá trong hợp đồng.";
    public static final String TRANSFER_BED_SAME = "Giường mới phải khác giường cư dân đang sử dụng.";
    public static final String TRANSFER_BED_HELD = "Giường này đang được đề xuất hoặc giữ tạm cho một yêu cầu chuyển phòng khác. Vui lòng chọn giường khác.";
    public static final String TRANSFER_CANCEL_PAID = "Yêu cầu đổi phòng đã ghi nhận thanh toán, không thể hủy trực tiếp.";
    public static final String CHECK_IN_OUTSIDE_STAY = "Chỉ tiếp nhận vào ở trong khoảng thời gian lưu trú đã xác nhận.";
    public static final String CHECK_IN_UNPAID = "Chưa xác minh thanh toán đủ hóa đơn ban đầu. Vui lòng liên hệ Thu ngân trước khi tiếp nhận vào ở.";
    public static final String CANCEL_HAS_PAYMENT = "Hồ sơ đã có khoản thanh toán được xác minh, không thể tự hủy trực tiếp. Vui lòng liên hệ Quản lý và Thu ngân để xử lý.";
    public static final String CHECK_OUT_NOT_ACTIVE = "Cư dân đã xuất viện hoặc chưa có lượt lưu trú đang hoạt động.";
    public static final String ADMISSION_WRONG_STEP = "Hồ sơ đã thay đổi hoặc chưa đến bước này.";
    public static final String ADMISSION_CHANGED = "Dữ liệu hồ sơ đã thay đổi. Vui lòng mở lại hồ sơ.";

    // Admissions: notifications sent to the family
    public static final String NOTICE_DOCUMENTS_NEEDED = "Cần bổ sung giấy tờ";
    public static final String NOTICE_ADMISSION_APPROVED = "Yêu cầu lưu trú đã được duyệt";
    public static final String NOTICE_ADMISSION_REJECTED = "Yêu cầu lưu trú bị từ chối";
    public static final String NOTICE_BED_RESERVED = "Đã giữ phòng và giường";
    public static final String NOTICE_CONTRACT_APPROVED = "Hợp đồng đã được duyệt";
    public static final String NOTICE_CONTRACT_APPROVED_BODY = "Vui lòng xem và xác nhận hợp đồng trong hồ sơ lưu trú.";
    public static final String NOTICE_ADMITTED = "Đã tiếp nhận người cao tuổi";
    public static final String NOTICE_ADMITTED_BODY = "Trung tâm sẽ sắp xếp lịch khám sức khỏe ban đầu và thông báo khi có lịch.";
    public static final String NOTICE_ADMISSION_CANCELLED = "Hồ sơ lưu trú đã được hủy";
    public static final String NOTICE_BED_RELEASED = "Đã giải phóng giường do hết hạn giữ chỗ";
    public static final String NOTICE_CHECKED_OUT = "Đã hoàn tất xuất viện";
    public static final String NOTICE_TRANSFER_REQUESTED = "Yêu cầu đổi phòng mới";
    public static final String NOTICE_TRANSFER_UNDER_REVIEW = "Đề xuất đổi giường chờ Quản lý duyệt";
    public static final String NOTICE_TRANSFER_AWAITING_PAYMENT = "Đổi phòng chờ thanh toán chênh lệch";
    public static final String NOTICE_TRANSFER_APPROVED = "Yêu cầu đổi phòng đã hoàn tất";
    public static final String NOTICE_TRANSFER_REJECTED = "Yêu cầu đổi phòng không được duyệt";
    public static final String NOTICE_TRANSFER_CANCELLED = "Yêu cầu đổi phòng đã được hủy";
    public static final String NOTICE_ADMISSION_PREFIX = "Hồ sơ #";

    // Admissions: flash feedback after workflow transitions
    public static final String FLASH_ADMISSION_CREATED = "Đã gửi yêu cầu lưu trú. Nhân viên tiếp nhận sẽ kiểm tra và duyệt hồ sơ.";
    public static final String FLASH_ADMISSION_CREATED_DUAL = "Đã gửi hồ sơ lưu trú cho cả 2 người cao tuổi (#%d và #%d). Nhân viên tiếp nhận sẽ kiểm tra và duyệt hồ sơ.";
    public static final String FLASH_ADMISSION_SUPPLEMENTED = "Đã gửi bổ sung giấy tờ để nhân viên kiểm tra lại.";
    public static final String FLASH_ADMISSION_VERIFIED = "Đã duyệt tiếp nhận hồ sơ. Nhân viên có thể chọn và giữ giường ngay.";
    public static final String FLASH_ADMISSION_DOCS_REQUESTED = "Đã gửi yêu cầu bổ sung giấy tờ cho người thân.";
    public static final String FLASH_ADMISSION_APPROVED = "Đã duyệt yêu cầu lưu trú. Nhân viên tiếp nhận có thể chọn và giữ giường.";
    public static final String FLASH_ADMISSION_REJECTED = "Đã từ chối yêu cầu lưu trú và gửi thông báo cho người thân.";
    public static final String FLASH_BED_RESERVED = "Đã giữ giường. Tiếp tục chuẩn bị điều khoản hợp đồng.";
    public static final String FLASH_CONTRACT_DRAFTED = "Đã gửi dự thảo hợp đồng cho quản lý phê duyệt.";
    public static final String FLASH_CONTRACT_APPROVED = "Đã duyệt hợp đồng và gửi cho người thân xác nhận.";
    public static final String FLASH_CONTRACT_REVISED = "Đã chuyển hợp đồng lại cho nhân viên chỉnh sửa.";
    public static final String FLASH_CONTRACT_CONFIRMED = "Đã xác nhận hợp đồng lưu trú và phát hành hóa đơn ban đầu.";
    public static final String FLASH_CHECKED_IN = "Đã hoàn tất check-in cư dân. Vào Lịch khám → Khám ban đầu để đặt lịch và chọn bác sĩ.";
    public static final String FLASH_ADMISSION_CANCELLED = "Đã hủy hồ sơ lưu trú và giải phóng giường đang giữ (nếu có).";
    public static final String FLASH_BED_RELEASED = "Đã nhả giường về trạng thái còn trống và chuyển hồ sơ về bước chờ chọn phòng.";
    public static final String FLASH_CHECKED_OUT = "Đã hoàn tất xuất viện và trả giường về trạng thái còn trống.";
    public static final String FLASH_ROOM_PRICE_UPDATED = "Đã cập nhật đơn giá phòng.";
    public static final String FLASH_BED_ADDED = "Đã thêm giường mới với mã định danh riêng.";
    public static final String FLASH_ROOM_BEDS_ADDED = "Đã tạo phòng và khởi tạo %d giường với mã định danh riêng.";
    public static final String FLASH_BED_UPDATED = "Đã cập nhật tên giường và mã định danh.";
    public static final String FLASH_BED_REMOVED = "Đã giảm/xóa giường trống khỏi phòng.";
    public static final String FLASH_BED_MAINT_TOGGLED = "Đã cập nhật trạng thái bảo trì cho giường.";
    public static final String FLASH_ROOM_UPDATED = "Đã cập nhật thông tin, loại phòng và số giường.";
    public static final String FLASH_ROOM_REMOVED = "Đã ngưng sử dụng/xóa phòng khỏi sơ đồ.";
    public static final String FLASH_TRANSFER_REQUESTED = "Đã gửi yêu cầu đổi phòng. Nhân viên tiếp nhận sẽ đối chiếu bệnh án và đề xuất giường phù hợp.";
    public static final String FLASH_TRANSFER_UNDER_REVIEW = "Đã chọn giường đề xuất và gửi Quản lý xét duyệt.";
    public static final String FLASH_TRANSFER_AWAITING_PAYMENT = "Gia đình đã đồng ý. Vui lòng thanh toán đủ hóa đơn chênh lệch để hoàn tất chuyển phòng.";
    public static final String FLASH_TRANSFER_APPROVED = "Đã duyệt đổi phòng và chuyển giường cho cư dân thành công.";
    public static final String FLASH_TRANSFER_REJECTED = "Đã từ chối yêu cầu đổi phòng.";
    public static final String FLASH_TRANSFER_CANCELLED = "Đã hủy yêu cầu đổi phòng và trả giường giữ tạm (nếu có).";

    // Initial payment
    public static final String PAYMENT_UNAVAILABLE = "Hệ thống đối soát tạm thời không khả dụng.";
    public static final String INVOICE_TOTAL_ZERO = "Tổng khoản phải thu ban đầu phải lớn hơn 0.";
    public static final String PAYMENT_FORM_INVALID = "Nhập số tiền, phương thức, mã giao dịch hoặc số phiếu thu và xác nhận đã đối soát.";
    public static final String AMOUNT_INVALID = "Nhập số tiền nguyên theo VND, không dùng dấu phân cách.";
    public static final String INVOICE_EXISTS = "Hồ sơ đã có hóa đơn của tháng tiếp nhận.";
    public static final String INVOICE_MISSING = "Chưa có hóa đơn hợp lệ để đối soát.";
    public static final String PAYMENT_AMOUNT_OUT_OF_RANGE = "Số tiền xác minh phải lớn hơn 0 và không vượt số tiền còn thiếu.";
    public static final String PAYMENT_REFERENCE_TAKEN = "Mã giao dịch hoặc số phiếu thu này đã được ghi nhận.";
    public static final String PAYMENT_WRONG_STEP = "Hồ sơ chưa xác nhận hợp đồng hoặc không có hóa đơn chờ thanh toán hợp lệ.";

    // Care planning: form input
    public static final String CARE_UNAVAILABLE = "Hệ thống chăm sóc và nhật ký cư dân tạm thời không khả dụng.";
    public static final String CARE_FIELD_INVALID = "Kiểm tra các trường bắt buộc và độ dài nội dung.";
    public static final String CARE_FEEDBACK_REQUIRED = "Vui lòng nhập nội dung góp ý (tối đa %d ký tự).";
    public static final String MED_QUESTION_REQUIRED = "Vui lòng nhập câu hỏi cho bác sĩ (tối đa %d ký tự).";
    public static final String MED_ANSWER_REQUIRED = "Vui lòng nhập câu trả lời cho gia đình (tối đa %d ký tự).";
    public static final String CARE_ID_INVALID = "Không tìm thấy mục này. Vui lòng tải lại trang rồi thử lại.";
    public static final String TASK_TYPE_INVALID = "Vui lòng chọn loại công việc trong danh sách.";
    public static final String TASK_TIME_INVALID = "Vui lòng nhập đủ ngày và giờ thực hiện.";
    public static final String PLAN_DATES_PAST = "Ngày bắt đầu phải từ hôm nay trở đi và ngày kết thúc không được trước ngày bắt đầu.";
    public static final String PLAN_DATES_INVALID = "Vui lòng nhập đủ ngày bắt đầu và ngày kết thúc.";

    // Care planning: business rules
    public static final String EXAM_TAKEN = "Lịch khám đã hoàn tất, bị hủy hoặc không được giao cho bạn.";
    public static final String PLAN_OUTSIDE_STAY = "Thời gian kế hoạch phải nằm trong kỳ lưu trú đang hoạt động.";
    public static final String PLAN_NEEDS_RECOMMENDATION = "Cần khuyến nghị của bác sĩ trước khi lập kế hoạch.";
    public static final String PLAN_OVERLAPS = "Đã có kế hoạch chăm sóc trùng thời gian cho cư dân này.";
    public static final String PLAN_NO_FAMILY = "Chưa có tài khoản người thân đang hoạt động và đã xác minh.";
    public static final String PLAN_NOT_CONFIRMED = "Cần xác nhận kế hoạch trước khi phân công.";
    public static final String TASK_OUTSIDE_PLAN = "Thời điểm thực hiện phải nằm trong kế hoạch và chưa qua.";
    public static final String RESIDENT_NOT_STAYING = "Cư dân không có lịch lưu trú đang hoạt động vào ngày này.";
    public static final String EMPLOYEE_UNAVAILABLE = "Nhân viên không khả dụng hoặc không đúng chức vụ cho loại công việc.";
    public static final String EMPLOYEE_BUSY = "Nhân viên đã có công việc vào cùng thời điểm.";
    public static final String SHIFT_INVALID = "Vui lòng chọn ca làm việc trong danh sách.";
    public static final String TASK_OUTSIDE_SHIFT = "Giờ thực hiện không nằm trong ca đã chọn.";
    public static final String SHIFT_DAILY_LIMIT = "Nhân viên đã có ca trong ngày làm việc này. Tổng thời gian phân công không được vượt quá 8 giờ.";
    public static final String SHIFT_CONFLICT = "Ca làm việc bị trùng hoặc khác khu vực đã phân công.";
    public static final String PLAN_WRONG_STEP = "Kế hoạch đã thay đổi hoặc chưa đến bước này.";
    public static final String TASK_REPORT_INVALID = "Chọn trạng thái và ghi nhận kết quả công việc phù hợp.";
    public static final String TASK_NOT_DUE = "Chưa đến giờ thực hiện công việc này.";
    public static final String TASK_ALREADY_REPORTED = "Báo cáo công việc đã được gửi hoặc công việc không còn chờ thực hiện.";
    public static final String TASK_START_INVALID = "Chỉ nhân viên được phân công mới có thể bắt đầu công việc đang chờ.";
    public static final String TASK_REPORT_REQUIRED = "Hãy ghi tình hình thực tế, đặc biệt khi công việc chưa hoàn thành, cư dân từ chối hoặc cần chuyển sang ca sau.";
    public static final String TASK_ACTUAL_TIME_INVALID = "Thời gian thực hiện phải từ lúc dự kiến công việc đến hiện tại.";
    public static final String TASK_REMINDER_UNAVAILABLE = "Công việc đã có báo cáo hoặc không còn chờ xử lý nên không thể gửi nhắc nhở.";
    public static final String TASK_CATEGORY_INVALID = "Chọn nhóm chăm sóc hợp lệ.";
    public static final String MEDICATION_NEEDS_NURSE = "Công việc sử dụng thuốc phải giao cho Điều dưỡng theo chỉ định của Bác sĩ.";
    public static final String DIARY_WRONG_STEP = "Nhật ký đã được xử lý hoặc chưa đến bước này.";
    public static final String DIARY_RETURN_NOTE_REQUIRED = "Nêu nội dung cần nhân viên bổ sung trước khi trả nhật ký.";
    public static final String DIARY_REVISION_NOT_UPDATED = "Cần chỉnh sửa ít nhất một báo cáo công việc theo yêu cầu của Manager trước khi tạo lại nhật ký.";
    public static final String DIARY_ENTRY_REQUIRED = "Nhật ký được hệ thống tạo tự động từ kế hoạch và báo cáo công việc.";
    public static final String DIARY_FEEDBACK_REQUIRED = "Nhập góp ý cho nhật ký, tối đa 4000 ký tự.";
    public static final String DIARY_FEEDBACK_NOT_PENDING = "Không tìm thấy ý kiến đang chờ tiếp nhận của người thân.";
    public static final String DIARY_FEEDBACK_NOT_PUBLISHED = "Nhật ký chưa được công bố hoặc đã thay đổi; không thể gửi góp ý.";
    public static final String DIARY_TASKS_PENDING = "Cần có báo cáo cho tất cả hoạt động trong ngày trước khi gửi nhật ký cho Manager.";
    public static final String DIARY_DAY_ALREADY_SUBMITTED = "Nhật ký ngày này đã gửi Manager; không thể bổ sung hoặc đổi lịch công việc.";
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
    // Health examinations
    public static final String EXAM_RESIDENT_INVALID = "Người cao tuổi không còn lưu trú tại trung tâm.";
    public static final String EXAM_TIME_INVALID = "Vui lòng nhập đủ ngày và giờ khám.";
    public static final String EXAM_TIME_PAST = "Ngày giờ khám không được ở quá khứ.";
    public static final String EXAM_RESIDENT_REQUIRED = "Vui lòng chọn người cao tuổi.";
    public static final String EXAM_DOCTOR_REQUIRED = "Vui lòng chọn bác sĩ khám.";
    public static final String EXAM_SLOT_INVALID = "Giờ khám phải chọn theo ca %d phút trong danh sách, ví dụ 07:00 hoặc 07:30.";
    public static final String EXAM_OUTSIDE_HOURS = "Giờ khám phải trong giờ làm việc từ %s đến %s.";
    public static final String EXAM_LUNCH_BREAK = "Ca khám không được rơi vào giờ nghỉ trưa từ %s đến %s.";
    public static final String EXAM_AFTER_STAY = "Ngày khám không được sau ngày kết thúc lưu trú dự kiến.";
    public static final String EXAM_INITIAL_LATE = "Lịch khám ban đầu phải trong vòng %d ngày sau ngày tiếp nhận vào ở.";
    public static final String EXAM_ALREADY_SCHEDULED = "Người cao tuổi đã có lịch khám đang chờ.";
    public static final String EXAM_DOCTOR_INVALID = "Bác sĩ không tồn tại hoặc không còn hoạt động.";
    public static final String EXAM_DOCTOR_BUSY = "Bác sĩ đã có lịch khám khác trong vòng %d phút quanh giờ hẹn.";
    public static final String EXAM_NOT_SCHEDULED = "Chỉ sửa hoặc hủy được lịch khám đang chờ.";
    public static final String EXAM_ACTION_INVALID = "Không thực hiện được thao tác này. Vui lòng tải lại trang rồi thử lại.";
    public static final String NOTICE_EXAM_NEEDED = "Cần tạo lịch khám ban đầu";
    public static final String NOTICE_EXAM_NEEDED_BODY = "%s vừa được tiếp nhận vào ở. Vui lòng tạo lịch khám sức khỏe ban đầu.";
    public static final String NOTICE_EXAM_DUE = "Sắp đến hạn khám sức khỏe";
    public static final String NOTICE_EXAM_DUE_BODY = "%s đến hạn khám ngày %s nhưng chưa có lịch.";
    public static final String NOTICE_EXAM_NEW = "Lịch khám sức khỏe mới";
    public static final String NOTICE_EXAM_URGENT = "KHẨN: cần bác sĩ khám ngay";
    public static final String NOTICE_EXAM_URGENT_BODY = "%s cần khám ngay. Người gọi: %s. Lý do: %s";
    public static final String NOTICE_EXAM_URGENT_EXAMINING = ". Lưu ý: bác sĩ đang khám cho người cao tuổi %s (bắt đầu lúc %s), có thể đến chậm.";
    public static final String NOTICE_EXAM_URGENT_CALLED = ". Lưu ý: bác sĩ đang có ca khám gấp khác cho người cao tuổi %s, có thể đến chậm.";
    public static final String NOTICE_EXAM_URGENT_BOOKED = ". Lưu ý: bác sĩ có lịch khám người cao tuổi %s lúc %s, có thể đến chậm.";
    public static final String EXAM_STARTED = "Lịch khám đã bắt đầu nên không sửa hoặc hủy được.";
    public static final String EXAM_NOT_STARTED = "Hãy bấm Bắt đầu khám trước khi ghi kết quả.";
    public static final String EXAM_PLAN_CHOICE = "Hãy chọn giữ nguyên hoặc điều chỉnh kế hoạch chăm sóc.";
    public static final String EXAM_TEXT_REQUIRED = "Vui lòng ghi %s (tối đa %d ký tự).";
    public static final String EXAM_TEXT_TOO_LONG = "Mục %s tối đa %d ký tự.";
    public static final String EXAM_RECOMMENDATION_REQUIRED = "Hãy ghi khuyến nghị chăm sóc.";
    public static final String EXAM_MED_REVIEW = "Hãy chọn Tiếp tục hoặc Ngưng cho từng thuốc đang dùng.";
    public static final String EXAM_PLAN_KEPT = "Giữ nguyên kế hoạch chăm sóc hiện tại.";
    public static final String EXAM_TOO_EARLY = "Chưa đến giờ khám. Chỉ bắt đầu khám được từ %s.";
    public static final String EXAM_URGENT_PENDING = "Người cao tuổi đã có một lượt khám gấp đang chờ bác sĩ.";
    public static final String EXAM_FOLLOW_UP_PENDING = "Người cao tuổi đã có lịch khám ban đầu đang chờ; lịch này do quản lý đặt và đổi.";
    public static final String EXAM_NEXT_REQUIRED = "Hãy hẹn lịch tái khám tiếp theo trước khi hoàn tất khám.";
    public static final String EXAM_REASON_REQUIRED = "Vui lòng ghi lý do (tối đa %d ký tự).";
    public static final String NOTICE_EXAM_CHANGED = "Lịch khám sức khỏe thay đổi";
    public static final String NOTICE_EXAM_CANCELLED = "Lịch khám sức khỏe bị hủy";
    public static final String NOTICE_EXAM_BODY = "%s · %s · %s.";
    public static final String NOTICE_EXAM_MISSED = "Lịch khám bị bỏ lỡ";
    public static final String NOTICE_RECOMMENDATION = "Khuyến nghị chăm sóc mới";
    public static final String NOTICE_RECOMMENDATION_BODY = "%s đã có kết quả khám và khuyến nghị của %s.";
    public static final String NOTICE_EXAM_RESULT = "Kết quả khám sức khỏe";
    public static final String NOTICE_EXAM_RESULT_BODY = "%s đã được %s khám. Chẩn đoán: %s. Khuyến nghị chăm sóc: %s";
    public static final String NOTICE_EXAM_RESULT_FOLLOW_UP = "\nBác sĩ hẹn tái khám lúc %s. Lý do: %s";
    public static final String NOTICE_EXAM_RESULT_MEDS = "\nĐơn thuốc, gia đình vui lòng mua và gửi điều dưỡng (chi tiết tại mục Thuốc):\n- %s";
    public static final String NOTICE_EXAM_RESULT_STOPPED = "\nBác sĩ đã ngừng thuốc: %s. Gia đình không cần mua thêm thuốc này.";
    public static final String NOTICE_MED_STOPPED = "Bác sĩ đã ngừng thuốc";
    public static final String NOTICE_MED_STOPPED_BODY = "Thuốc %s của %s đã ngừng. Các lượt dùng còn lại đã được hủy, không cho cư dân dùng tiếp.";

    // Medication
    public static final String MED_ROW_INVALID = "Dòng thuốc %d: hãy nhập đủ tên thuốc, liều mỗi lần là số lớn hơn 0, giờ uống dạng HH:mm và ngày bắt đầu, kết thúc.";
    public static final String MED_FIELD_INVALID = "Thuốc %s: vui lòng chọn đường dùng và đơn vị trong danh sách.";
    public static final String MED_TIMES_INVALID = "Thuốc %s: cần từ 1 đến %d giờ uống trong ngày.";
    public static final String MED_DATES_INVALID = "Thuốc %s: ngày bắt đầu không được ở quá khứ và ngày kết thúc không được trước ngày bắt đầu.";
    public static final String MED_AFTER_STAY = "Thuốc %s: ngày kết thúc không được sau ngày kết thúc lưu trú (%s).";
    public static final String MED_TOO_LONG = "Thuốc %s: đơn ngoại trú kê tối đa %d ngày (Thông tư 26/2025/TT-BYT).";
    public static final String MED_ALLERGY_ITEM = "%s trùng với dị ứng \"%s\"";
    public static final String MED_ALLERGY_WARNING = "Cảnh báo dị ứng: %s. Hãy đổi thuốc, hoặc đánh dấu ô xác nhận đã xem cảnh báo nếu vẫn kê.";
    public static final String MED_STOP_INVALID = "Không thể ngưng đơn thuốc này.";
    public static final String MED_NOT_WAITING = "Đơn thuốc đã kết thúc, hoặc câu hỏi trước vẫn đang chờ bác sĩ trả lời.";
    public static final String MED_NO_QUESTION = "Đơn thuốc này không có câu hỏi nào đang chờ trả lời.";
    public static final String MED_NOT_RECEIVABLE = "Đơn thuốc này không còn chờ nhận thuốc.";
    public static final String MED_EXPIRED = "Đơn thuốc đã hết hạn (đã qua ngày kết thúc hoặc qua hết giờ uống), không thể nhận thuốc.";
    public static final String MED_NO_FUTURE_DOSES = "Tất cả giờ uống còn lại của đơn thuốc này đã qua, không thể tạo lịch uống mới. Hãy từ chối hoặc liên hệ bác sĩ kê đơn mới.";
    public static final String MED_SUPPLIER_INVALID = "Người giao thuốc phải là người thân đã xác minh của cư dân.";
    public static final String MED_CHECKS_REQUIRED = "Chỉ nhận thuốc khi đã kiểm tra đủ: đúng tên, đúng hàm lượng, đủ cho cả đợt, bao bì nguyên vẹn và còn hạn. Nếu không đạt, hãy từ chối và ghi lý do.";
    public static final String MED_REASON_REQUIRED = "Hãy ghi lý do.";
    public static final String MED_DOSE_DONE = "Lượt dùng thuốc này đã được ghi nhận.";
    public static final String MED_DOSE_TOO_EARLY = "Chỉ ghi nhận lượt dùng thuốc trong vòng %d phút trước giờ uống.";
    public static final String MED_UNAVAILABLE = "Tạm thời không thể tải dữ liệu thuốc. Vui lòng thử lại.";
    public static final String NOTICE_DOSE_DUE = "Nhắc cho uống thuốc";
    public static final String NOTICE_DOSE_DUE_BODY = "Đến giờ uống thuốc %s: %s%s, %s%s, %s %s. Hãy cho uống và ghi lại tại mục Thuốc.";
    public static final String NOTICE_MED_NEW = "Đơn thuốc mới chờ nhận thuốc";
    public static final String NOTICE_MED_NEW_BODY = "Bác sĩ vừa kê đơn cho %s: %s. Gia đình sẽ mua và mang thuốc đến, vui lòng kiểm tra kỹ khi nhận.";
    public static final String NOTICE_MED_QUESTION = "Gia đình hỏi về đơn thuốc";
    public static final String NOTICE_MED_QUESTION_BODY = "%s hỏi về đơn thuốc của %s: \"%s\"";
    public static final String NOTICE_MED_ANSWER = "Bác sĩ đã trả lời về đơn thuốc";
    public static final String NOTICE_MED_ANSWER_BODY = "%s trả lời về đơn thuốc của %s: \"%s\"";
    public static final String NOTICE_MED_REJECTED = "Thuốc gửi vào chưa đạt yêu cầu";
    public static final String NOTICE_MED_REJECTED_BODY = "Điều dưỡng chưa nhận thuốc %s của %s. Lý do: \"%s\" Vui lòng bổ sung hoặc thay thế.";
    public static final String NOTICE_MED_RECEIVED = "Điều dưỡng đã nhận thuốc";
    public static final String NOTICE_MED_RECEIVED_BODY = "%s đã nhận thuốc %s của %s do %s giao. Thuốc sẽ được cho uống theo lịch của đơn.";
    public static final String NOTICE_MED_REFUSED = "Cư dân từ chối dùng thuốc nhiều lần";
    public static final String NOTICE_MED_REFUSED_BODY = "%s đã từ chối %d lượt liên tiếp thuốc %s. Lý do gần nhất: \"%s\"";
    public static final String NOTICE_MED_MISSED = "Cư dân bỏ lỡ thuốc nhiều lần";
    public static final String NOTICE_MED_MISSED_BODY = "%s đã bỏ lỡ %d lượt liên tiếp thuốc %s. Ghi chú gần nhất: \"%s\"";
    public static final String NOTICE_MED_NOT_TAKEN = "Cư dân không dùng thuốc nhiều lượt liên tiếp";
    public static final String NOTICE_MED_NOT_TAKEN_BODY = "%s đã không dùng thuốc %d lượt liên tiếp (từ chối/bỏ lỡ) thuốc %s. Ghi chú gần nhất: \"%s\"";
    public static final String MED_AUTO_MISSED_NOTE = "Tự động chuyển Bỏ lỡ sau 2 giờ quá hạn";
    // Health measurements
    public static final String HEALTH_FILE_TYPE = "Chỉ nhận tệp Excel (.xlsx) hoặc CSV theo mẫu.";
    public static final String HEALTH_FILE_SIZE = "Tệp chưa có dữ liệu hoặc lớn hơn %d MB.";
    public static final String HEALTH_FILE_UNREADABLE = "Không đọc được tệp. Hãy tải tệp mẫu, nhập lại chỉ số rồi tải lên.";
    public static final String HEALTH_FILE_HEADER = "Tệp không đúng mẫu: dòng đầu phải là tiêu đề, bắt đầu bằng cột \"Mã cư dân\" và có đủ 9 cột.";
    public static final String HEALTH_FILE_EMPTY = "Tệp chưa có chỉ số nào.";
    public static final String HEALTH_FILE_ROWS = "Tệp có quá %d dòng chỉ số. Hãy chia thành nhiều tệp.";
    public static final String HEALTH_FILE_ERRORS = "Chưa lưu chỉ số nào vì có %d lỗi. Hãy sửa tệp rồi tải lên lại.";
    public static final String HEALTH_ROW = "Dòng %d, ";
    public static final String HEALTH_BAD_RESIDENT = "cột Mã cư dân: \"%s\" không phải mã hợp lệ";
    public static final String HEALTH_NOT_STAYING = "cột Mã cư dân: mã %d không thuộc cư dân đang lưu trú";
    public static final String HEALTH_NAME_MISMATCH = "cột Họ tên: \"%s\" không khớp với cư dân mã %d (%s)";
    public static final String HEALTH_BAD_TIME = "cột Thời điểm đo: \"%s\" chưa đúng dạng ngày/tháng/năm giờ:phút (ví dụ 09/12/2026 08:30)";
    public static final String HEALTH_FUTURE_TIME = "cột Thời điểm đo: %s ở tương lai";
    public static final String HEALTH_OLD_TIME = "cột Thời điểm đo: %s đã cũ hơn %d giờ";
    public static final String HEALTH_NOT_NUMBER = "cột %s: \"%s\" không phải số";
    public static final String HEALTH_TOO_LOW = "cột %s: %s thấp hơn %d";
    public static final String HEALTH_TOO_HIGH = "cột %s: %s vượt quá %d";
    public static final String HEALTH_TOO_PRECISE = "cột %s: %s chỉ được có tối đa 1 chữ số thập phân";
    public static final String HEALTH_NO_VALUE = "chưa có chỉ số nào được nhập";
    public static final String HEALTH_PRESSURE_PAIR = "cột Huyết áp: nhập đủ cả tâm thu và tâm trương, hoặc để trống cả hai";
    public static final String HEALTH_PRESSURE_ORDER = "cột Huyết áp: tâm thu phải lớn hơn tâm trương";
    public static final String HEALTH_DUPLICATE_FILE = "lần đo của %s lúc %s bị lặp trong tệp";
    public static final String HEALTH_DUPLICATE_SAVED = "lần đo của %s lúc %s đã được lưu trước đó";
    public static final String HEALTH_UNAVAILABLE = "Tạm thời không thể lưu chỉ số sức khỏe. Vui lòng thử lại.";
    public static final String NOTICE_HEALTH_ALERT = "Chỉ số sức khỏe vượt ngưỡng cảnh báo";
    public static final String NOTICE_HEALTH_ALERT_BODY = "%s có chỉ số vượt ngưỡng cảnh báo do %s ghi nhận:\n- %s\nVui lòng xem xét xử trí, không chờ đến giờ khám.";

    public static final String NOTICE_EXAM_MISSED_BODY = "%s không được khám theo lịch %s. Cần tạo lịch khám bù.";
}
