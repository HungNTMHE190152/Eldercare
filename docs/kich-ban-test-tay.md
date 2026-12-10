# Kịch bản test tay ElderCare

Mỗi ca test gồm: **mã ca**, **tài khoản**, **các bước**, **kết quả mong đợi**. Ghi Đạt / Không đạt vào cột cuối khi test.

## 0. Chuẩn bị

1. Khởi động lại Tomcat trong VS Code, mở `http://localhost:8080/eldercare/login`.
2. Sao lưu DB trước khi test:
   ```powershell
   sqlcmd -S localhost,1433 -E -C -b -Q "BACKUP DATABASE ElderCareDB_V3_Simple TO DISK = N'ElderCareDB_truoc_test.bak' WITH COPY_ONLY, INIT"
   ```
3. Tài khoản `<tên>@eldercare.demo`, dùng chung mật khẩu demo của nhóm:
   `family`, `family2`, `reception`, `manager`, `cashier`, `doctor1`, `nurse`, `caregiver`, `admin`.
4. Mở nhiều trình duyệt hoặc cửa sổ ẩn danh để đăng nhập nhiều vai trò cùng lúc.
5. Chuẩn bị: 1 tệp PDF nhỏ, 1 tệp PDF lớn hơn 5 MB, 1 tệp ảnh `.png`, 1 tệp `.txt` đổi tên thành `.pdf`.

Các ca có ghi **(SQL)** cần chạy câu lệnh trong SSMS hoặc `sqlcmd` để giả lập thời gian trôi qua.

---

## A. Hồ sơ lưu trú

### A1. Luồng chính

| Mã | Tài khoản | Các bước | Kết quả mong đợi | KQ |
|---|---|---|---|---|
| A1.1 | family | **Đăng ký lưu trú**: điền đủ thông tin, PDF nhỏ, ngày dự kiến tiếp nhận = hôm nay, loại phòng còn giường, tick 2 dịch vụ → **Gửi yêu cầu lưu trú** | Mở trang hồ sơ, trạng thái "Chờ xác minh hồ sơ". Tên dịch vụ hiện bằng tiếng Việt | |
| A1.2 | reception | **Hồ sơ lưu trú** → mở hồ sơ → **Xác minh và chuyển duyệt** | "Chờ quản lý xét duyệt" | |
| A1.3 | manager | Mở hồ sơ → **Duyệt yêu cầu** | "Đã duyệt · chờ chọn giường" | |
| A1.4 | reception | Chọn giường, tick xác nhận → **Giữ giường đã chọn** | Giường được giữ | |
| A1.5 | reception | Nhập nội dung hợp đồng → **Gửi hợp đồng cho quản lý** | "Chờ duyệt hợp đồng" | |
| A1.6 | manager | **Yêu cầu chỉnh sửa** kèm lý do | Hồ sơ quay về lễ tân, lễ tân thấy lý do | |
| A1.7 | reception → manager | Sửa hợp đồng, gửi lại → quản lý **Duyệt và gửi người thân** | "Chờ người thân xác nhận" | |
| A1.8 | family | Tick đồng ý → **Xác nhận hợp đồng lưu trú** | "Đã xác nhận · chờ tiếp nhận vào ở" | |
| A1.9 | cashier | **Đối soát tiền trước khi vào ở** → mở hồ sơ | Tiền phòng, tiền dịch vụ đã điền sẵn đúng theo hợp đồng | |
| A1.10 | cashier | **Lập hóa đơn** → ghi một nửa số tiền → ghi phần còn lại | Lần 1: còn thiếu. Lần 2: "Đã thanh toán đủ" | |
| A1.11 | reception | Tick → **Hoàn tất tiếp nhận** | "Đã tiếp nhận". Quản lý có thông báo đặt lịch khám ban đầu | |

### A2. Ngoại lệ

