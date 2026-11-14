# StudyTime 3.0

Ứng dụng Android giúp sinh viên quản lý thời khóa biểu, kiểm tra và lời nhắc cá nhân. Gói dự án dùng **Java 17, SQLite, RecyclerView, AlarmManager** và **NotificationManager**.

## Mở trong Android Studio

1. Giải nén ZIP. Trong Android Studio chọn **Open** và mở thư mục `StudyTime` chứa `settings.gradle`.
2. Chờ **Gradle Sync**. Dự án dùng Android SDK Platform 35, Build Tools 35.0.0, Android Gradle Plugin 8.13.0 và Gradle Wrapper 8.13. Chọn Gradle JDK 17 hoặc JDK tương thích đi kèm Android Studio.
3. Mở **Device Manager**. Chọn máy ảo Android 15 (API 35) đã tạo, chờ màn hình chính Android, rồi chọn cấu hình **app** và bấm **Run ▶**. Ứng dụng hỗ trợ từ Android 8.0 (API 26).
4. Chọn **Chưa có tài khoản? Đăng ký**, nhập tên, địa chỉ email và mật khẩu từ 8 ký tự. Sau khi tạo, tên xuất hiện trên trang chính.
5. Chọn **Khám phá với dữ liệu mẫu** để xem 6 buổi học và 2 lịch kiểm tra. Chạm **Cả tuần** để xem toàn bộ buổi học.

Lần đồng bộ Gradle đầu tiên cần Internet để tải thư viện. Tài khoản và dữ liệu của StudyTime hoạt động cục bộ, dùng được ngoại tuyến.

## Thao tác trong app

| Nơi mở | Thao tác |
| --- | --- |
| Tên hoặc avatar ở đầu trang | Sửa tên, chọn hoặc xóa ảnh đại diện, đổi mật khẩu, đăng xuất |
| Lịch tuần | Xem một ngày hoặc cả tuần, chuyển tuần, trở về Hôm nay |
| Môn học | Thêm, sửa, xóa, sao chép buổi học; tìm theo tên/mã/giảng viên/phòng |
| Kiểm tra | Thêm, sửa, xóa; xem lịch sắp tới, lịch đã qua và tất cả |
| Chuông → Lời nhắc | Thêm lời nhắc riêng theo ngày giờ; chạm để sửa hoặc mở **⋮** để xóa |
| Chuông → Đã nhận | Xem nội dung, đánh dấu đã đọc, mở lịch liên quan và xóa thông báo |
| Cài đặt | Cấp quyền thông báo, thử nhắc, bật/tắt nhắc, xuất hoặc nhập bản sao lưu |

Mỗi dòng trong lịch học là một **buổi lặp hằng tuần**. Nếu một môn học nhiều ngày, lưu từng buổi hoặc dùng **Thêm buổi tương tự**. Lịch kiểm tra và lời nhắc riêng có thời điểm cụ thể. Xóa buổi học không làm mất lịch kiểm tra của môn đó.

## Thử thông báo Android

1. Trong StudyTime chọn **⚙ → Bật nhắc lịch → Cho phép thông báo** và chấp thuận hộp thoại hệ thống nếu có.
2. Với Android 12 trở lên, vào **Cho phép nhắc đúng giờ** và bật **Báo thức và lời nhắc** cho StudyTime. Quyền này giúp Android hẹn chính xác; nếu chưa cấp, hệ thống có thể gửi chậm.
3. Chọn **Gửi thông báo ngay** để kiểm tra quyền hiển thị. Vuốt thanh trạng thái của máy ảo xuống để xem.
4. Chọn **Nhắc thử sau 1 phút** rồi bấm **Home** trên máy ảo. Thông báo xuất hiện ở thanh thông báo và trong **Chuông → Đã nhận**.
5. Trong một buổi học, chọn số phút tại **Nhắc trước giờ học** và lưu. Với một việc riêng, vào **Chuông → Thêm lời nhắc** rồi chọn thời điểm tương lai.

Nếu Android chặn quyền hiển thị, lời nhắc đến hạn vẫn được ghi ở **Đã nhận**. Khi đăng xuất, lời nhắc tạm dừng cho đến khi đăng nhập lại. Sau khi dùng **Buộc dừng** trong cài đặt Android, mở StudyTime để khôi phục lịch hẹn. Hẹn lại sau khởi động máy, đổi giờ/múi giờ hoặc cấp quyền được xử lý qua `SystemReceiver`.

