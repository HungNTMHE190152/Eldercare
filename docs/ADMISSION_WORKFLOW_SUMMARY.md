# Tóm tắt các luồng đang làm — ElderCare

---

## 1. Luồng chính: Đăng ký & tiếp nhận người cao tuổi vào viện

Luồng đi qua 4 người: **Người thân** → **Nhân viên tiếp nhận** → **Quản lý** → **Thu ngân**.

1. **Người thân gửi hồ sơ đăng ký (1 hoặc 2 người cùng lúc)**
   - Điền thông tin người cao tuổi (kèm số CCCD 12 số — hệ thống tự chặn trùng nếu CCCD đó đang có hồ sơ mở hoặc đang lưu trú), thông tin người thân đại diện (kèm số CCCD), ngày bắt đầu và thời hạn lưu trú (`1 tháng`, `2 tháng`, `3 tháng`, `6 tháng`, `1 năm`).
   - Có chế độ **đăng ký 2 người cùng lúc** (ví dụ 2 ông bà ở chung 1 phòng hoặc cùng đợt nhập viện).
   - Bắt buộc tải lên cả **giấy tờ xác minh quan hệ** và **hồ sơ y tế / bệnh án** (hỗ trợ cả file PDF và ảnh JPG, PNG, WEBP; xem trực tiếp trên trang chi tiết không cần tải).
   - Chọn hạng phòng, số giường và các dịch vụ kèm theo → hệ thống tự tính tiền ước tính hàng tháng (gồm 10% thuế VAT).

2. **Nhân viên tiếp nhận kiểm tra & duyệt hồ sơ**
   - Xem trực tiếp file PDF/ảnh giấy tờ quan hệ và hồ sơ bệnh án, kèm tình trạng giường trống hiện tại.
   - Nếu giấy tờ thiếu hoặc mờ → bấm **Yêu cầu bổ sung** → trả về cho người thân tải lại file mới.
   - Nếu hồ sơ đạt → Nhân viên bấm **Duyệt tiếp nhận hồ sơ** để chuyển thẳng sang bước chọn phòng (hoặc **Từ chối** kèm lý do).

3. **Nhân viên chọn phòng và giữ giường**
   - Chọn đúng phòng vật lý và giường còn trống cho người cao tuổi (đã thống nhất với gia đình).
   - Nếu khách có đăng ký ở chung với người thân, hệ thống tự đẩy phòng của người thân lên đầu để nhân viên xếp chung 1 phòng; với người lạ khác gia đình, hệ thống tự chặn ghép phòng khác giới.
   - Khi bấm **Giữ giường**, giường đó sẽ bị khóa tối đa **72 giờ** cho hồ sơ này; nếu quá hạn chưa ký/chưa đóng tiền, nhân viên có thể bấm **Nhả giường** để trả về kho và đưa hồ sơ về bước chờ chọn phòng.

4. **Soạn, duyệt và xác nhận hợp đồng**
   - Nhân viên soạn nội dung hợp đồng (có nút chèn sẵn mẫu chuẩn) rồi gửi Quản lý duyệt.
   - Quản lý xem lại: nếu cần sửa thì trả về cho Nhân viên sửa; nếu ổn thì bấm **Duyệt và gửi người thân**.
   - Người thân đọc hợp đồng (đã ghi rõ chu kỳ 30 ngày, hạn giữ giường 72 giờ và thuế VAT 10%) và bấm **Xác nhận hợp đồng** → hệ thống tự tạo hóa đơn tháng đầu tiên (tiền phòng + dịch vụ + 10% VAT).

5. **Thanh toán tháng đầu & Tiếp nhận (Check-in)**
   - **Cách 1 (Online)**: Người thân mở trang thanh toán SePay (quét QR chuyển khoản hoặc qua cổng thanh toán sandbox), tiền vào là hệ thống tự xác nhận và báo cho cả người thân lẫn nhân viên.
   - **Cách 2 (Tại quầy)**: Thu ngân thu tiền mặt / chuyển khoản rồi bấm xác nhận đã thu trên trang thu ngân.
   - Khi hóa đơn đã đóng đủ 100%, Nhân viên bấm **Tiếp nhận (Check-in)**:
     - Giường chuyển sang trạng thái đang có người ở.
     - Hệ thống tự động đặt lịch khám sức khỏe đầu vào cho người cao tuổi.

---

