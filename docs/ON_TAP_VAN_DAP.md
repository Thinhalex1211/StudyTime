# Ôn tập vấn đáp StudyTime

## Giới thiệu trong 30 giây

Em xây dựng StudyTime để sinh viên quản lý thời khóa biểu và lịch kiểm tra. Ứng dụng viết bằng Java trong Android Studio, dùng SQLite lưu dữ liệu, RecyclerView hiển thị danh sách và AlarmManager kết hợp thông báo cục bộ để nhắc lịch. Dữ liệu được lưu trên thiết bị và có thể xuất, nhập bản sao lưu JSON.

## Tài khoản và thông báo của bản 3.0

**Bản này lưu gì ở SQLite?** Em lưu hồ sơ và thông tin băm mật khẩu ở bảng `accounts`. Các bảng `courses`, `exams`, `custom_reminders` và `inbox` truy vấn theo `account_id`. Email được dùng như tên đăng nhập trên thiết bị.

**Đổi ảnh đại diện ở đâu?** Bấm vào ảnh hoặc tên trên màn hình chính. Trình chọn ảnh của Android trả về URI ảnh do người dùng chọn. App thu nhỏ ảnh thành bản vuông và lưu trong hồ sơ.

**Lời nhắc khác lịch sử thông báo thế nào?** Lời nhắc là lịch hẹn còn có thể sửa hoặc hủy. Hộp đã nhận lưu những lần app đã xử lý. Xóa một thông báo đã nhận chỉ xóa lịch sử tương ứng.

**Khi đăng xuất còn nhắc không?** App tạm dừng lịch hẹn và ẩn thông báo Android của tài khoản. Lịch, hồ sơ và hộp thông báo được mở lại sau khi đăng nhập.

## Chỉ đúng module và mã nguồn

Module ứng dụng là `app`, được khai báo bằng `include ':app'` trong `settings.gradle`. Mã Java ở `app/src/main/java/com/studytime/app`; giao diện XML ở `app/src/main/res/layout`. `AndroidManifest.xml` khai báo Activity, Receiver và các quyền. Gradle biên dịch và đóng gói ứng dụng thành APK.

## Luồng thêm buổi học

1. MainActivity mở CourseFormActivity.
2. Người dùng nhập tên, thứ, giờ, phòng và thời gian nhắc.
3. Biểu mẫu kiểm tra dữ liệu và cảnh báo nếu trùng giờ.
4. DatabaseHelper.saveCourse() ghi bản ghi vào SQLite và trả về ID.
5. ReminderScheduler đăng ký thời điểm nhắc với hệ thống.
6. Biểu mẫu đóng; MainActivity.onResume() cập nhật danh sách.

Ví dụ: học Java thứ Hai 07:30–09:30, nhắc trước 15 phút thì mốc nhắc là 07:15. Giờ 07:30 được lưu thành 450 phút tính từ đầu ngày.

## Bản đồ chức năng và lớp

| Chức năng | Lớp chính | Điểm cần giải thích |
| --- | --- | --- |
| Lịch tuần, tìm kiếm | MainActivity | Đọc dữ liệu, xem cả tuần hoặc lọc theo ngày, cập nhật RecyclerView |
| Thêm/sửa buổi học | CourseFormActivity | Kiểm tra dữ liệu, cảnh báo trùng, lưu |
| Thêm/sửa kiểm tra | ExamFormActivity | Ngày giờ cụ thể, nhắc trước |
| Danh sách | CourseAdapter, ExamAdapter | Tạo dòng và gắn dữ liệu vào ViewHolder |
| Lưu trữ | DatabaseHelper | SQLiteOpenHelper, CRUD, migration |
| Tính lịch | ScheduleMath, TimeUtils | Tuần, thứ, giờ và tìm kiếm không dấu |
| Hẹn nhắc | ReminderScheduler | AlarmManager và PendingIntent |
| Hiện thông báo | ReminderReceiver | Kiểm tra bản ghi rồi đăng Notification |
| Khôi phục lịch nhắc | SystemReceiver | Đăng ký lại khi có sự kiện hệ thống phù hợp |
| Sao lưu | BackupManager, SettingsActivity | JSON, kiểm tra dữ liệu và transaction |

## Câu hỏi thường gặp và câu trả lời

**Activity là gì?** Thành phần điều khiển một màn hình tương tác. XML mô tả bố cục, Java xử lý hoạt động.

**Vì sao đọc lại dữ liệu ở onResume()?** Khi quay về từ màn hình thêm hoặc sửa, màn hình chính có thể còn tồn tại nên onCreate() không chạy lại. onResume() là nơi ứng dụng hiện tại cập nhật dữ liệu.

**onCreate() của Activity và SQLiteOpenHelper khác nhau thế nào?** Một phương thức khởi tạo màn hình, phương thức kia tạo cấu trúc cơ sở dữ liệu lần đầu.

**Intent là gì?** Đối tượng mô tả yêu cầu thực hiện hành động. Explicit Intent chỉ rõ thành phần đích; Implicit Intent mô tả hành động để hệ thống tìm thành phần phù hợp.

**Vì sao truyền ID khi sửa?** ID xác định đúng bản ghi, kể cả khi nhiều buổi học có cùng tên. Màn hình sửa dùng ID để đọc dữ liệu hiện tại.

**RecyclerView dùng làm gì?** Hiển thị danh sách và tái sử dụng giao diện dòng khi cuộn. Adapter gắn dữ liệu; ViewHolder giữ tham chiếu đến các View của dòng.

**Ba hàm Adapter quan trọng?** onCreateViewHolder() tạo dòng khi cần; onBindViewHolder() gắn dữ liệu; getItemCount() trả về số phần tử.