## Dữ liệu, hồ sơ và sao lưu

SQLite lưu trong vùng dữ liệu riêng của app với tệp `studytime.db`. Trong Android Studio, mở **View → Tool Windows → App Inspection → Database Inspector**, chọn tiến trình `com.studytime.app` trong khi app đang chạy.

| Bảng | Nội dung |
| --- | --- |
| `accounts` | Tên, email dùng để đăng nhập trên thiết bị, ảnh đại diện đã thu nhỏ và thông tin băm mật khẩu |
| `courses` | Buổi học hằng tuần |
| `exams` | Lịch kiểm tra |
| `custom_reminders` | Lời nhắc riêng một lần |
| `inbox` | Nội dung đã nhận và trạng thái đọc |

Mật khẩu dùng PBKDF2-HMAC-SHA256 với salt ngẫu nhiên. StudyTime dùng email làm tên đăng nhập cục bộ. Tài khoản của một máy ảo không tự xuất hiện trên máy ảo khác. Firebase, xác minh email, đặt lại mật khẩu qua email và đồng bộ nhiều thiết bị nằm ngoài bản này.

**Nâng cấp từ 2.1 trên cùng máy ảo.** Khi Android Studio chạy đè với cùng chữ ký debug, tài khoản đầu tiên trên bản 3.0 nhận lịch học và lịch kiểm tra đã lưu. Các tài khoản tạo sau có dữ liệu riêng. Nếu Android Studio báo chữ ký APK không khớp, hãy xuất lịch JSON trong bản cũ trước khi gỡ ứng dụng.

**Di chuyển lịch sang máy ảo khác.** Xuất JSON trong **Cài đặt → Xuất bản sao lưu**, rồi nhập bằng tài khoản đích. Tệp gồm buổi học, kiểm tra và lời nhắc, giới hạn nhập 2 MB hoặc tổng 3.000 mục. Bản 3.0 đọc được định dạng JSON của 2.1. Ảnh đại diện, mật khẩu và lịch sử thông báo nằm trong dữ liệu riêng của app.

## Kiểm thử trong Android Studio

Trong Terminal ở thư mục `StudyTime`, chạy:

```powershell
.\gradlew.bat assembleDebug testDebugUnitTest lintDebug
```

Trên macOS/Linux, dùng `./gradlew assembleDebug testDebugUnitTest lintDebug`. Kết quả chạy, bài kiểm thử và phạm vi xác minh nằm trong [Kiểm thử](docs/KIEM_THU.md). Ảnh giao diện nằm ở `docs/screenshots`. Kịch bản bảo vệ nằm ở `docs/KICH_BAN_DEMO.md`.

| Mã | Vai trò |
| --- | --- |
| `AuthActivity`, `AccountStore`, `AccountSession` | Đăng ký, đăng nhập và giữ phiên tài khoản |
| `ProfileActivity`, `AvatarImage` | Hồ sơ, ảnh đại diện, đổi mật khẩu |
| `DatabaseHelper`, `BackupManager` | SQLite theo tài khoản và sao lưu lịch |
| `MainActivity`, `CourseFormActivity`, `ExamFormActivity` | Lịch tuần, môn học và kiểm tra |
| `InboxActivity`, `ReminderFormActivity` | Thông báo đã nhận và quản lý lời nhắc riêng |
| `ReminderScheduler`, `ReminderReceiver`, `SystemReceiver` | Đặt, hủy, nhận và khôi phục báo thức Android |

## Tài liệu tham khảo

- [Database Inspector](https://developer.android.com/studio/inspect/database)
- [Quyền thông báo](https://developer.android.com/develop/ui/compose/notifications/notification-permission)
- [Đặt báo thức](https://developer.android.com/develop/background-work/services/alarms)
- [Android Photo Picker](https://developer.android.com/training/data-storage/shared/photo-picker)
- [Khuyến nghị lưu mật khẩu của OWASP](https://cheatsheetseries.owasp.org/cheatsheets/Password_Storage_Cheat_Sheet.html)
