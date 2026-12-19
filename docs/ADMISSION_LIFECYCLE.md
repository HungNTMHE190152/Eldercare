# Tiếp nhận, lưu trú và đối soát

## Cài đặt

Dùng JDK 21, Tomcat 10.1 và SQL Server. Trên cơ sở dữ liệu đã thiết lập module tiếp nhận, chạy lần lượt `scripts/resident-management.sql`, `scripts/admission-lifecycle.sql` và `scripts/transfer-consent.sql` trước khi triển khai WAR mới. Nếu dùng sqlcmd, thêm các cờ `-I -b -f 65001`. Sao lưu cơ sở dữ liệu trước khi nâng cấp. Script thứ hai thay khóa theo tháng bằng các khóa riêng cho kỳ thu và yêu cầu chuyển phòng. Không chạy lại admission-setup.sql trên cơ sở dữ liệu đã cấu hình giá vì script đó cập nhật bảng giá mẫu.

Migration không thể phục hồi bản hợp đồng cũ chưa từng lưu PDF. Hợp đồng mới lưu PDF lúc xác nhận. Hợp đồng cũ được chụp lại theo dữ liệu hiện có trước lần gia hạn hoặc chuyển phòng tiếp theo. Script cuối tạo bảng TransferOffers và dừng nếu còn hóa đơn đổi phòng đang chờ thanh toán mà thiếu xác nhận. Đối soát các yêu cầu cũ trước khi triển khai phiên bản mới.

## Thao tác

- **Chuyển giường** tại `/admissions/transfers`. Nhân viên đề xuất giường, quản lý duyệt và giữ giường mới. Gia đình xem giường cũ, giường mới, đơn giá, số ngày tính phí, thuế và tổng phải trả. Chỉ tài khoản gia đình của hồ sơ mới có quyền đồng ý hoặc từ chối ở bước `AWAITING_FAMILY`.
  - Tạm thời chỉ cho chuyển sang phòng có giá tháng bằng hoặc cao hơn giá phòng trong hợp đồng hiện tại, bất kể số giường. Nếu giá đề xuất thấp hơn, hãy hủy hoặc từ chối yêu cầu cũ trước khi chọn phòng khác.
  - Mức phí được chốt theo ngày quản lý duyệt. Từ chối hoặc hết hạn sẽ nhả giường mới và giữ nguyên giường cũ.
  - Nếu phí bằng 0, khi gia đình đồng ý hệ thống chuyển ngay và lập phụ lục, không tạo hóa đơn.
  - Nếu có phí, khi gia đình đồng ý hệ thống tạo hóa đơn và chuyển sang `AWAITING_PAYMENT`. Sau khi thu đủ trong hạn, hệ thống đổi giường, cập nhật hợp đồng và lập phụ lục. Phụ lục ghi nhận người duyệt, người xác nhận và thời gian xác nhận.
- **Gia hạn và xuất viện** tại `/residents`. Gia đình gửi yêu cầu gia hạn. Gia đình, lễ tân hoặc quản lý có thể lập đề nghị xuất viện. Quản lý duyệt rồi lễ tân xác nhận bàn giao và hoàn tất sau khi thu đủ công nợ. Mỗi hồ sơ chỉ xử lý một yêu cầu lưu trú tại một thời điểm.
- **Hóa đơn và phụ lục** tại `/billing`. Chọn hồ sơ để xem các kỳ, lịch sử giao dịch và bản PDF theo mã hóa đơn. Thu ngân thu theo kỳ tại đây. Hóa đơn đầu kỳ và nâng hạng vẫn đối soát tại `/admissions/payments`. Người thân và cư dân có thể quét QR cho từng kỳ khi cấu hình SePay QR và webhook hoạt động.
- **Hoàn tiền**. Quản lý duyệt khoản dư, khoản đã thu của hóa đơn hủy hoặc hủy giữ chỗ đã thu một phần. Thu ngân thực hiện chi trả bên ngoài ứng dụng và ghi mã chứng từ duy nhất sau khi đã trả. Hệ thống không tự chuyển tiền. Khoản thu gốc được giữ nguyên. Xem phần đã hoàn và số còn chờ hoàn trên sổ đối soát.
- **Nhật ký**. Lễ tân, quản lý và thu ngân xem lịch sử xử lý theo hồ sơ trong mục Hóa đơn và phụ lục. Sự kiện do hệ thống thực hiện được ghi riêng.

