# CineOne — Android

Ứng dụng Android hỗ trợ tìm phim, tra cứu suất chiếu đa hãng và đặt vé trong phạm vi đồ án CineOne.

Repository Backend/Web Admin:
https://github.com/TruongQuangDiep/CineOne-Admin

## Thành viên

| Họ và tên | MSSV | Vai trò |
|---|---|---|
| Trần Trí Tình | 23110341 | Nhóm trưởng |
| Trương Quang Điệp | 23110205 | Thành viên |

## Công nghệ

- Kotlin và Jetpack Compose.
- Kiến trúc MVVM.
- Ktor Client và Kotlinx Serialization để giao tiếp REST API.
- Firebase Firestore để theo dõi trạng thái giữ ghế thời gian thực.
- Firebase Cloud Messaging.
- Gradle Wrapper.

## Chức năng chính

- Đăng ký, đăng nhập và quản lý tài khoản.
- Tra cứu phim, rạp và suất chiếu.
- Tìm kiếm bằng ngôn ngữ tự nhiên, duy trì tiêu chí hội thoại.
- Hỏi đáp và tóm tắt đánh giá phim.
- Chọn ghế, F&B, áp dụng voucher và thanh toán.
- Quản lý vé điện tử, đánh giá và gửi yêu cầu hỗ trợ.

Dữ liệu phim được Backend khai thác từ TMDB. Dữ liệu rạp, suất chiếu, ghế và F&B của sáu hãng trong phạm vi đồ án được mô phỏng, không phải tích hợp đặt vé thương mại chính thức.

## Cấu hình phiên bản

| Thuộc tính | Giá trị |
|---|---|
| Application ID | `com.example.cineone` |
| Version name | `1.2` |
| Version code | `3` |
| Android tối thiểu | Android 8.0, API 26 |
| Target SDK | API 36 |
| Compile SDK | API 37, minor API 1 |

Thông số được cấu hình trong `app/build.gradle.kts`.

## Chuẩn bị môi trường

- Android Studio hỗ trợ cấu hình Android Gradle Plugin của dự án.
- JDK 21.
- Android SDK theo cấu hình Gradle.
- Máy ảo hoặc thiết bị Android API 26 trở lên.
- Kết nối Internet để tải thư viện và truy cập Backend.

Mở thư mục gốc repository bằng Android Studio và chờ Gradle Sync hoàn tất.

`local.properties` chứa đường dẫn Android SDK riêng trên máy và không được commit.

## Cấu hình Backend

File cấu hình:

```text
app/src/main/java/com/example/cineone/core/network/ApiConfig.kt
```

Cấu hình hiện tại:

```kotlin
private const val USE_ONLINE = true
```

Backend online:

```text
https://cineone-admin.diepgeminibot.workers.dev
```

Khi chạy Backend trên máy phát triển, đổi `USE_ONLINE` thành `false` và kiểm tra địa chỉ tương ứng:

- Android Emulator: `http://10.0.2.2:8080`.
- Thiết bị thật: dùng địa chỉ IP của máy chạy Backend, cùng mạng với thiết bị.

Không dùng địa chỉ localhost của điện thoại để trỏ tới Backend trên máy tính.

## Firebase

Cấu hình Firebase Android nằm tại:

```text
app/google-services.json
```

Đây là cấu hình ứng dụng phía client, khác với JSON service account của Firebase Admin.

Không đưa Firebase Admin private key, khóa ký JWT của Backend, khóa payOS hoặc mật khẩu dịch vụ vào ứng dụng Android.

Quyền truy cập dữ liệu Firestore được kiểm soát bằng Security Rules. Khóa API phía client không thay thế cơ chế phân quyền dữ liệu.

## Chạy và kiểm thử

Các lệnh PowerShell sau chạy tại thư mục gốc repository.

### Chạy unit test

```powershell
.\gradlew.bat :app:testDebugUnitTest
```