| Mã | Tài khoản | Các bước | Kết quả mong đợi | KQ |
|---|---|---|---|---|
| A2.1 | family | Gửi hồ sơ không đính kèm PDF | "Vui lòng đính kèm giấy tờ xác minh dạng PDF." | |
| A2.2 | family | Đính kèm tệp `.png` | "Chỉ nhận tệp PDF tối đa 5 MB." | |
| A2.3 | family | Đính kèm tệp `.txt` đổi tên thành `.pdf` | "Chỉ nhận tệp PDF tối đa 5 MB." | |
| A2.4 | family | Đính kèm PDF lớn hơn 5 MB | Trang lỗi 413: "Chỉ nhận tệp PDF tối đa 5 MB." | |
| A2.5 | family | Ngày kết thúc trước ngày bắt đầu | Báo lỗi ngày, các ô đã nhập và dịch vụ đã tick vẫn giữ nguyên | |
| A2.6 | family | Họ tên dài 300 ký tự | Báo lỗi độ dài | |
| A2.7 | family | Họ tên `<b>x</b><script>alert(1)</script>` | Lưu được. Mọi trang hiện đúng chữ đó, **không** in đậm, **không** bật hộp thoại | |
| A2.8 | manager | **Từ chối** hồ sơ mà không ghi lý do | Báo phải ghi lý do | |
| A2.9 | cashier | Ghi số tiền là chữ, số âm, hoặc lớn hơn số còn thiếu | Bị từ chối, báo lỗi | |
| A2.10 | reception | Tiếp nhận khi chưa thanh toán đủ | Bị chặn | |
| A2.11 | reception | Tiếp nhận hồ sơ có ngày dự kiến là ngày mai | Bị chặn: chưa tới ngày tiếp nhận | |
| A2.12 | family2 | Gõ thẳng đường dẫn `/admissions/<mã hồ sơ của family>` | 404 | |
| A2.13 | manager | Mở hồ sơ chưa được lễ tân xác minh | 404 | |
| A2.14 | bất kỳ | Gõ `/admissions/abc` | 404, không phải lỗi 500 | |
| A2.15 | reception (2 tab) | Hai hồ sơ cùng chọn 1 giường cuối cùng, bấm **Giữ giường** ở hai tab gần như cùng lúc | Chỉ một hồ sơ giữ được, tab kia báo giường đã được giữ | |
| A2.16 | cashier | Bấm **Xác minh khoản thanh toán** liên tục 3–4 lần | Chỉ lưu 1 khoản | |

---

## B. Khám bệnh và chỉ số sức khỏe

| Mã | Tài khoản | Các bước | Kết quả mong đợi | KQ |
|---|---|---|---|---|
| B1 | manager | **Lịch khám** → cư dân vừa vào ở, `doctor1`, **Khám ban đầu**, giờ 07:00–17:00, trong 1 ngày sau ngày vào ở → **Tạo lịch và thông báo** | Bác sĩ, điều dưỡng nhận thông báo | |
| B2 | manager | Đặt lịch lúc 20:00 | Báo chỉ khám trong giờ 07:00–17:00 | |
| B3 | manager | Đặt lịch trùng giờ với một lịch khác của bác sĩ | Báo trùng lịch | |
| B4 | manager | Đặt **Khám định kỳ** khi cư dân chưa khám ban đầu | Bị chặn | |
| B5 | manager | Đặt lịch sau ngày kết thúc lưu trú | "Ngày khám không được sau ngày kết thúc lưu trú dự kiến." | |
| B6 | nurse | **Chỉ số sức khỏe** → nhập tay một lần đo bình thường | "Đã lưu 1 lần đo" | |
| B7 | nurse | Nhập huyết áp 185/100, SpO2 90 | Báo có cư dân vượt ngưỡng, bác sĩ có thông báo | |
| B8 | nurse | Nhịp tim 300 | "Nhịp tim: 300 vượt quá 250." | |
| B9 | nurse | Tâm thu nhỏ hơn tâm trương | Báo lỗi | |
| B10 | nurse | **Tải tệp mẫu**, điền 2 dòng, tải lên (thử cả `.csv` và `.xlsx`) | Lưu đủ 2 lần đo | |
| B11 | nurse | Tải lại đúng tệp ở B10 | Báo từng dòng "đã được lưu trước đó", không lưu gì | |
| B12 | nurse | Tệp có 1 dòng sai tên cư dân | Báo lỗi đúng số dòng, không lưu dòng nào | |
| B13 | nurse | Tệp rỗng / chỉ có dòng tiêu đề / sai cột / đuôi `.txt` / lớn hơn 1 MB | Mỗi trường hợp có câu báo lỗi riêng, không có lỗi 500 | |
| B14 | caregiver, doctor1 | Mở **Chỉ số sức khỏe** | Không có quyền nhập chỉ số | |
| B15 | doctor1 | **Lịch khám** → mở lượt khám | Thấy các chỉ số trong 24 giờ trước giờ khám | |
| B16 | doctor1 | Bấm hoàn tất khi bỏ trống "Kết quả khám" | Báo thiếu trường bắt buộc | |
| B17 | doctor1 | Điền kết quả → **Hoàn tất khám và gửi kết quả** | Gia đình nhận kết quả khám | |
| B18 | doctor1 | Bấm hoàn tất lần nữa (nút Back rồi gửi lại) | Bị chặn: lịch khám đã hoàn tất | |
| B19 | nurse, family | Gõ `/care/exam/<mã lượt khám>` | 403 | |
| B20 | **(SQL)** manager | Dời một lịch khám đang chờ về hôm qua (câu SQL ở mục F), rồi mở **Lịch khám** | Lịch chuyển "Lỡ hẹn". Quản lý, bác sĩ có thông báo | |

