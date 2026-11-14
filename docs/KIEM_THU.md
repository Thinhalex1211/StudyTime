# Kiểm thử StudyTime 3.0

Ngày xác minh **14/11/2026**, giờ Việt Nam. Dự án dùng Java 17, Android Gradle Plugin 8.13.0, Gradle 8.13 và Android SDK 35.

## Kết quả tự động

| Hạng mục | Kết quả |
| --- | --- |
| Biên dịch `assembleDebug` | Thành công |
| Kiểm thử `testDebugUnitTest` | 46/46 đạt |
| Phân tích `lintDebug` | 0 lỗi. 3 cảnh báo về phiên bản SDK và Robolectric |
| Android hỗ trợ từ | Android 8.0 (API 26) |

| Nhóm kiểm thử | Số ca | Nội dung |
| --- | --- | --- |
| AccountFlowTest | 4 | Đăng ký, đăng nhập đúng và sai, giữ phiên, chuyển lịch cũ, tách tài khoản, lưu avatar, đổi mật khẩu |
| ActivityTest | 6 | Lịch tuần, tìm kiếm, bộ lọc kiểm tra, giữ bản nháp và mở cài đặt |
| InboxFlowTest | 4 | Tạo/sửa lời nhắc, chống gửi trùng, đã đọc và xóa thông báo, hủy alarm khi đăng xuất |
| ModernAndroidTest | 3 | Mở màn hình chính trên API 35 và xử lý khi quyền thông báo hoặc báo thức bị từ chối |
| ReminderTest | 7 | Hẹn nhắc lặp theo tuần, cập nhật, tắt, tránh trùng và tránh alarm của lịch cũ |
| RepositoryTest | 9 | SQLite CRUD, dữ liệu mẫu, nâng cấp schema, nhập xuất JSON và rollback |
| ScheduleMathTest | 13 | Mốc tuần, giờ địa phương, thời gian đầu/cuối năm và trùng giờ |

Các ca trên chạy với JUnit/Robolectric. Xem `KET_QUA_TU_DONG.json` để biết tên từng ca và cảnh báo Lint.

## Chạy thử trên Android Emulator

Đã chạy trên **Android Emulator API 28**. Thông báo thử theo giờ được xác nhận khi ứng dụng ở nền sau thao tác Home.

- Đăng ký bằng giao diện và thấy tên trên trang chính.
- Đọc và lưu ảnh đại diện từ URI, xác nhận ảnh hiện lại trên màn hình chính.
- Tạo lời nhắc từ form và kiểm tra bản ghi SQLite.
- Android hiển thị thông báo thử ngay khi bấm nút.
- Nhận thông báo Android sau 1 phút khi app ở nền.
- Tìm thấy thông báo gửi ngay và gửi sau trong hộp thông báo.

Luồng chọn ảnh được thử từ bước app nhận URI đến lúc ảnh hiện trên trang chính. Kiểm thử API 35 chạy qua Robolectric.

## Thử trên máy ảo của bạn

1. Tạo tài khoản, đóng và mở lại app, đổi tên và đăng xuất/đăng nhập lại.
2. Chọn ảnh từ trình chọn ảnh hệ thống, lưu và kiểm tra ảnh trên trang chính.
3. Tạo tài khoản thứ hai để đối chiếu dữ liệu SQLite riêng theo từng tài khoản.
4. Thêm, sửa và xóa buổi học, bài kiểm tra và lời nhắc.
5. Trên Android 15, cấp quyền thông báo và báo thức, chọn nhắc thử một phút rồi bấm Home. Dùng chuông để xem hoặc xóa thông báo đã nhận.
6. Nếu nâng cấp trên cùng máy ảo, kiểm tra lịch cũ sau khi tạo tài khoản đầu tiên. Thử nhập JSON từ bản 2.1 nếu chuyển sang máy ảo mới.
