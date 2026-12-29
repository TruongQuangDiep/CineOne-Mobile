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

### Phiên bản công cụ

| Thành phần | Phiên bản/cấu hình |
|---|---|
| JDK chạy Gradle | 21 |
| Gradle | 9.4.1, dùng Gradle Wrapper trong repository |
| Android SDK Platform | Android 37.1, package `platforms;android-37.1` |
| Android SDK Build-Tools | 37.0.0 |
| Android tối thiểu để cài ứng dụng | Android 8.0, API 26 |
| Target SDK | API 36 |

JDK 21 được khai báo trong `gradle/gradle-daemon-jvm.properties`.
Không cần cài Gradle riêng hoặc thay phiên bản Wrapper.

Cần kết nối Internet để tải SDK, JDK và các thư viện trong lần build đầu.

### Cài Android SDK bằng Android Studio

1. Cài Android Studio tương thích với Android Gradle Plugin của dự án.
2. Mở SDK Manager.
3. Bật Show Package Details, cài SDK Platform tương ứng Android 37.1.
4. Trong SDK Tools, cài Android SDK Build-Tools 37.0.0,
   Android SDK Platform-Tools và Android SDK Command-line Tools.
5. Chấp nhận giấy phép của các thành phần được cài.
6. Ghi lại Android SDK Location.

Có thể cài các package bằng `sdkmanager` nếu công cụ đã nằm trong PATH:

```powershell
sdkmanager "platforms;android-37.1" "build-tools;37.0.0" "platform-tools"
sdkmanager --licenses
```

Nếu PowerShell không nhận `sdkmanager`, dùng đường dẫn đầy đủ tới
`cmdline-tools/latest/bin/sdkmanager.bat` bên trong thư mục Android SDK.

### Khai báo đường dẫn SDK trên Windows

Tạo file `local.properties` tại thư mục gốc repository nếu Android Studio
chưa tự tạo. Ví dụ:

```properties
sdk.dir=C:/Users/TEN_NGUOI_DUNG/AppData/Local/Android/Sdk
```

Thay đường dẫn bằng Android SDK Location thực tế của máy.
Dùng dấu `/` như ví dụ để tránh lỗi ký tự escape.

`local.properties` là cấu hình riêng của máy, không commit lên GitHub.

Trong Android Studio, kiểm tra Gradle JDK ở:
Settings → Build, Execution, Deployment → Build Tools → Gradle.
Chọn JDK 21.

Mở thư mục gốc repository và chờ Gradle Sync hoàn tất.

### Kiểm tra cấu hình trước khi build

Chạy tại thư mục gốc repository:

```powershell
java -version
.\gradlew.bat --version
Test-Path .\app\google-services.json
```

`google-services.json` là cấu hình Firebase Android phía client.
Nếu thiếu, cần nhận đúng cấu hình cho application ID `com.example.cineone`
từ người quản lý dự án Firebase; không thay bằng service account của Backend.

Unit test JVM và build APK debug không cần khởi động máy ảo.
Máy ảo hoặc điện thoại chỉ cần khi chạy ứng dụng và kiểm thử thiết bị.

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

### Lưu minh chứng của một lượt kiểm chứng

Chạy tại thư mục gốc repository. Các lệnh sau lưu kết quả ra thư mục riêng
bên ngoài repository:

```powershell
$evidenceDir = Join-Path (Split-Path (Get-Location).Path -Parent) `
    ("CineOne-Mobile-evidence-" + (Get-Date -Format "yyyyMMdd-HHmmss"))
New-Item -ItemType Directory -Path $evidenceDir | Out-Null

Get-Date -Format o | Set-Content "$evidenceDir\environment.txt"
git rev-parse HEAD | Add-Content "$evidenceDir\environment.txt"
git status --short | Add-Content "$evidenceDir\environment.txt"
java -version *>> "$evidenceDir\environment.txt"
.\gradlew.bat --version *>> "$evidenceDir\environment.txt"

.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug `
    --rerun-tasks --no-build-cache --stacktrace `
    *> "$evidenceDir\mobile-test-build.log"
$buildExitCode = $LASTEXITCODE
"ExitCode=$buildExitCode" | Add-Content "$evidenceDir\environment.txt"

if (Test-Path .\app\build\test-results\testDebugUnitTest) {
    Copy-Item .\app\build\test-results\testDebugUnitTest `
        "$evidenceDir\unit-test-xml" -Recurse
}
if (Test-Path .\app\build\reports\tests\testDebugUnitTest) {
    Copy-Item .\app\build\reports\tests\testDebugUnitTest `
        "$evidenceDir\unit-test-html" -Recurse
}

Get-Content "$evidenceDir\mobile-test-build.log" -Tail 40
```

Đối chiếu exit code và nội dung log trước khi kết luận thành công.
Nếu working tree có thay đổi, cần ghi rõ chúng; SHA một mình chưa mô tả
đầy đủ mã nguồn được kiểm thử.

Lượt chạy mới được ghi nhận riêng theo ngày và SHA, không thay thế log
của các lượt chạy trước. Kiểm tra log trước khi chia sẻ để loại bỏ
thông tin bí mật nếu có.

Build APK debug không thay đổi tệp APK release 1.2 đã bàn giao.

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
