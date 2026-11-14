# Đề tài 11 · Ứng dụng quản lý thời khóa biểu và nhắc lịch học cho sinh viên

- **Tên sản phẩm** StudyTime 3.0
- **Công nghệ** Java, Android Studio, SQLite, RecyclerView, Local Notifications
- **Thông tin sinh viên, lớp, giảng viên** Điền theo nhóm thực hiện

## 1. Bài toán và mục tiêu

Sinh viên thường theo dõi lịch học, phòng học và lịch kiểm tra ở nhiều nơi. Việc thay đổi giờ/phòng hoặc quên lịch có thể gây trễ học và ảnh hưởng kết quả học tập. StudyTime tập trung lịch tuần và kiểm tra trong một ứng dụng cục bộ, đồng thời gửi thông báo nhắc trước thời điểm đã chọn.

Mục tiêu của phiên bản: thao tác nhanh, xem lịch rõ ràng, dữ liệu không mất khi đóng ứng dụng, nhắc lịch không phụ thuộc Activity đang hiển thị và có khả năng giải thích mã nguồn trong môn lập trình Android.

## 2. Phạm vi và đối tượng

Người dùng là sinh viên dùng Android từ phiên bản 8.0. Một thiết bị có thể tạo nhiều tài khoản cục bộ. Mỗi tài khoản có hồ sơ, dữ liệu thời khóa biểu, lời nhắc và hộp thông báo riêng. Mỗi buổi học lặp hằng tuần. Lịch kiểm tra và nhắc riêng có một thời điểm cụ thể.

Bản 3.0 dùng tài khoản SQLite trên thiết bị. Đồng bộ nhiều máy và đặt lại mật khẩu qua email cần dịch vụ tài khoản riêng.

## 3. Yêu cầu chức năng

| Mã | Yêu cầu | Thành phần đáp ứng |
| --- | --- | --- |
| F01 | Thêm, chỉnh sửa, xóa buổi học | CourseFormActivity, DatabaseHelper |
| F02 | Quản lý tên/mã môn, giảng viên, phòng, thứ, giờ | Course và bảng courses |
| F03 | Xem theo tuần và ngày | MainActivity, ScheduleMath |
| F04 | Theo dõi bài kiểm tra/thi | ExamFormActivity, ExamAdapter |
| F05 | Nhận nhắc lịch học lặp và kiểm tra một lần | ReminderScheduler, ReminderReceiver |
| F06 | Tìm kiếm không dấu | TimeUtils.normalize, các tab danh sách |
| F07 | Phát hiện giờ học trùng | DatabaseHelper.hasOverlap |
| F08 | Phân biệt kiểm tra đã qua/sắp tới | MainActivity, ExamAdapter |
| F09 | Bật/tắt, cấp quyền, thử thông báo | SettingsActivity |
| F10 | Sao lưu/khôi phục cục bộ | BackupManager và Storage Access Framework |
| F11 | Giữ dữ liệu cũ khi nâng cấp | SQLiteOpenHelper.onUpgrade |
| F12 | Giữ bản nháp và xác nhận bỏ thay đổi | Các Activity biểu mẫu |
| F13 | Đăng ký, đăng nhập, đổi mật khẩu, đăng xuất | AuthActivity, AccountStore, AccountSession |
| F14 | Tên hiển thị và ảnh đại diện | ProfileActivity, AvatarImage |
| F15 | Thêm, sửa, xóa lời nhắc riêng | InboxActivity, ReminderFormActivity |
| F16 | Lịch sử thông báo, đã đọc và xóa | InboxActivity, ReminderReceiver |

## 4. Yêu cầu phi chức năng

- Chạy offline; dữ liệu nằm trong vùng riêng của ứng dụng, không yêu cầu quyền Internet khi chạy.
- Dùng truy vấn có tham số và ContentValues, không ghép dữ liệu người dùng vào câu lệnh SQL.
- Không xin quyền đọc/ghi toàn bộ bộ nhớ. Người dùng chủ động chọn tệp sao lưu.
- Thao tác thay thế dữ liệu dùng giao dịch, không xóa dữ liệu cũ trước khi kiểm tra tệp.
- Có phản hồi cho biểu mẫu sai, danh sách trống và quyền bị từ chối.
- Giao diện XML tiếng Việt, biểu tượng vector, mục bấm có mô tả trợ năng; insets tránh thanh hệ thống/bàn phím.
- Không tự xin quyền thông báo ngay khi mở lần đầu. Người dùng bật trong phần Cài đặt.
- Công việc đọc/ghi tệp và khôi phục sao lưu chạy ở luồng nền.

