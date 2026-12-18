# Luồng 2 · Kiểm tra chăm sóc sau tiếp nhận

Đối chiếu bản local ngày 16/12/2026. Dùng tài khoản demo và cư dân đã tiếp nhận, còn kỳ lưu trú. Các bước dưới đây là kịch bản kiểm tra bằng tay. Việc gửi kế hoạch, báo cáo, duyệt và công bố sẽ thay đổi dữ liệu demo.

## Các màn và trường dữ liệu

| Vai trò và đường dẫn | Đã sửa | Giữ lại và lý do |
|---|---|---|
| Quản lý · Lịch khám · `/care/exams` | Cho đặt bù nếu đã qua hạn khám ban đầu và trước đó chưa từng có lịch. Hạn cũ vẫn dùng để tính quá hạn. | Cư dân, bác sĩ, ngày và giờ. Khi đặt từ hàng của cư dân, kiểm tra đã chọn đúng người trước khi gửi. |
| Bác sĩ · Lịch khám · `/care/exam/{id}` | Trước khi bắt đầu, chỉ hiển thị liên kết có đích. Khi khám chỉ hiện một trạng thái. Chặn lưu kết quả khi chưa bắt đầu, chặn bắt đầu lần hai. Bổ sung nhãn Tái khám. | Triệu chứng là thông tin ghi nhận. Chẩn đoán là nhận định sau khám. Hướng điều trị là nội dung chuyên môn. Khuyến nghị là nội dung bàn giao để quản lý lập kế hoạch. Đơn thuốc và tái khám chỉ dùng khi cần. |
| Quản lý · Người già · `/care/resident/{id}` | Khi mở lại, các dòng lịch đúng định dạng được đưa vào bảng giờ, tách khỏi ô mô tả. Khi lưu, ghép lại để giữ tương thích với kế hoạch cũ. | Giữ tên, ngày, lịch chung, lịch riêng và nội dung bổ sung. Lịch riêng thay thế lịch chung trong ngày đó. |
| Người thân · Kế hoạch · `/care?view=plans` | Nút đồng ý và lịch sử phản hồi dùng cách diễn đạt rõ nghĩa hơn. | Phạm vi và loại điều chỉnh là hai lựa chọn khác nhau. Thời điểm mong muốn và ghi chú vẫn tùy chọn. Có thể góp ý thêm trước khi nhận phiên bản mới. |
| Quản lý · Chi tiết kế hoạch · `/care/plan/{id}` | Mở hai ô ngày khi sửa theo góp ý. Kiểm tra thời gian lưu trú và trùng kỳ, giữ nguyên phiên bản cũ. | Có thể giữ ngày bắt đầu cũ nếu ngày đó đã qua. Không đổi ngày bắt đầu sang một ngày khác trong quá khứ. |
| Quản lý · Lịch sử · `/care/plan/{id}/history` | Dùng chung nhãn gia đình đồng ý. | Sao chép tạo bản nháp cho kỳ khác, khác với sửa một kế hoạch đang chờ phản hồi. |
| Quản lý · Phân công · `/care/plan/{id}/tasks` | Giờ quyết định ca. Bỏ chọn ca thủ công. | Loại việc dùng để lọc nhân viên. Nhóm chăm sóc dùng để tổng hợp nhật ký. Hướng dẫn riêng vẫn tùy chọn. Lịch dự kiến chưa đồng nghĩa đã giao việc. |
| Quản lý · Điều phối · `/care/assignments` | Bỏ giờ ca cũ và giờ lặp, tự tính ca khi đổi giờ. Giữ thời gian thực đã lưu trên các phân công cũ. | Bộ lọc ca vẫn cần để tra cứu. Thay đổi phân công chỉ áp dụng cho việc đang chờ. |
| Nhân viên · Việc được giao · `/care?view=tasks` | Sắp theo thời gian, thêm lọc cư dân từ chối hoặc hủy có báo cáo. | Giữ hai chế độ xem. Việc quản lý đã hủy khi chưa thực hiện không hiển thị cho nhân viên. |
| Nhân viên · Chi tiết · `/care/task/{id}` | Bỏ trạng thái lặp, mã công việc ẩn thừa và mã nhật ký gửi hai lần. Giữ lựa chọn khi sửa lỗi biểu mẫu. Kiểm tra thời gian cả khi gửi và sửa. | Kết quả hoặc lý do bắt buộc. Ghi chú bàn giao tùy chọn. Đánh dấu sự cố dùng để tổng hợp riêng. Ghi chú có thể được gia đình đọc khi công bố. |
| Quản lý · Theo dõi công việc · `/care?view=task-dashboard` | Giữ nguyên màn này. | Bảng tổng hợp giúp tìm nhóm cần xem. Danh sách chi tiết hỗ trợ nhắc việc, lọc theo trạng thái, nhóm và quá hạn. |
| Nhân viên, quản lý, người thân · Nhật ký · `/care?view=diaries` | Ẩn các nhóm chưa ghi nhận, tách yêu cầu sửa khỏi nút duyệt. Liên kết mở đúng tuần. Kiểm tra đủ báo cáo trước duyệt và công bố. | Duyệt là bước nội bộ. Gửi cho gia đình là bước công bố. Phản hồi nhật ký là ý kiến về việc đã xảy ra, tách biệt góp ý kế hoạch. |