---

## C. Thuốc (đặc tả 5.4: gia đình tự mua thuốc)

| Mã | Tài khoản | Các bước | Kết quả mong đợi | KQ |
|---|---|---|---|---|
| C1 | doctor1 | Khi khám: **+ Thêm thuốc**, giờ uống `08:00, 20:00`, đơn 7 ngày → hoàn tất | Gia đình nhận thông báo có đơn thuốc | |
| C2 | doctor1 | Giờ uống `25:00` | Báo giờ uống không hợp lệ | |
| C3 | doctor1 | 7 giờ uống trong ngày | Báo tối đa 6 lần/ngày | |
| C4 | doctor1 | Đơn thường dài hơn 30 ngày | "đơn ngoại trú kê tối đa 30 ngày" | |
| C5 | doctor1 | Ngày bắt đầu ở quá khứ | Báo lỗi ngày | |
| C6 | doctor1 | Ngày kết thúc sau ngày kết thúc lưu trú | "ngày kết thúc không được sau ngày kết thúc lưu trú (…)" | |
| C7 | **(SQL)** doctor1 | Ghi dị ứng `Penicillin, Aspirin` cho cư dân, kê `ASPIRIN 81` | Cảnh báo dị ứng. Tick ô xác nhận thì mới kê được | |
| C8 | family2 | Mở **Thuốc** | Không thấy đơn của cư dân nhà `family` | |
| C9 | nurse | Nhận thuốc khi gia đình **chưa** xác nhận đơn | Không có nút nhận thuốc | |
| C10 | family | Gửi câu hỏi rỗng / dài hơn 2000 ký tự | Báo lỗi | |
| C11 | family → doctor1 | Gửi câu hỏi → bác sĩ trả lời | Mỗi bên nhận được thông báo | |
| C12 | family | **Xác nhận đơn và mua thuốc** | Điều dưỡng nhận thông báo chuẩn bị nhận thuốc | |
| C13 | nurse | Nhận thuốc: thiếu 1 ô kiểm tra / số lượng âm / hạn dùng trước ngày kết thúc đơn | Mỗi trường hợp bị chặn | |
| C14 | nurse | Nhận thuốc hợp lệ → **Chấp nhận và nhập kho** | "Đã nhận thuốc và cộng vào tồn kho" | |
| C15 | **(SQL)** nurse | Dời 1 lượt thuốc về 10 phút sau → **Đã uống** | Ghi nhận, tồn kho giảm 1 | |
| C16 | nurse | Bấm **Đã uống** nhiều lần liên tục trên cùng lượt | Chỉ ghi 1 lần, kho chỉ trừ 1 | |
| C17 | **(SQL)** nurse | Lượt thuốc cách 3 giờ nữa → **Đã uống** | "Chỉ ghi nhận … trong vòng 1 giờ trước giờ uống" | |
| C18 | nurse | **Từ chối** không ghi lý do | "Hãy ghi lý do." | |
| C19 | **(SQL)** nurse | Dời 3 lượt liên tiếp về 50, 40, 30 phút trước → từ chối cả 3 (có lý do) | Lần thứ 3: bác sĩ và gia đình nhận "Cư dân từ chối dùng thuốc nhiều lần" | |
| C20 | **(SQL)** nurse | Dời 1 lượt về 3 giờ trước → mở **Thuốc** | Lượt đó tự chuyển "Bỏ lỡ" | |
| C21 | **(SQL)** nurse | Giảm tồn kho còn 3 viên → cho uống 1 lượt | Gia đình nhận "Thuốc sắp hết" | |
| C22 | **(SQL)** nurse | Tồn kho = 0 → cho uống | "Không đủ thuốc trong kho cho lượt này…" | |
| C23 | caregiver, family, doctor1 | Ghi lượt thuốc | 403 hoặc không thấy nút | |