**Có những bảng nào?** courses chứa buổi học lặp theo tuần; exams chứa lịch kiểm tra có thời điểm cụ thể. Mỗi dòng courses là một buổi học, không phải bảng danh mục môn đã chuẩn hóa riêng.

**CRUD là gì?** Thêm, đọc, cập nhật và xóa dữ liệu.

**ContentValues và Cursor?** ContentValues chứa tên cột và giá trị khi ghi; Cursor cho phép duyệt kết quả truy vấn khi đọc. Cần đóng Cursor sau khi dùng.

**Vì sao lưu giờ thành phút?** Dễ so sánh, sắp xếp và kiểm tra trùng. Ví dụ 07:30 = 7 × 60 + 30 = 450. Lịch kiểm tra lưu thời điểm bằng mili giây vì có ngày cụ thể.

**Cách kiểm tra trùng?** Cùng thứ, khác ID đang sửa, và startA < endB đồng thời endA > startB. Hai buổi nối tiếp đúng tại giờ kết thúc không bị coi là trùng. Ứng dụng cảnh báo và cho phép xác nhận lưu.

**onUpgrade() làm gì?** Nâng cấp cấu trúc khi phiên bản cơ sở dữ liệu tăng. Bản hiện tại thêm cột màu và ghi chú bằng ALTER TABLE, giữ các bản ghi cũ.

**Thông báo được tạo thế nào?** ReminderScheduler đặt AlarmManager bằng PendingIntent. Khi kích hoạt, ReminderReceiver đọc lại dữ liệu và dùng NotificationManager đăng thông báo.

**PendingIntent là gì?** Đối tượng cho phép hệ thống thực hiện hành động mà ứng dụng chuẩn bị trước. Ứng dụng phân biệt từng lịch bằng loại lịch và ID để tránh ghi đè nhầm.

**Sửa hoặc xóa có ảnh hưởng nhắc lịch không?** Khi sửa, alarm mới thay thế alarm cũ có cùng loại và ID. Khi xóa, app hủy alarm tương ứng. Receiver đọc lại bản ghi để kiểm tra giờ và mốc nhắc trước khi gửi.

**Có cần mạng để xem và lưu lịch không?** Không. Các chức năng chính dùng dữ liệu và thông báo cục bộ. Lần đầu build dự án có thể cần mạng để tải công cụ và thư viện.

**Service có phải Thread không?** Không. Service là thành phần Android; Thread là luồng thực thi. Cơ chế nhắc của dự án hiện tại dùng AlarmManager và Receiver, không cần giữ một Service chạy liên tục.

**SQLite khác SharedPreferences và Bundle thế nào?** SQLite lưu danh sách có cấu trúc; SharedPreferences lưu thiết lập nhỏ dạng khóa–giá trị; Bundle lưu trạng thái nhỏ để phục hồi màn hình.

**Xoay màn hình có mất dữ liệu không?** Bản ghi đã lưu nằm trong SQLite. Trạng thái màn hình và bản nháp cần phục hồi qua trạng thái View và Bundle, không chỉ dựa vào biến của Activity.

**Transaction khi nhập sao lưu dùng làm gì?** Bảo đảm thay thế dữ liệu theo một giao dịch. Nếu ghi thất bại, hoàn tác thay đổi thay vì để cơ sở dữ liệu bị thay thế một phần.

**ANR là gì?** Ứng dụng không phản hồi kịp. Tác vụ dài trên luồng giao diện có thể gây tình trạng này. Phần nhập/xuất tệp của ứng dụng sử dụng executor cho công việc nền.

**APK khác mã nguồn thế nào?** APK là bản đóng gói để cài Android; mã nguồn là các tệp Java, XML và cấu hình để phát triển hoặc build lại.

## Giới hạn cần nói đúng

- Lịch lặp hằng tuần; chưa có học kỳ, ngày nghỉ và học bù riêng.
- Buổi học phải nằm trong cùng một ngày.
- Lịch kiểm tra lưu tên môn độc lập, chưa liên kết khóa ngoại với môn học.
- Chưa có tài khoản hoặc đồng bộ giữa nhiều thiết bị.
- Cần kiểm tra thông báo thực tế trên thiết bị, không khẳng định hoạt động chính xác tuyệt đối trong mọi điều kiện.
- Kết quả kiểm thử tự động trong tài liệu không thay thế kiểm thử thiết bị thật.

## Demo khoảng 5 phút

1. Giới thiệu đề tài, công nghệ và chỉ module app.
2. Mở dữ liệu mẫu; chọn ngày, chuyển tuần và trở về hôm nay.
3. Thêm buổi học; thử bỏ trống tên và chọn giờ kết thúc sai để chứng minh kiểm tra đầu vào.
4. Lưu buổi hợp lệ; sửa phòng, tìm kiếm và giới thiệu cảnh báo trùng giờ.
5. Thêm lịch kiểm tra; chuyển bộ lọc sắp tới/đã qua.
6. Trong Cài đặt, bật quyền cần thiết, thử thông báo ngay và thử sau một phút.
7. Xuất sao lưu; chỉ nhập lại khi đã giải thích thao tác thay thế và xác nhận.
8. Nêu giới hạn và hướng phát triển.

## Cách giải thích đoạn code

Trả lời theo thứ tự: mục đích → đầu vào → cách xử lý → kết quả. Ví dụ saveCourse(): nhận Course, kiểm tra giá trị, tạo ContentValues, thêm nếu ID bằng 0 hoặc cập nhật theo ID có sẵn, rồi trả về ID của bản ghi.