## Chính sách tính tiền và thời hạn

Mỗi kỳ bắt đầu vào ngày tương ứng với ngày bắt đầu hợp đồng. Nếu tháng đó thiếu ngày, dùng ngày cuối tháng và trở lại ngày gốc ở tháng tiếp theo. Ví dụ, các mốc của hợp đồng bắt đầu ngày 31/01/2027 là 28/02 và 31/03. Ngày kết thúc không tính phí. Nhận phòng muộn không dịch mốc hợp đồng. Hợp đồng 12 tháng có một hóa đơn đầu kỳ và 11 hóa đơn định kỳ nếu ở hết hạn, chưa kể nâng hạng hoặc gia hạn.

Kỳ đầu thu trước. Khi gia hạn lẻ ngày, chỉ thu phần thời gian chưa được lập hóa đơn. Phí phòng và chăm sóc của kỳ lẻ được tính riêng theo số ngày sử dụng chia cho số ngày thực tế của kỳ, làm tròn đến đồng trước khi tính thuế. Phí nâng hạng dùng cùng mẫu số. Khoản báo giá đã giữ, hóa đơn đã phát hành và PDF đã ký không được viết lại. Đối chiếu riêng các hợp đồng cũ có điều khoản 30 ngày và hóa đơn cũ đã thu thừa trước khi vận hành phiên bản mới.

## Đọc bệnh án

Gia đình chọn tệp, đối chiếu kết quả rồi bấm **Điền các ô trống**. Nếu đổi tệp, dữ liệu do máy điền từ tệp cũ được gỡ, dữ liệu người dùng sửa được giữ lại. Hệ thống đọc lớp chữ PDF và quét tối đa bốn trang ảnh phù hợp. OCR chỉ hiển thị chỉ số tham khảo, không tạo bản ghi HealthRecords khi nộp đơn. Nhân viên y tế đối chiếu tệp gốc và dùng quy trình ghi nhận chỉ số hiện có. Các bản ghi đã nhập trước đây cần được đối chiếu riêng.

## Tác vụ định kỳ

Tác vụ chạy sau khi ứng dụng khởi động một phút, sau đó mỗi năm phút. Tác vụ bù các kỳ còn thiếu, giải phóng giường quá 72 giờ chưa thu đủ và giữ lại giường đã thanh toán đủ. Giường mới được giữ tối đa 72 giờ tính từ lúc quản lý duyệt cho cả bước xác nhận và thanh toán, giới hạn bởi ngày kết thúc kỳ và ngày hết hạn hợp đồng. Khoản đến trễ hoặc đã thu khi hóa đơn bị hủy được chuyển sang đối soát. Hóa đơn kỳ được bảo vệ bằng khóa duy nhất theo hợp đồng và ngày bắt đầu kỳ.

## Kiểm thử

Chạy `mvn test` với JDK 21. Kiểm thử StayDatabaseTest chỉ chạy khi ELDERCARE_DB_NAME có dạng ElderCare_Test_... và cần SQL Server với schema đã nâng cấp, có ít nhất hai giường trống ở hạng giá thấp nhất và một giường trống ở hạng giá cao hơn. Chỉ dùng cơ sở dữ liệu thử riêng vì bài kiểm thử ghi dữ liệu giả, thay đổi bảng giá và chạy tác vụ định kỳ. Không cần tài khoản SePay thật.