Báo cáo HTML:

```text
app/build/reports/tests/testDebugUnitTest/index.html
```

### Build APK debug

```powershell
.\gradlew.bat :app:assembleDebug
```

APK mặc định:

```text
app/build/outputs/apk/debug/app-debug.apk
```

Có thể chạy unit test và build debug trong một lệnh:

```powershell
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug
```

### Kiểm thử trên thiết bị hoặc máy ảo

Kết nối thiết bị hoặc khởi động máy ảo, sau đó chạy:

```powershell
.\gradlew.bat :app:connectedDebugAndroidTest
```

Lệnh này chạy các bài kiểm thử trong `app/src/androidTest/`, khác với unit test chạy trên máy phát triển.

### Kiểm tra thủ công APK bàn giao

Cài đúng APK release sẽ bàn giao rồi kiểm tra:

1. Đăng nhập và truy cập dữ liệu từ Backend online.
2. Tìm phim, chọn rạp và suất chiếu.
3. Tìm kiếm bằng AI và điều chỉnh tiêu chí hội thoại.
4. Chọn, bỏ chọn và giữ ghế.
5. Chọn F&B và áp dụng voucher.
6. Tạo thanh toán, hủy thanh toán và kiểm tra giải phóng ghế.
7. Thanh toán thành công, nhận vé và xem lại thông tin vé.

Unit test hoặc build thành công không thay thế kiểm tra thực tế APK release.

## Xuất APK release có ký

Hiện tại APK release được ký và xuất thủ công bằng Android Studio:

1. Kiểm tra phiên bản trong `app/build.gradle.kts`.
2. Chạy unit test và build debug.
3. Chọn Build → Generate Signed App Bundle / APK.
4. Chọn APK.
5. Chọn keystore và alias đã dùng cho phiên bản phát hành trước.
6. Chọn biến thể release và thư mục xuất.
7. Chờ build hoàn tất, dùng Locate để lấy APK.
8. Cài APK vừa xuất và kiểm tra trước khi bàn giao.

Tên file bàn giao đề xuất:

```text
CineOne-v1.2.apk
```

Để cập nhật lên bản release đã cài, cần giữ cùng Application ID và khóa ký, đồng thời tăng version code.

Keystore và mật khẩu ký được lưu riêng, không đưa vào repository. Không tạo khóa ký mới cho mỗi lần xuất APK.

Project chưa cấu hình ký release tự động trong Gradle; chạy `assembleRelease` đơn thuần không bảo đảm tạo APK đã ký bằng khóa phát hành của nhóm.

## CI/CD

Repository Mobile đã có pipeline CI chạy trên GitHub Actions (`.github/workflows/android-ci.yml`).

## Quy trình đóng góp

1. Cập nhật main trước khi tạo nhánh.
2. Sửa mã nguồn trên nhánh riêng.
3. Chạy các kiểm thử liên quan.
4. Push nhánh và tạo pull request.
5. Thành viên còn lại review trước khi merge.
6. Xuất APK từ phiên bản mã nguồn đã được thống nhất.

Không commit mật khẩu, keystore hoặc cấu hình riêng của máy phát triển.

## CI Mobile trên GitHub Actions

Workflow: `.github/workflows/android-ci.yml`.

Pipeline chạy khi push, tạo/cập nhật Pull Request vào `main`
hoặc kích hoạt thủ công trên GitHub Actions.

Các bước chính:

- Chuẩn bị JDK 21 và Android SDK theo cấu hình dự án.
- Chạy `:app:testDebugUnitTest`.
- Build APK debug bằng `:app:assembleDebug`.
- Lưu báo cáo unit test và APK debug trong Artifacts, giữ 7 ngày.

Pipeline hiện chưa chạy Android Lint, kiểm thử giao diện trên
máy ảo hoặc tự ký/phát hành APK release.

Bản APK release 1.2 đã bàn giao được giữ nguyên.