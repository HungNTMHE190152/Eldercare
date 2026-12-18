# Kịch bản demo: Khám sức khỏe định kỳ

Luồng: **Quản lý đặt khám ban đầu, bác sĩ đặt khám định kỳ → Y tá đo chỉ số (gọi bác sĩ khám ngay nếu cần) → Bác sĩ khám, kê đơn, hẹn tái khám →
Gia đình mua thuốc → Y tá nhận thuốc và cho uống (hệ thống nhắc theo ca) → Quản lý theo dõi**.

Thời lượng khoảng 12–15 phút. Mật khẩu các tài khoản demo xem trong `SeedSepayDemo.DEMO_PASSWORD`.

## 0. Chuẩn bị (trước giờ demo)

Đưa 4 cư dân demo về trạng thái sạch, tính theo ngày hôm nay:

```powershell
sqlcmd -S localhost,1433 -E -C -b -f 65001 -d ElderCareDB_V3_Simple -i scripts/reset-exam-demo.sql
```

| Cư dân | Gia đình | Tình huống |
|---|---|---|
| Nguyễn Văn An | family | Mới check-in, lịch **khám ban đầu** hôm nay 15:00 với BS. Trần Minh Đức |
| Lê Thị Bình | family2 | Lịch **khám định kỳ** hôm nay 16:00 với BS. Phạm Thu Hà |
| Phạm Văn Cường | family | Lịch hôm qua **chưa khám** → thành "Bỏ lỡ", **quá hạn**; chỉ số sáng nay **bất thường** |
| Hoàng Thị Dung | family2 | **Sắp đến hạn** (2 ngày nữa), chưa có lịch; đang uống Paracetamol |

## 1. Bác sĩ đặt lịch khám định kỳ — `doctor1@eldercare.demo`

Menu **Đặt lịch khám** (`/care/exams`), tab **Khám định kỳ** (tab **Khám ban đầu** bác sĩ chỉ xem: quản lý đặt).

1. Ô thống kê: **Quá hạn · Sắp đến hạn · Đã có lịch**. Lịch hôm qua của ông Cường không ai khám nên tự chuyển "Bỏ lỡ".
   Bác sĩ khám lần trước được nhắc trước hạn **3 ngày**.
2. Cột **Bác sĩ lần trước** cho biết ai nên nhận cư dân này (theo dõi liên tục).
3. Ở dòng **Phạm Văn Cường** bấm **Đặt lịch**: lịch luôn là **của bác sĩ đang đăng nhập**.
4. Chọn **ngày** rồi chọn **giờ** trong danh sách ca 30 phút (07:00–11:00, 13:00–16:30): giờ nghỉ trưa và ngoài giờ không có
   trong danh sách. Thử đặt trùng giờ một ca khác của chính bác sĩ → báo bác sĩ bận.
5. Đặt **hôm nay**, giờ sắp tới → **Tạo lịch và thông báo**. Quản lý và điều dưỡng nhận thông báo.
6. Tab **Sắp tới**: bác sĩ chỉ **sửa / hủy lịch của chính mình**.

## 2. Y tá nhập chỉ số — `nurse@eldercare.demo`

Menu **Chỉ số sức khỏe**.

1. **Nhập tay một lần đo** cho ông Cường (giờ đo trước hiện tại, không cũ hơn 24 giờ):
   nhịp tim **125**, huyết áp **180/110**, SpO2 **90**, nhiệt độ 37.5, đường huyết 120 → 4 ô đỏ.
   Bác sĩ của lịch khám sắp tới nhận cảnh báo ngay.
2. Hoặc **Tải tệp mẫu** → điền → **Kiểm tra và lưu** (một dòng sai thì không lưu gì, báo từng dòng lỗi).
3. **Gọi bác sĩ khám ngay** (nút đỏ): chọn bà Dung, BS. Phạm Thu Hà, lý do "Sốt 38.5, mệt" → bác sĩ, quản lý,
   điều dưỡng nhận thông báo **KHẨN**. Gọi được cả ngoài giờ làm việc.

## 3. Bác sĩ khám, kê đơn, hẹn tái khám — `doctor1@eldercare.demo`

Menu **Lịch khám** (`/care`). Có ô **tìm theo tên**; ca **Khám gấp** luôn ở đầu danh sách, kèm lý do.

1. Mở lịch của ông Cường: bảng chỉ số 24 giờ trước khám (ô đỏ), lần khám trước, tiền sử, dị ứng.
   Bấm **Bắt đầu khám** (sớm nhất 30 phút trước giờ hẹn): điều dưỡng và quản lý thấy bác sĩ **Đang khám** khi gọi khám gấp.
2. Nhập triệu chứng, chẩn đoán, hướng điều trị, khuyến nghị chăm sóc.
3. **Đơn thuốc**: gõ "Furo" → **Furosemid** 40 mg, 1 viên, **từ hôm nay**, giờ uống sau giờ hiện tại.
4. **Hẹn tái khám** (không bắt buộc): ví dụ 1 tuần sau, 09:00, lý do "Kiểm tra lại huyết áp".
5. Tick **đã kiểm tra dị ứng** → **Hoàn tất khám và gửi kết quả**. Gia đình nhận kết quả, đơn thuốc và lịch tái khám;
   điều dưỡng nhận "Đơn thuốc mới chờ nhận thuốc".

## 4. Gia đình mua thuốc — `family@eldercare.demo`

Menu **Thuốc**: đơn Furosemid **Chờ gia đình mang thuốc**, kèm số lượng cần mua. **Không còn bước xác nhận**:
gia đình mua theo đơn và mang đến (spec 5.4). Có thắc mắc thì **Gửi câu hỏi cho bác sĩ**; bác sĩ trả lời ở menu Thuốc.

## 5. Y tá nhận thuốc và cho uống — `nurse@eldercare.demo`

Menu **Thuốc** (có ô tìm theo tên).

1. **Nhận thuốc**: số lượng, hạn dùng, tick tên thuốc, hàm lượng, bao bì → **Chấp nhận và nhập kho**
   (thiếu thì gia đình được báo mua thêm; sai thuốc thì **Từ chối thuốc**).
2. Đến giờ uống mà chưa ghi: **y tá đang trong ca** nhận thông báo "Nhắc cho uống thuốc", **nhắc lại mỗi 15 phút**
   cho đến khi ghi **Đã uống / Từ chối / Bỏ lỡ** (chưa phân ca thì nhắc mọi y tá).

## 6. Quản lý theo dõi — `manager@eldercare.demo`

Menu **Lịch khám**: tab **Khám ban đầu** để **đặt lịch và chọn bác sĩ** cho người mới vào ở (check-in xong quản lý được
báo); tab **Khám định kỳ** chỉ xem. Nút **Gọi bác sĩ khám ngay** vẫn có.

1. Ông Cường hết quá hạn; hạn tiếp theo **1 tháng** sau lần khám vừa xong.
2. Tab **Tái khám & khám gấp**: lịch tái khám bác sĩ vừa hẹn và ca khám gấp của bà Dung, kèm lý do.
3. Tab **Gần đây**: lần khám vừa xong.

## Mẹo khi demo

- Demo **buổi sáng** để lịch 15:00 và 16:00 của dữ liệu mẫu còn ở tương lai.
- Đặt lịch khám bù cho ông Cường **trong hôm nay** để bác sĩ thấy chỉ số đo sáng nay.
- Nhắc uống thuốc chạy 5 phút một lần, bắt đầu khoảng 1 phút sau khi Tomcat khởi động.
- Muốn demo lại từ đầu: chạy lại bước 0.