---

## D. Kế hoạch chăm sóc

| Mã | Tài khoản | Các bước | Kết quả mong đợi | KQ |
|---|---|---|---|---|
| D1 | manager | **Chăm sóc** → cư dân → điền kế hoạch → **Lưu bản nháp** → **Gửi kế hoạch cho người thân** | Gia đình nhận thông báo | |
| D2 | manager | Thời gian kế hoạch vượt kỳ lưu trú | Bị chặn | |
| D3 | family | **Gửi góp ý** rỗng | Báo phải nhập góp ý | |
| D4 | family → manager | Gửi góp ý → quản lý sửa, **Lưu phiên bản mới và gửi lại** | Có phiên bản mới | |
| D5 | family → manager | **Không có thêm góp ý** → **Xác nhận kế hoạch cuối cùng** | Kế hoạch được chốt | |
| D6 | manager | Phân công: ô chọn ca hiện "Ca sáng (06:00–14:00)", "Ca chiều (14:00–22:00)", "Ca đêm (22:00–06:00)" | Đúng giờ | |
| D7 | manager | Việc sinh hoạt giao cho điều dưỡng / giờ ngoài ca / 2 việc trùng giờ cho 1 người | Mỗi trường hợp bị chặn | |
| D8 | caregiver, nurse | Mở **Chăm sóc** | Chỉ thấy việc được giao cho mình | |
| D9 | family2 | Gõ đường dẫn kế hoạch của nhà `family` | 404 | |

---

## E. Tài khoản, hồ sơ cá nhân, chung

| Mã | Tài khoản | Các bước | Kết quả mong đợi | KQ |
|---|---|---|---|---|
| E1 | bất kỳ | Đăng nhập sai mật khẩu | "Email hoặc mật khẩu chưa đúng, hoặc tài khoản đang bị khóa." | |
| E2 | admin | Tạo tài khoản nhân viên, mật khẩu 10 ký tự | Báo mật khẩu phải từ 15 đến 128 ký tự | |
| E3 | admin | Tạo tài khoản trùng email | Báo email đã được dùng | |
| E4 | admin | Khóa `family2` khi `family2` đang đăng nhập ở trình duyệt khác | `family2` bị đăng xuất ở lần bấm tiếp theo, đăng nhập lại cũng không được | |
| E5 | admin | Khóa chính tài khoản của mình | Bị chặn | |
| E6 | admin | Tạo tài khoản cho cư dân vừa vào ở → đăng nhập bằng tài khoản đó | Vào được trang Cư dân. Mở `/medications` thì nhận 403 | |
| E7 | manager, family | Gõ `/admin/users` | 403 | |
| E8 | mọi vai trò | **Hồ sơ của tôi**: đổi số điện thoại; đổi email với mật khẩu hiện tại sai | Lần 1 lưu được, lần 2 bị chặn | |
| E9 | mọi vai trò | Trang chủ sau đăng nhập | Các ô **Việc cần làm** đúng số lượng, bấm vào mở đúng trang | |
| E10 | mọi vai trò | Chuông thông báo → mở → **Thông báo** | Số chưa đọc giảm | |
| E11 | bất kỳ | Để trang mở hơn 30 phút rồi gửi form | Chuyển về trang đăng nhập hoặc báo trang đã mở quá lâu, không lỗi 500 | |
| E12 | bất kỳ | Thêm `?resident=abc`, `?exam=abc`, `?alerts=abc` vào đường dẫn các trang | Trang vẫn mở bình thường, không lỗi 500 | |
| E13 | khách | Trang chủ, mục dịch vụ | 4 dịch vụ tiếng Việt kèm mô tả, có dòng "Giá dịch vụ chưa gồm tiền phòng." | |