## Kịch bản kiểm tra

1. Quản lý chọn một người quá hạn chưa có lịch. Đặt giờ còn trống trong kỳ lưu trú. Với người mới tiếp nhận hôm nay, thử đặt quá hạn một ngày để kiểm tra bị chặn. Lịch cũ đã bỏ lỡ vẫn được phép đặt bù.
2. Bác sĩ mở lịch trong hai tab. Bấm bắt đầu ở tab thứ nhất rồi thử lại ở tab thứ hai. Chỉ một lần được ghi nhận. Tải lại để tiếp tục. Kiểm tra hồ sơ, tệp đính kèm, kết quả và khuyến nghị.
3. Quản lý lập nháp sau khi có khuyến nghị. Chọn kỳ còn hiệu lực, thêm lịch riêng rồi lưu và mở lại. Kiểm tra mỗi khung giờ xuất hiện một lần trong trình sửa. Gửi cho gia đình.
4. Người thân góp ý về kỳ áp dụng, gửi thêm ý kiến. Kiểm tra ý kiến mới ở trên. Quản lý đổi ngày kết thúc, gửi phiên bản mới. So sánh hai phiên bản. Người thân đồng ý, quản lý xác nhận.
5. Phân công và điều phối cùng thử các mốc bên dưới. Dùng ngày tương lai trong kỳ. Dùng nhân viên đúng vị trí và còn thời gian làm việc.

| Giờ | Kết quả mong đợi |
|---|---|
| 07:00 đến 11:59 | Ca sáng |
| 12:00 đến 13:29 | Báo ngoài ca |
| 13:30 đến 17:29 | Ca chiều |
| 17:30 đến 18:59 | Báo ngoài ca |
| 19:00 đến 22:59 | Ca tối |
| 23:00 đến 06:59 | Báo ngoài ca |

6. Kiểm tra trần 8 giờ theo tổng độ dài ca. Sáng và chiều là 9 giờ nên bị chặn. Chiều và tối là 8 giờ nên có thể lưu nếu các điều kiện khác đều đạt. Nhiều việc trong cùng ca cùng tầng dùng lại ca hiện có.
7. Nhân viên mở việc đã đến giờ, bắt đầu, nhập thời điểm trước lúc bắt đầu hoặc sau hiện tại. Cả hai phải bị chặn. Gửi báo cáo hợp lệ. Dữ liệu cũ thiếu giờ bắt đầu dùng giờ dự kiến làm mốc dưới.
8. Với hai việc trong ngày, báo cáo một việc rồi hủy hoặc chuyển việc còn chờ sang ngày khác. Ngày cũ phải chuyển sang chờ duyệt nếu còn báo cáo và đã đủ. Nếu không còn việc nào, không tự gửi nhật ký trống.
9. Khi nhật ký đang chờ duyệt, thêm việc cùng ngày. Nhật ký về nháp, cần báo cáo mới để tổng hợp lại. Sau khi duyệt hoặc công bố, thử thêm việc vào ngày đã chốt để kiểm tra bị chặn.
10. Quản lý mở yêu cầu bổ sung, thử gửi trống, sau đó nhập lý do. Nhân viên sửa báo cáo, tổng hợp lại. Quản lý duyệt, kiểm tra người thân chưa thấy, sau đó công bố và kiểm tra lại.

## Điểm còn cần thống nhất

- Bản local đã bỏ giới hạn bắt đầu khám sớm 30 phút từ trước. Vẫn cần quyết định có khôi phục khi đưa vào sử dụng thực tế.
- Lịch dự kiến lưu trong nội dung kế hoạch. Hệ thống chưa đối chiếu tự động từng khung với từng việc đã phân công. Kiểm tra danh sách việc đã giao trước khi kết thúc phân công.
- Khi đã chốt nhật ký, chưa có quy trình bổ sung công việc phát sinh sau duyệt. Khi còn chờ duyệt, thêm việc sẽ đưa nhật ký về nháp.
- Giờ làm việc tính theo ca. Kiểm tra trùng giờ bắt đầu chưa tính được hai việc chồng lấn vì chưa có thời lượng từng việc.
- Không có thay đổi cấu trúc cơ sở dữ liệu. Không tự ghi lại lịch, nhật ký hay báo cáo cũ.
