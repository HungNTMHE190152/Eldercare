# ElderCare

Ứng dụng JSP/Servlet dùng Java 21, Maven, Tomcat 10.1 và SQL Server. Ứng dụng hỗ trợ tài khoản theo vai trò và quy trình tiếp nhận cư dân do người thân chủ động đăng ký.

## Chạy trong VS Code trên Windows

1. Mở thư mục `ElderCare` và cài **Extension Pack for Java**. Dùng JDK 21 x64.
2. Mở **Run and Debug** (`Ctrl+Shift+D`), chọn **ElderCare (Tomcat + Chrome)** rồi nhấn **F5**. VS Code chờ Tomcat khởi động và tự mở Chrome. Để dừng máy chủ, chọn **Tasks: Terminate Task** rồi chọn **ElderCare: Start Tomcat**.

Nếu muốn chạy từ terminal PowerShell, dùng lệnh sau.

```powershell
powershell.exe -NoProfile -ExecutionPolicy RemoteSigned -File .\scripts\run-local.ps1
```

Mở [trang chủ ElderCare](http://localhost:8080/eldercare/). Dùng `Ctrl+C` trong terminal để dừng khi chạy bằng lệnh.

Script tìm Maven theo thứ tự `PATH`, `-MavenHome`, biến `MAVEN_HOME`, thư mục `%USERPROFILE%\.m2\tools\apache-maven-*`, rồi Maven đi kèm NetBeans 25/17. Tomcat chạy theo tài khoản Windows hiện tại và chỉ nghe trên `127.0.0.1`. Script dùng bản Tomcat cài tại `C:\Program Files\Apache Software Foundation\Tomcat 10.1` và ghi cấu hình chạy trong `target`. Truyền `-TomcatHome <đường-dẫn>` hoặc `-Port 8081` khi cần. Lần đầu dùng Windows Authentication, script tải DLL JDBC x64 vào `target/jdbc-auth` và xác minh SHA-256. Dùng `-SkipBuild` để chạy lại WAR đã đóng gói.

## Cấu hình SQL Server

Mặc định ứng dụng kết nối bằng Windows Authentication tới SQL Server tại `127.0.0.1:1433`, database `ElderCareDB_V3_Simple`. Tài khoản Windows đang chạy Tomcat cần quyền đọc và ghi trên database. Có thể đặt các biến trong file `.env` (sao chép `.env.example`) hoặc trong môi trường tiến trình. Nếu SQL Server dùng cổng khác, sửa `ELDERCARE_DB_PORT`. Nếu dùng named instance qua SQL Server Browser, bỏ `ELDERCARE_DB_PORT` và đặt `ELDERCARE_DB_INSTANCE`. Với SQL Server Authentication, đặt cả `ELDERCARE_DB_USER` và `ELDERCARE_DB_PASSWORD`. Nếu triển khai trên một instance mới, chạy `ElderCareDB_V3_Simple_29Tables.sql` một lần để tạo database và nạp danh mục.

Để cả nhóm dùng cùng một bộ dữ liệu, chạy `scripts/team-reset.sql`. Script xóa toàn bộ dữ liệu hiện có rồi nạp lại danh mục, 12 tài khoản demo `@eldercare.demo` và một cư dân đang lưu trú. Mật khẩu demo ghi ở đầu script. Sao lưu database trước nếu cần giữ dữ liệu cũ.

```powershell
sqlcmd -S 'tcp:127.0.0.1,1433' -E -C -b -f 65001 -d ElderCareDB_V3_Simple -i scripts/team-reset.sql
```

| Biến môi trường | Giá trị hoặc cách dùng |
| --- | --- |
| `ELDERCARE_DB_HOST` | Mặc định `127.0.0.1` |
| `ELDERCARE_DB_NAME` | `ElderCareDB_V3_Simple` |
| `ELDERCARE_DB_PORT` | Mặc định `1433`; nếu dùng cổng cụ thể, ứng dụng không phân giải named instance |
| `ELDERCARE_DB_INSTANCE` | Tùy chọn khi dùng named instance; chỉ có hiệu lực nếu không đặt `ELDERCARE_DB_PORT` |
| `ELDERCARE_DB_USER`, `ELDERCARE_DB_PASSWORD` | Đặt cả hai trong môi trường của tiến trình Tomcat để dùng SQL Server Authentication |
| `ELDERCARE_DB_TRUST_CERT` | Script cục bộ đặt `true` để dùng chứng chỉ tự ký. Khi triển khai với chứng chỉ tin cậy và tên máy chủ phù hợp, dùng `false`. |
| `ELDERCARE_ADMISSION_FILES` | Thư mục lưu PDF riêng, bên ngoài webroot. Script cục bộ dùng `data/admission`. |

Khi triển khai WAR thủ công, cấu hình các biến trên trong môi trường của Tomcat. Nếu dùng Windows Authentication, thêm thư mục chứa DLL `mssql-jdbc_auth-12.10.2.x64.dll` vào `PATH` của tiến trình Java và cấp quyền SQL cho tài khoản chạy Tomcat.

## Cấu trúc mã nguồn

Yêu cầu đi theo thứ tự `controller → service → repository → SQL Server`.

- `controller` chứa Servlet và filter. Controller đọc form, kiểm tra định dạng bằng `utils/Validation`, gọi **một** hàm service rồi hiển thị kết quả qua `view/View`.
- `service` chứa quy tắc nghiệp vụ: vai trò nào được làm gì, chuyển trạng thái, tính tiền, kiểm tra giường và ca làm. Service mở kết nối hoặc transaction (`Jdbc.transaction`) và truyền `Connection` xuống repository.
- `repository` chỉ chứa câu SQL. Mỗi hàm nhận `Connection` từ service, không chứa quy tắc nghiệp vụ.
- `model` chứa tài khoản và vai trò. `dto` chứa dữ liệu truyền giữa các lớp.
- `view` chứa `View` với các hàm `display`, `displayError` và `redirect`. Các trang JSP nằm trong `src/main/webapp/WEB-INF/view`.
- `constants` chứa `Message` (mọi thông báo hiển thị cho người dùng), `Constants` (giới hạn nhập liệu, lựa chọn hợp lệ, nhãn trạng thái), khóa phiên và múi giờ trung tâm.
- `utils` chứa `Validation`, tiện ích JDBC, mật khẩu, gửi thư và lưu giấy tờ. `main` chứa công cụ chạy từ terminal và phần khởi tạo ứng dụng.

## Tài khoản và phân quyền

- Sau đăng nhập, thanh điều hướng hiển thị các chức năng theo quyền của tài khoản.
- **Hồ sơ của tôi** cho phép cập nhật họ tên, email, số điện thoại hoặc đổi mật khẩu. Đổi email yêu cầu mật khẩu hiện tại.
- Ở trang đăng nhập, **Quên mật khẩu?** gửi OTP gồm 6 số. Mã dùng một lần, hết hạn sau 10 phút, tối đa 5 lần thử sai. Nhập mã và mật khẩu mới trong trình duyệt đã yêu cầu. Sau khi đặt lại, phiên đăng nhập dùng mật khẩu cũ hết hiệu lực khi truy cập lại khu vực tài khoản.

### Gửi OTP đặt lại mật khẩu

Nạp migration vào database của dự án một lần. Lệnh dưới dùng Windows Authentication cho máy hiện tại.

```powershell
sqlcmd -S 'tcp:127.0.0.1,1433' -E -C -b -d ElderCareDB_V3_Simple -i scripts/password-reset.sql
```

Với Gmail trên Windows, cấu hình từ terminal riêng rồi khởi động lại ElderCare.

```powershell
powershell.exe -NoProfile -ExecutionPolicy RemoteSigned -File .\scripts\configure-gmail.ps1 -Restart
```

Nhập địa chỉ Google và mật khẩu ứng dụng. Script bảo vệ mật khẩu bằng Windows DPAPI của tài khoản đang chạy và lưu cấu hình trong `data/local-smtp.xml` đã được Git bỏ qua. Script khởi động dùng cùng tài khoản Windows để đọc cấu hình và kết nối Gmail SMTP.

Khi chưa cấu hình SMTP, script khởi động cục bộ ghi OTP kiểm thử vào tệp mới nhất trong `target/reset-outbox-8080`. Thư mục này nằm ngoài ứng dụng web.

Khi triển khai Tomcat riêng, đặt `ELDERCARE_SMTP_HOST`, `ELDERCARE_SMTP_FROM`, `ELDERCARE_SMTP_USER`, `ELDERCARE_SMTP_PASSWORD` và tùy chọn `ELDERCARE_SMTP_PORT` trong môi trường Tomcat. Mặc định dùng cổng 587 với STARTTLS. Cổng 465 dùng TLS ngay khi kết nối. Khởi động lại Tomcat sau khi thay đổi biến môi trường.

### Đăng ký và vai trò
- Khách truy cập xem giới thiệu, dịch vụ và đội ngũ trên trang chủ. **Cơ sở vật chất** (`/facilities`) và **Phòng và giá** (`/prices`) mở trang riêng. Danh mục lấy từ SQL Server.
- `/register` tạo tài khoản **Family**. Email là duy nhất. Mật khẩu dùng PBKDF2-HMAC-SHA256 với salt riêng cho mỗi tài khoản.
- `/login` kiểm tra mật khẩu và trạng thái `ACTIVE`, rồi đưa người dùng tới `/portal/<vai-trò>`. `PortalServlet` đọc lại tài khoản và vai trò trước mỗi lần mở khu vực riêng. Tài khoản bị khóa mất quyền truy cập và truy cập trái vai trò trả về HTTP 403.
- Các vai trò theo bảng `Roles` gồm `Administrator`, `Manager`, `Staff`, `Family`, `Doctor` và `Elderly`. Trang đăng ký dùng chung chỉ cấp `Family`. Những tài khoản được cấp nội bộ cần có `RoleID` hợp lệ và `PasswordHash` cùng định dạng với lớp `Passwords`.

## Luồng đăng ký lưu trú

1. **Người thân** vào **Hồ sơ lưu trú → Tạo yêu cầu lưu trú**. Điền thông tin người cao tuổi, quan hệ, thời gian dự kiến, loại phòng, dịch vụ và đính kèm giấy tờ xác minh PDF. Mỗi PDF tối đa 5 MB. Hồ sơ y tế PDF là tùy chọn.
2. **Nhân viên** xác minh hồ sơ hoặc ghi lý do yêu cầu người thân bổ sung. Khi xác minh xong, hồ sơ xuất hiện trong danh sách của quản lý.
3. **Quản lý** xét duyệt hoặc từ chối. Người thân xem kết quả và thông báo trong **Hồ sơ lưu trú**.
4. **Nhân viên** chọn và giữ giường còn trống đã thống nhất với gia đình, sau đó nhập điều khoản hợp đồng. Phí phòng và phí dịch vụ được lưu khi lập hợp đồng.
5. **Quản lý** duyệt hoặc trả lại hợp đồng để chỉnh sửa. **Người thân** mở hợp đồng đã duyệt và xác nhận trong hồ sơ.
6. **Thu ngân** vào **Đối soát tiền trước check-in**, lập hóa đơn ban đầu theo số tiền đã thỏa thuận hoặc dùng hóa đơn tháng tiếp nhận đã có. Sau khi đối chiếu chuyển khoản hoặc tiền mặt, Thu ngân ghi nhận số tiền thực nhận và mã giao dịch/số phiếu thu. Có thể ghi nhận nhiều đợt.
   - Với **SePay**, Người thân có thể mở mục **Thanh toán online qua SePay** ngay trong chi tiết hồ sơ (`/admissions/<id>/sepay`) để thanh toán qua **Cổng thanh toán SePay** (`SEPAY_MERCHANT_ID` / `SEPAY_SECRET_KEY`) hoặc quét mã VietQR; IPN/Webhook tại `POST /webhooks/sepay` hoặc bước callback/kiểm tra đơn tự động ghi nhận giao dịch vào `dbo.Payments`, cập nhật trạng thái hóa đơn và gửi thông báo cho người thân.
7. **Nhân viên Tiếp nhận** xem số phải thu, đã xác minh và còn thiếu trong hồ sơ. Máy chủ chỉ cho check-in trong thời gian lưu trú đã xác nhận và khi số tiền của các giao dịch thành công, đã xác minh đủ khoản ban đầu. Hệ thống kích hoạt hồ sơ cư dân, đánh dấu giường đang sử dụng và thông báo Quản lý tạo lịch khám ban đầu.
### Cấu hình thanh toán SePay

Nạp script gộp cho luồng Tiếp nhận (CCCD, ở chung phòng, 9 loại phòng, 8 dịch vụ, cột SePay trên `dbo.Payments` — giữ nguyên 29 bảng gốc):

```powershell
sqlcmd -S '.\SQLEXPRESS' -E -C -b -f 65001 -d ElderCareDB_V3_Simple -i scripts/admission-setup.sql
```

Điền thông tin vào file `.env` (tự nạp khi chạy `scripts/run-local.ps1`):

| Biến môi trường | Giá trị hoặc cách dùng |
| --- | --- |
| `SEPAY_ENV` | `sandbox` hoặc `production` cho Cổng thanh toán SePay |
| `SEPAY_MERCHANT_ID` | Mã merchant (ví dụ `SP-TEST-...`) lấy từ Cổng thanh toán SePay |
| `SEPAY_SECRET_KEY` | Khóa bí mật (ví dụ `spsk_test_...`) dùng ký form checkout và xác thực IPN `X-Secret-Key` |
| `FRONTEND_URL` | URL gốc ứng dụng để SePay chuyển hướng sau thanh toán (ví dụ `http://localhost:8080/eldercare`, để trống sẽ tự lấy theo request) |
| `SEPAY_PREFIX` | Tiền tố mã thanh toán (mặc định `EC`, tạo mã dạng `EC000042` theo `InvoiceID`) |
| `SEPAY_BANK`, `SEPAY_ACCOUNT`, `SEPAY_WEBHOOK_API_KEY`, `SEPAY_API_TOKEN` | Tùy chọn nếu dùng thêm chế độ VietQR chuyển khoản ngân hàng trực tiếp |
| `GEMINI_API_KEY` | Tùy chọn: khóa Gemini Vision để đọc tự động PDF scan / ảnh chụp giấy khám sức khỏe Mẫu 03 (không đặt sẽ fallback PDFBox cho PDF có text) |

Thông báo được lưu trong ứng dụng. Giường được giữ riêng cho hồ sơ từ lúc nhân viên chốt giường. File PDF được tải xuống qua kiểm tra vai trò và quyền sở hữu hồ sơ.

### Chuẩn bị tài khoản và giường lần đầu

Đăng ký công khai cấp vai trò **Người thân**. Nếu database chưa có **Quản trị viên**, người vận hành database có thể tạo tài khoản đầu tiên từ terminal PowerShell sau khi khởi động dự án lần đầu. Lệnh yêu cầu nhập tên, email chưa đăng ký và mật khẩu riêng.

```powershell
$env:PATH = "$(Resolve-Path .\target\jdbc-auth);$env:PATH"
$env:ELDERCARE_DB_TRUST_CERT = 'true'
java -cp 'target/classes;target/eldercare/WEB-INF/lib/*' com.eldercare.main.ProvisionAdmissionAccount Administrator
```

Lệnh dùng Windows Authentication của người đang mở terminal. Đăng nhập tại `/login` và mở **Quản lý tài khoản** để tạo tài khoản Quản lý, Nhân viên hoặc Bác sĩ, đặt chức vụ cho Staff, tìm kiếm theo tên/email, khóa và mở khóa các tài khoản ngoài vai trò Quản trị viên.

- Tạo tài khoản **Nhân viên – Tiếp nhận**, **Nhân viên – Thu ngân** và **Quản lý**. Tiếp nhận xử lý hồ sơ, Thu ngân chỉ xem thông tin cần thiết để đối soát trước check-in. Tài khoản Staff cũ chưa có chức vụ được xem là Tiếp nhận để tương thích. Có thể đổi chức vụ trong danh sách tài khoản.
- Đăng nhập bằng tài khoản **Quản lý**, vào **Hồ sơ lưu trú → Phòng và giường** rồi thêm giường thuộc loại phòng mà gia đình sẽ đăng ký.
- Trang **Hồ sơ lưu trú** của Staff và Manager mặc định hiển thị **Cần xử lý**. Chọn từng nhóm công việc hoặc **Tất cả hồ sơ** để xem cả những yêu cầu đang chờ vai trò khác.
- Sau khi check-in, Admin mở **Quản lý tài khoản → Cấp tài khoản cư dân**, chọn hồ sơ và đặt email cùng mật khẩu đăng nhập riêng. Cư dân đăng nhập tại `/login` và được chuyển tới `/portal/elderly`.

## Care Planning and Staff Assignment

1. Sau khi check-in và thực hiện khám, **Bác sĩ** mở **Lịch khám và khuyến nghị**, chọn lịch khám của cư dân rồi lưu nhận định và khuyến nghị chăm sóc.
2. **Quản lý** vào **Kế hoạch chăm sóc**, xem hồ sơ cư dân, nhu cầu, dịch vụ, chỉ số sức khỏe đã có và khuyến nghị của bác sĩ. Tạo bản nháp và gửi cho người thân đã xác minh.
3. **Người thân** mở **Kế hoạch chăm sóc** để gửi góp ý hoặc xác nhận không có thêm góp ý. Nếu có góp ý, Quản lý tạo phiên bản sửa và gửi lại. Khi gia đình không còn góp ý, Quản lý xác nhận kế hoạch cuối cùng.
4. **Quản lý** phân từng công việc theo ca, thời điểm và chức vụ. Khu vực lấy theo phòng hiện tại của cư dân. Hệ thống kiểm tra tài khoản, kỳ lưu trú, khung giờ, khu vực, ca chồng lấn và công việc cùng thời điểm. Với ca đêm, công việc sau nửa đêm thuộc ca bắt đầu ngày hôm trước.
5. **Staff – Chăm sóc** hoặc **Staff – Điều dưỡng** nhận thông báo trong hệ thống và xem phân công ở **Công việc chăm sóc được giao**. Admin tạo các tài khoản với chức vụ tương ứng.

## Cơ sở vật chất và thiết bị

Chạy migration trên database hiện tại để hỗ trợ phân bổ thiết bị theo tầng.

```powershell
sqlcmd -S 'THEHUNG\MSSQLSERVER01' -E -C -b -d ElderCareDB_V3_Simple -i scripts/equipment-management.sql
```

- **Manager** mở **Cơ sở vật chất** để bổ sung giường (hệ thống tạo tầng/phòng nếu chưa có), rồi mở **Thiết bị** để đăng ký, phân bổ theo tầng/phòng và cập nhật trạng thái.
- **Staff** mở **Thiết bị → Báo hỏng thiết bị/giường**, chọn tài sản và mô tả tình trạng. Thiết bị hỏng được tạm ngưng; giường có báo cáo mở không được phân bổ mới.
- **Manager** mở **Thiết bị → Báo cáo cần xử lý**, ghi nhận trạng thái thiết bị sau kiểm tra hoặc xác nhận giường đã sửa. Báo cáo được lưu trong `Notifications` hiện có; không thêm bảng.

## Resident Management

Chạy migration để bổ sung thông tin xử lý và lịch sử yêu cầu vào database dự án.

```powershell
sqlcmd -S 'THEHUNG\MSSQLSERVER01' -E -C -b -d ElderCareDB_V3_Simple -i scripts/resident-management.sql
```

- Sau check-in, **Người thân**, **Manager** và **Staff – Tiếp nhận** mở `/eldercare/residents`. Một hồ sơ có một yêu cầu đang xử lý tại một thời điểm, và Người thân chỉ xem được cư dân đã xác minh quan hệ.
- **Gia hạn.** Người thân đề nghị ngày hết hạn mới. Manager xét duyệt, sau đó Staff ghi nhận thủ tục hoặc mã phụ lục. Hệ thống cập nhật ngày hết hạn hợp đồng và thời gian lưu trú.
- **Chuyển phòng.** Người thân hoặc Staff đề nghị loại phòng. Sau khi Manager duyệt, Staff chọn giường trống phù hợp. Hệ thống kiểm tra lại, đổi trạng thái hai giường và lưu cả vị trí cũ lẫn mới. Phí hợp đồng hiện hành được giữ khi chuyển phòng.
- **Kết thúc lưu trú.** Người thân gửi yêu cầu hoặc hệ thống tự mở yêu cầu khi đến ngày hết hạn hợp đồng. Manager xét duyệt và Staff kiểm tra bàn giao, giấy tờ cùng số dư của các hóa đơn đã phát hành. Check-out đóng hồ sơ và giải phóng giường khi các nghĩa vụ đã được xác nhận và không còn hóa đơn phải thu.
- Kết quả xét duyệt và hoàn tất xuất hiện trong mục **Thông báo cho gia đình**. Job nền kiểm tra hợp đồng hết hạn mỗi 5 phút khi Tomcat chạy. Một kỳ hợp đồng chỉ tự mở một yêu cầu hết hạn.

## Daily Care and Resident Diary

Run the diary migrations before opening this workflow. The migration consolidates older shift diaries into one record per resident and date, preserving task reports and family feedback. It does not add a table or change `PasswordResetTokens`. The final script removes the unused legacy `DailyDiaries` table only when it is empty and has no incoming foreign keys; in the current schema this brings the table count from 31 to 30.

```powershell
sqlcmd -S 'tcp:127.0.0.1,1433' -E -C -b -d ElderCareDB_V3_Simple -i scripts/daily-care-diary.sql
sqlcmd -S 'tcp:127.0.0.1,1433' -E -C -b -d ElderCareDB_V3_Simple -i scripts/care-task-report-status.sql
sqlcmd -S 'tcp:127.0.0.1,1433' -E -C -b -d ElderCareDB_V3_Simple -i scripts/daily-diary-family-feedback.sql
sqlcmd -S 'tcp:127.0.0.1,1433' -E -C -b -d ElderCareDB_V3_Simple -i scripts/daily-diary-feedback-records.sql
sqlcmd -S 'tcp:127.0.0.1,1433' -E -C -b -d ElderCareDB_V3_Simple -i scripts/daily-diary-one-per-day.sql
sqlcmd -S 'tcp:127.0.0.1,1433' -E -C -b -d ElderCareDB_V3_Simple -i scripts/consolidate-daily-diaries.sql
```

Swimlane: **Staff → System → Manager → Staff (if returned) → Family**.

1. The system uses the resident's detailed care plan and the Staff member's daily task list as the source of activities. A medication activity is handled by a Nurse. The task view includes the resident's care needs, health history, allergies, and instructions.
2. When due, Staff starts each task and submits its actual time, result/status, notes, and incident flag. If an activity cannot be completed, Staff records the reason in its report. The Manager's task dashboard shows the assigned Staff member and each task's progress; overdue tasks without reports trigger reminders, and medication tasks repeat the reminder every five minutes until Staff reports the outcome.
3. The system creates one diary per resident and date. It includes every planned activity across all shifts, with scheduled/actual times, results, and reasons from Staff task reports; Staff does not re-enter those details. Staff may add an optional handwritten note, then submit the daily diary to Manager after every activity that day has a report.
4. The Manager reviews the diary, returns it with a correction note or approves it, then publishes it as a separate action. If returned, Staff corrects the relevant task report or note and resubmits the diary.
5. Verified Family accounts can view published daily diaries and send multiple independent feedback entries without waiting for Staff or Manager to read earlier entries. Each entry has its own record and Manager acknowledgement; newest entries appear first. The system notifies Managers. The linked Resident account can view published diaries.

`CareTasks` stores the status and report for each assigned task. `DailyResidentDiaries` stores one diary per resident/date with the states `DRAFT`, `PENDING_REVIEW`, `REVISION_REQUIRED`, `APPROVED`, and `PUBLISHED`. The diary is generated from all activities and task outcomes scheduled on that date; optional staff notes are stored with it. Family feedback entries, including their IDs and acknowledgement timestamps, are stored as JSON in the diary row, so each entry has its own history without adding a database table. The family-feedback migration copies old comments into this column and removes the old `DailyResidentDiaryFeedback` table; the feedback-record migration gives existing JSON comments independent IDs; then the one-per-day migration preserves all entries while merging legacy shift diaries. The final cleanup migration removes the unused legacy diary table when it is empty, keeping the schema within 30 tables.

## Scheduled Video Call (SW05 — 5 màn hình)

1. **Danh sách lịch gọi sắp tới** (`/video-calls`): hiển thị các lịch gọi đang mở, lọc theo trạng thái (`Của tôi phụ trách`, `Cần người nhận thay`, `Thiết bị sẵn sàng`, `Đang gọi`), banner nhắc nhở cuộc gọi sắp đến giờ và thông báo.
2. **Đặt lịch gọi video mới** (`/video-calls/new`, dành cho **Người thân**): xem trực tiếp lịch bận 14 ngày tới của cư dân (công việc chăm sóc, lịch khám, uống thuốc, lịch hẹn khác và `VideoCallHours`), chọn thẳng ngày giờ gọi video (không cần chờ nhân viên đề xuất). Hệ thống kiểm tra BR55, tự động phân công 1 nhân viên đang rảnh, lưu `SCHEDULED` và gửi thông báo nhắc nhở.
3. **Chi tiết & Điều phối thay ca nhân viên** (`/video-calls/{id}`): hiển thị bảng trạng thái rảnh/bận của nhân viên trong đúng khung giờ đó; nhân viên nếu bận có thể **Báo bận & chuyển nhân viên gọi thay** (chọn đích danh hoặc tự động chuyển sang đồng nghiệp rảnh), đồng nghiệp khác có thể bấm **Tôi nhận hỗ trợ / gọi thay**; nhân viên chuẩn bị thiết bị (sinh mã `SessionCode`) và cư dân (hoặc nhân viên hỗ trợ) xác nhận **Đồng ý / Từ chối**; gia đình có thể đổi giờ hẹn hoặc hủy trước khi chuẩn bị thiết bị.
4. **Phòng gọi video trực tuyến** (`/video-calls/{id}/room`): nhúng **Jitsi Meet** trực tiếp qua **Jitsi IFrame External API** (`external_api.js`, cấu hình tên miền qua biến `ELDERCARE_JITSI_DOMAIN`, mặc định `meet.jit.si`), hiển thị đồng hồ đếm thời gian đồng bộ từ `StartedAt`, kiểm tra camera/micro dự phòng và biểu mẫu **Kết thúc cuộc gọi & lưu lịch sử** (`COMPLETED`).
5. **Lịch sử & Thống kê cuộc gọi** (`/video-calls/history`): tổng hợp số lượng cuộc gọi `COMPLETED` / `CANCELLED` / `MISSED`, tổng thời lượng gọi thực tế, lọc theo kết quả và tìm kiếm theo tên cư dân, người thân, nhân viên hoặc mã phòng.