## 5. Kiến trúc

Ứng dụng dùng cấu trúc Activity + Adapter + lớp truy cập dữ liệu. Đây là cách tổ chức gọn phù hợp phạm vi học phần; không gọi là MVVM vì phiên bản này không có ViewModel hay LiveData.

```mermaid
flowchart TD
    A["Activity / biểu mẫu"] --> B["DatabaseHelper"]
    A --> C["RecyclerView Adapter"]
    B --> D["SQLite"]
    A --> E["ReminderScheduler"]
    E --> F["AlarmManager"]
    F --> G["ReminderReceiver"]
    G --> H["NotificationManager"]
    G --> E
    I["SystemReceiver"] --> E
    A --> J["BackupManager"]
    J --> B
```

`ScheduleMath` tính thời điểm theo lịch địa phương và có thể kiểm thử bằng JUnit không cần Activity. `TimeUtils` định dạng và chuẩn hóa tiếng Việt. `BaseActivity` xử lý phần hiển thị tránh thanh hệ thống, dùng chung cho các màn hình.

## 6. Thiết kế cơ sở dữ liệu

Tên tệp: `studytime.db`. Schema hiện tại là **3**. SQLiteOpenHelper tự tạo dữ liệu khi chạy lần đầu.

### 6.1 Bảng courses

Mỗi bản ghi là một buổi học lặp hàng tuần. Một môn nhiều buổi được biểu diễn bằng nhiều bản ghi. Khóa `id` chỉ dùng nội bộ, không nhập từ người dùng.

| Cột | Kiểu | Ý nghĩa |
| --- | --- | --- |
| id | INTEGER PRIMARY KEY AUTOINCREMENT | ID buổi học |
| title | TEXT NOT NULL | Tên môn, bắt buộc, tối đa 120 ký tự |
| code | TEXT NOT NULL DEFAULT '' | Mã môn, tối đa 30 ký tự |
| teacher | TEXT NOT NULL DEFAULT '' | Giảng viên, tối đa 100 ký tự |
| room | TEXT NOT NULL DEFAULT '' | Phòng, tối đa 80 ký tự |
| day | INTEGER NOT NULL | 1 = Thứ Hai, …, 7 = Chủ Nhật |
| start_min | INTEGER NOT NULL | Số phút từ 00:00, 0–1439 |
| end_min | INTEGER NOT NULL | Lớn hơn start_min, không quá 1439 |
| remind_min | INTEGER NOT NULL | -1 tắt, 0 đúng giờ, số dương nhắc trước |
| color | INTEGER NOT NULL DEFAULT 0 | Chỉ số bảng màu 0–4 |
| note | TEXT NOT NULL DEFAULT '' | Ghi chú, tối đa 1.000 ký tự |

Index `courses_day_time(day, start_min)` phục vụ hiển thị theo ngày và thứ tự thời gian.

### 6.2 Bảng exams

| Cột | Kiểu | Ý nghĩa |
| --- | --- | --- |
| id | INTEGER PRIMARY KEY AUTOINCREMENT | ID kiểm tra |
| title | TEXT NOT NULL | Tên bài kiểm tra, tối đa 120 ký tự |
| course | TEXT NOT NULL DEFAULT '' | Tên môn, tối đa 120 ký tự |
| room | TEXT NOT NULL DEFAULT '' | Phòng kiểm tra, tối đa 80 ký tự |
| note | TEXT NOT NULL DEFAULT '' | Nội dung ôn tập, tối đa 1.000 ký tự |
| at_ms | INTEGER NOT NULL | Thời điểm Unix milliseconds |
| remind_min | INTEGER NOT NULL | Số phút nhắc trước, -1 là tắt |

Index `exams_time(at_ms)` phục vụ sắp xếp thời gian. Hai bảng độc lập; `exams.course` là tên môn lưu tại thời điểm tạo, không phải khóa ngoại. Nhờ đó xóa buổi học không xóa lịch kiểm tra. Đánh đổi: đổi tên một buổi không tự đổi tên trong kiểm tra cũ.

### 6.3 Bảng tài khoản, nhắc riêng và thông báo

`accounts` lưu email duy nhất, tên, salt, giá trị băm PBKDF2-HMAC-SHA256 và avatar thu nhỏ. Các truy vấn `courses`, `exams`, `custom_reminders` và `inbox` lọc theo `account_id`. Nhắc riêng chứa tiêu đề, ghi chú và thời điểm hẹn. Hộp thông báo chứa tiêu đề, nội dung, thời điểm nhận và trạng thái đã đọc.