---

## F. Câu SQL giả lập thời gian

Thay `<...>` bằng mã thật. Xem mã đơn thuốc bằng:
`SELECT PrescriptionID, MedicineName, Status FROM dbo.Prescriptions ORDER BY 1 DESC`

```sql
-- Các lượt thuốc của một đơn
SELECT ScheduleID, ScheduledTime, Status FROM dbo.MedicationSchedules WHERE PrescriptionID = <đơn> ORDER BY ScheduledTime;

-- C15: lượt thuốc tới giờ sau 10 phút      (C17: thay 10 bằng 180; C20: thay bằng -180)
UPDATE dbo.MedicationSchedules SET ScheduledTime = DATEADD(MINUTE, 10, GETDATE()) WHERE ScheduleID = <lượt>;

-- C19: ba lượt liên tiếp ở 50, 40, 30 phút trước
UPDATE dbo.MedicationSchedules SET ScheduledTime = DATEADD(MINUTE, -50, GETDATE()) WHERE ScheduleID = <lượt 1>;
UPDATE dbo.MedicationSchedules SET ScheduledTime = DATEADD(MINUTE, -40, GETDATE()) WHERE ScheduleID = <lượt 2>;
UPDATE dbo.MedicationSchedules SET ScheduledTime = DATEADD(MINUTE, -30, GETDATE()) WHERE ScheduleID = <lượt 3>;

-- C21 / C22: giảm số thuốc đã nhận (tồn kho = số đã nhận - số đã dùng)
UPDATE dbo.MedicineTransactions SET Quantity = <số mới> WHERE PrescriptionID = <đơn>;

-- C7: ghi dị ứng cho cư dân
UPDATE dbo.ElderlyProfiles SET Allergies = N'Penicillin, Aspirin' WHERE ElderlyID = <mã cư dân>;

-- B20: lịch khám đang chờ dời về hôm qua
UPDATE dbo.MedicalRecords SET ScheduledAt = DATEADD(DAY, -1, GETDATE()) WHERE MedicalRecordID = <lượt khám>;
```

Lưu ý: hai lượt thuốc của cùng một đơn không được trùng giờ, vì DB có ràng buộc riêng cho việc này.

## G. Test xong: khôi phục DB

Dừng Tomcat trong VS Code, rồi chạy:

```powershell
sqlcmd -S localhost,1433 -E -C -b -Q "ALTER DATABASE ElderCareDB_V3_Simple SET SINGLE_USER WITH ROLLBACK IMMEDIATE; RESTORE DATABASE ElderCareDB_V3_Simple FROM DISK = N'ElderCareDB_truoc_test.bak' WITH REPLACE; ALTER DATABASE ElderCareDB_V3_Simple SET MULTI_USER"
```

## Hạn chế đã biết (không tính là lỗi khi test)

- Bác sĩ ghi được kết quả khám trước giờ hẹn.
- Nhân viên chăm sóc chưa có nút đánh dấu "đã làm" cho công việc.
- Gia đình chưa nhận thông báo khi cư dân được tiếp nhận hoặc khi có lịch khám.
- Chưa test đặt lại mật khẩu bằng OTP (cần cấu hình gửi email).