## 2. Các tình huống phát sinh trong quá trình lưu trú

- **Yêu cầu đổi phòng**:
  - Người thân, Cư dân (tự đăng ký tài khoản bằng CCCD 12 số) hoặc Nhân viên có thể gửi **yêu cầu đổi phòng** khi đang lưu trú.
  - Nhân viên chọn phòng/giường trống mới và duyệt → giường cũ tự mở trống trở lại, giường mới chuyển sang đang ở, giá phòng hợp đồng được cập nhật theo loại phòng mới.

- **Cài đặt giá phòng (Quản lý)**:
  - Trên trang **Phòng và giường** (`/admissions/inventory?tab=pricing`), Quản lý có thể chỉnh đơn giá/tháng và mô tả của cả 9 loại phòng.

- **Hủy hồ sơ trước khi vào ở**:
  - Người thân hoặc Nhân viên có thể hủy hồ sơ nếu chưa đóng tiền.
  - Nếu trước đó đã giữ giường, hệ thống tự trả giường về trạng thái còn trống cho người khác đăng ký.
  - Nếu đã đóng tiền rồi thì không cho tự hủy.

- **Xuất viện (Check-out)**:
  - Khi người cao tuổi kết thúc lưu trú, Nhân viên bấm **Xuất viện** và ghi lý do.
  - Hợp đồng và đợt lưu trú chuyển sang hoàn tất, giường lập tức trống trở lại để đón cư dân mới.

- **Khi hết giường**:
  - Phòng và giường của trung tâm là cố định, không tự tạo thêm khi có người đăng ký.
  - Loại phòng nào hết giường sẽ hiện rõ **Hết giường (0 / tổng số)** và chỉ trống lại khi có cư dân xuất viện hoặc hồ sơ khác hủy giữ chỗ.

---

## 3. Các loại phòng & dịch vụ hiện có

### 3 hạng phòng (9 loại, mỗi loại có nhiều phòng thực tế)
- **Phòng tiêu chuẩn (Tầng 1)**: Phòng đơn (1 giường · 8tr), Phòng đôi (2 giường · 6,5tr), Phòng 3 giường (5,5tr), Phòng 4 giường (4,5tr).
- **Phòng cao cấp (Tầng 2)**: Phòng đơn (1 giường · 12tr), Phòng đôi (2 giường · 9tr), Phòng 3 giường (7,5tr).
- **Phòng hạng sang (Tầng 3)**: Phòng đơn (1 giường · 18tr), Phòng đôi (2 giường · 14tr).
- Quản lý có trang riêng để xem toàn bộ kho phòng/giường và thêm phòng mới khi mở rộng.

### 8 dịch vụ kèm theo (chọn thêm tùy nhu cầu)
- **Chăm sóc**: Sinh hoạt hằng ngày (2tr) · Điều dưỡng 24/7 (3tr) · Vật lý trị liệu & phục hồi (1,5tr) · Dinh dưỡng chuyên biệt (1tr).
- **Tiện ích & trải nghiệm**: Du lịch & dã ngoại định kỳ (1,2tr) · Xông hơi, massage & thư giãn (900k) · Xe đưa đón & hộ tống khám viện (800k) · Câu lạc bộ & giải trí tinh thần (500k).

---

## 4. Tiện ích chung đang có trên giao diện

- **Danh sách hồ sơ**: có 4 ô thống kê nhanh, bộ lọc theo tên / CCCD / trạng thái / loại phòng, và phân trang (5 / 10 / 20 / 50 hồ sơ mỗi trang).
- **Thông báo**: bấm vào biểu tượng cái chuông trên thanh tiêu đề để xem các cập nhật mới nhất và nhảy thẳng tới hồ sơ liên quan.
- **Hồ sơ cá nhân**: người dùng tự cập nhật số điện thoại và số CCCD của mình.
- **Trang công khai**: khách chưa đăng nhập vẫn xem được bảng giá phòng, dịch vụ và cơ sở vật chất của trung tâm.

---

## 5. Tài khoản test nhanh (mật khẩu chung: `ElderCareDemo@2026`)

- **Người thân**: `family@eldercare.demo`
- **Nhân viên tiếp nhận**: `reception@eldercare.demo`
- **Quản lý**: `manager@eldercare.demo`
- **Thu ngân**: `cashier@eldercare.demo`
- **Link chạy local**: `http://localhost:8080/eldercare/`