### 6.4 Nâng cấp dữ liệu

Từ schema 1, app thêm `color` và `note` nếu cần. Bản 3 bổ sung `account_id`, giữ dữ liệu cũ ở ID 0 đến khi tài khoản đầu tiên được tạo. Việc tạo tài khoản và chuyển lịch vào tài khoản đó diễn ra trong một giao dịch SQLite.

## 7. Luồng sử dụng

### 7.1 Thêm và sửa buổi học

Người dùng nhập thông tin, chọn ngày/giờ, màu và mốc nhắc. Tên trống bị chặn ngay tại trường; thời gian không hợp lệ có thông báo sửa lại. Nếu bị trùng, app cho phép quay lại sửa hoặc xác nhận vẫn lưu, vì thực tế có thể có lịch tự học/song song.

Hai khoảng thời gian A và B trùng khi:

`startA < endB && endA > startB`

Hai buổi liên tiếp `07:00–09:00` và `09:00–11:00` không trùng. Khi chỉnh sửa, truy vấn loại ID hiện tại khỏi phép so sánh.

Sau khi ghi SQLite thành công, app cập nhật alarm theo buổi vừa lưu và trở về danh sách. Khi người dùng xác nhận xóa, ứng dụng xóa bản ghi, hủy alarm và dọn thông báo tương ứng.

### 7.2 Lịch tuần

Lấy Thứ Hai lúc 00:00 làm mốc tuần, cộng 0–6 ngày để có các ô ngày. Mỗi lần chuyển tuần, app cộng hoặc trừ 7 ngày lịch. Chạm một ô để lọc theo ngày và sắp theo giờ bắt đầu. Nút **Cả tuần** hiển thị toàn bộ buổi học theo thứ và giờ, kèm ngày cụ thể trên từng thẻ. Thẻ tổng quan ưu tiên buổi đang diễn ra, sau đó đến buổi tiếp theo. Lịch hằng tuần được dùng chung cho các tuần.

### 7.3 Lịch kiểm tra

Tên môn có gợi ý từ các buổi học đã tạo, đồng thời cho phép nhập tự do. Sắp tới/đã qua dựa trên thời điểm bắt đầu. Lịch quá khứ được phép lưu sau xác nhận, không gửi nhắc. Ghi chú hỗ trợ nội dung ôn tập.

## 8. Thiết kế nhắc lịch

### 8.1 Các thành phần

- `AlarmManager`: đăng ký báo thức với hệ điều hành.
- `PendingIntent`: có URI riêng `studytime://alarm/{kind}/{id}`; ID trùng giữa bảng courses và exams vẫn không đụng nhau.
- `ReminderReceiver` kiểm tra tài khoản và lịch hiện tại, ghi lại lời nhắc trong hộp thông báo và gửi thông báo Android khi có quyền.
- `SystemReceiver`: đặt lại nhắc sau boot, thay đổi giờ/múi giờ, cập nhật app và cấp quyền báo thức chính xác.
- `SharedPreferences reminder_delivery` lưu thời điểm đã thông báo để tránh nhắc trùng buổi học hoặc bài kiểm tra khi mở lại ứng dụng.

### 8.2 Thuật toán tuần kế tiếp

1. Tìm lần học gần nhất chưa kết thúc theo lịch địa phương.
2. Nếu lần học đã được xử lý, chuyển sang lần tiếp theo.
3. Trừ số phút nhắc trước từ giờ bắt đầu. Nếu mốc này đã qua, gửi nhắc bù trong lần lên lịch lại.
4. Sau khi xử lý alarm, đăng ký lời nhắc cho lần học kế tiếp.

Không cộng một số milliseconds cố định tương đương 7 ngày; cách đó sai khi múi giờ có đổi giờ mùa hè. Nhắc trước có thể nằm ở ngày trước buổi học, kể cả Chủ Nhật trước buổi Thứ Hai sát 00:00. Khi giờ địa phương không tồn tại ở bước chuyển DST, Calendar chuẩn hóa; tuần kế sau được đặt lại giờ yêu cầu.

### 8.3 Quyền và giới hạn

Android 13+ cần POST_NOTIFICATIONS. Android 12+ kiểm tra canScheduleExactAlarms trước khi đặt lịch chính xác. Không có quyền thì dùng setAndAllowWhileIdle, không crash vì gọi API đòi quyền. Trạng thái quyền được kiểm tra lại khi quay về từ Settings.

Force stop do hệ điều hành chặn nhắc cho đến khi người dùng mở lại ứng dụng. Chế độ tiết kiệm pin, Doze và tùy biến hãng có thể trì hoãn alarm. Bản build/test JVM không chứng minh được hành vi pin và nhắc trên mọi thiết bị; cần kiểm tra thật theo danh sách trong tài liệu kiểm thử.

## 9. Sao lưu và bảo toàn dữ liệu

JSON có tên ứng dụng và version. Tệp nhập được giới hạn dung lượng, tổng số bản ghi và độ dài trường. Toàn bộ bản ghi phải hợp lệ trước khi hiện hộp thoại xác nhận thay thế.

Quá trình thay thế dùng beginTransaction → xóa/chèn dữ liệu mới → setTransactionSuccessful → endTransaction. Nếu lỗi khi chèn, SQLite rollback. Chỉ sau commit mới hủy alarm cũ và đăng ký alarm theo dữ liệu mới. ID không nhập từ JSON; SQLite tạo ID mới. Bản sao lưu không mã hóa và do người dùng tự chọn nơi lưu.

## 10. Giao diện và trải nghiệm

- Nền sáng, màu tím chủ đạo, xanh ngọc cho kiểm tra sắp tới; mỗi buổi có một màu ổn định.
- Thanh điều hướng ba tab: Lịch tuần, Môn học, Kiểm tra.
- Thẻ buổi học có trục giờ bắt đầu/kết thúc và trạng thái hôm nay.
- Biểu mẫu dùng ScrollView để nhập trên máy nhỏ và khi mở bàn phím.
- Nội dung tĩnh nằm trong strings.xml; icon là vector Android.
- Bản nháp văn bản dùng cơ chế lưu View state; ngày/giờ chọn được lưu riêng vào Bundle.
- Khi quay lại mà còn thay đổi chưa lưu, người dùng được chọn tiếp tục nhập hoặc bỏ thay đổi.
- Máy thấp/ngang ẩn thẻ tổng quan để dành chỗ cho danh sách.

Ảnh ở `docs/screenshots` dùng dữ liệu minh họa. Tệp README trong thư mục ảnh ghi rõ nguồn của từng nhóm ảnh.

## 11. Kiểm thử và đánh giá

Kiểm thử đã được triển khai trong mã nguồn bằng JUnit và Robolectric. Chúng bao phủ phép tính ngày, CRUD SQLite thật trong môi trường Robolectric, nâng cấp schema, rollback, nhận dạng alarm, tìm kiếm và tạo lại Activity. Kết quả cụ thể cùng phiên bản build nằm trong `KIEM_THU.md`, tránh nhầm giữa kiểm tra đã chạy và kịch bản cần thao tác trên thiết bị.

Mức độ đáp ứng: đầy đủ các nhóm chức năng cốt lõi của đề bài, có thêm tìm kiếm, cảnh báo trùng, sao lưu, dữ liệu mẫu và kiểm thử. Điểm cần tiếp tục xác minh là hành vi thông báo trong Doze, sau reboot và trên từng dòng điện thoại.

## 12. Hướng phát triển

Tách Subject và Session thành quan hệ một-nhiều; thêm Semester và lịch nghỉ; sử dụng Room/ViewModel cho truy cập dữ liệu lớn; bổ sung kiểm thử instrumentation trên nhiều API; đồng bộ lịch theo tài khoản; lịch lưới tuần và xuất ICS. Các hướng này là đề xuất, chưa được triển khai trong bản hiện tại.

## 13. Tài liệu tham khảo

1. Android Developers: https://developer.android.com/build/releases/agp-8-13-0-release-notes
2. SQLiteOpenHelper: https://developer.android.com/reference/android/database/sqlite/SQLiteOpenHelper
3. RecyclerView: https://developer.android.com/develop/ui/views/layout/recyclerview
4. Schedule alarms: https://developer.android.com/develop/background-work/services/alarms
5. Exact alarms Android 14: https://developer.android.com/about/versions/14/changes/schedule-exact-alarms
6. Notification permission: https://developer.android.com/develop/ui/views/notifications/notification-permission
7. Robolectric: https://robolectric.org/
8. *Tài liệu Lập trình Android cơ bản*, FPT Polytechnic, 2014. Mục 5.5 về thông báo, chương 9 về lưu trữ và chương 13 về BroadcastReceiver.
9. Mark L. Murphy, *Android Programming Tutorials*, bản 3.1, 2011. Các phần SQLiteOpenHelper, A Subtle Notification và Now, Your Friends Are Alarmed.
