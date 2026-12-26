# JARVIS Android 0.1

**Hệ thống Trợ lý AI Cá nhân & Trung tâm Điều khiển Điện thoại Android** lấy cảm hứng từ giao diện HUD Hologram tương lai.

![Giao diện Main HUD JARVIS Android 0.1](docs/hud-preview.svg)

---

## 1. Giới thiệu

**JARVIS Android 0.1** (`com.jarvis.android`) không phải là một ứng dụng chatbot thông thường. Đây là hệ thống điều phối AI cá nhân kết hợp điều khiển phần cứng/hệ thống Android trong phạm vi quyền hợp pháp của hệ điều hành:

- **Nghe, hiểu ngữ cảnh hội thoại và phản hồi giọng nói** (Tiếng Việt mặc định & Tiếng Anh).
- **HUD Hologram kép**: **HUD 2D** tối ưu pin bằng Jetpack Compose Canvas và **HUD 3D thực thụ bằng OpenGL ES 3.0** (GLSL Fresnel Shaders, lõi cầu 3D, 3 vòng quỹ đạo Torus xoay 3 trục, đám mây hạt 3D, xoay cảm ứng 360° & thu phóng).
- **AI Brain đa nhà cung cấp**: Chạy Offline cục bộ ngay khi cài đặt, kết nối **Local LLM** (`Ollama` / `llama.cpp` / `LM Studio`), hoặc mở rộng qua **Google Gemini**, **OpenAI** và các **API tương thích OpenAI**.
- **24 Công cụ có cấu trúc & Task Engine đa bước** kèm hệ thống tự chủ 3 cấp (**SAFE / ASSISTED / TRUSTED**) và nút dừng khẩn cấp **STOP ALL**.

---

## 2. Tính năng nổi bật (21 Màn hình Chuyên biệt)

1. **Main HUD, HUD 2D & HUD 3D**: Hiển thị đồng hồ thời gian thực, ngày tháng, pin, nhiệt độ °C, trạng thái mạng, sóng âm đồng bộ giọng nói và 7 trạng thái hoạt ảnh (`IDLE`, `LISTENING`, `THINKING`, `EXECUTING`, `SPEAKING`, `ERROR`, `OFFLINE`).
2. **Voice Assistant**: Nhận diện giọng nói tiếng Việt/Anh (`SpeechRecognizer`), cho phép **chỉnh sửa câu lệnh trước khi gửi**, chế độ nhập văn bản dự phòng, giọng đọc TTS nam trầm (`pitch = 0.92f`) có thể ngắt lời, và câu đánh thức **"Hey JARVIS"** (trong ứng dụng hoặc qua Foreground Service chuẩn Android 14/15).
3. **AI Brain & Keystore Security**: Bảo vệ API Key bằng phần cứng **Android Keystore AES-256-GCM** (không bao giờ hardcode key, không gửi dữ liệu lên cloud khi chưa bật công tắc đồng ý).
4. **Device Control & App Manager**: Mở ứng dụng theo tên hoặc lệnh tắt riêng (*"Mở YouTube"*, *"Mở Zalo"*, *"Mở Delta Force"*), bật/tắt đèn pin, chỉnh âm lượng, đặt báo thức/hẹn giờ, mở cài đặt Wi-Fi/Bluetooth/Màn hình, gọi điện & soạn SMS sau bước xác nhận bắt buộc, cùng `AccessibilityService` tùy chọn minh bạch.
5. **Notification Center**: Đọc, lọc theo ứng dụng, tự động ẩn mã OTP/mật khẩu nhạy cảm và tóm tắt thông báo bằng AI.
6. **Camera Vision**: Tích hợp **CameraX** + **Google ML Kit** chạy trên thiết bị (nhận diện vật thể, đọc chữ OCR, quét mã QR/Barcode) + hỏi đáp/dịch ảnh Multimodal AI khi người dùng chủ động nhấn gửi.
7. **File Assistant**: Sử dụng **Storage Access Framework (SAF)**, đọc và trích xuất nội dung **PDF** bằng `PdfRenderer` + OCR, tóm tắt tài liệu, tìm kiếm ảnh/video/tệp, tạo/đổi tên/sao chép/xóa/chia sẻ ghi chú có xác nhận.
8. **Memory System**: Bộ nhớ ngắn hạn theo phiên + bộ nhớ dài hạn **Room** (sở thích, nhắc nhở, thông tin cá nhân), tự động từ chối lưu API key/mật khẩu, hỗ trợ xuất/nhập JSON.
9. **Automation Engine**: Kịch bản **Chế độ Chơi Game (Delta Force)**, **Chế độ Ngủ**, **Chế độ Làm Việc** và trình tạo kịch bản tùy chỉnh hẹn giờ nền bằng `WorkManager`.
10. **System Monitor & Web/Weather**: Giám sát pin, nhiệt độ pin, điện áp, RAM, bộ nhớ, biểu đồ tải RAM thực tế; tra cứu thời tiết trực tiếp từ **Open-Meteo**, tìm kiếm **DuckDuckGo / Wikipedia** và đọc/tóm tắt trang web.

---

## 3. Yêu cầu hệ thống

- **Hệ điều hành:** Android 10 trở lên (`minSdk 29`), biên dịch mục tiêu Android 15 (`targetSdk 35`).
- **Thiết bị tối ưu chính:** **Xiaomi 15 Global** (Snapdragon 8 Elite, HyperOS, OpenGL ES 3.0+).
- **Dung lượng trống khuyến nghị:** ≥ 250 MB.
- **Root:** **KHÔNG yêu cầu root** và không sử dụng bất kỳ kỹ thuật vượt quyền hệ thống nào.

---

## 4. Hướng dẫn tải và cài đặt APK

1. Truy cập mục **GitHub Releases** hoặc tab **Actions → Artifacts** của repository `JARVIS-Android`.
2. Tải tệp **`JARVIS-debug.apk`** (hoặc `JARVIS-release.apk` nếu đã cấu hình chữ ký Release) về điện thoại Android.
3. Mở tệp `.apk` từ trình Quản lý Tệp / Trình duyệt trên điện thoại.
4. Nếu cài lần đầu, cho phép *"Cài đặt ứng dụng không rõ nguồn gốc"* cho trình duyệt hoặc trình quản lý tệp, sau đó nhấn **Cài đặt**.

---

## 5. Hướng dẫn cấp quyền (Đặc biệt trên Xiaomi 15 / HyperOS)

Sau khi mở ứng dụng lần đầu, màn hình **Thiết lập Quyền Android** sẽ giải thích rõ từng quyền:

- **Microphone (`RECORD_AUDIO`):** Dùng cho ra lệnh giọng nói và Wake Word.
- **Camera (`CAMERA`):** Chỉ kích hoạt khi bạn mở mô-đun *Thị giác Camera* (luôn hiển thị nhãn `● CAMERA ĐANG HOẠT ĐỘNG`).
- **Truy cập Thông báo (`Notification Access`):** Cần bật thủ công nếu bạn muốn JARVIS đọc và tóm tắt thông báo.
- **Quyền Không làm phiền (`DND Policy`):** Cho phép kịch bản *Chơi Game / Ngủ / Làm Việc* bật chế độ Không làm phiền.
- **Lưu ý tối ưu HyperOS trên Xiaomi 15:** Nếu bạn bật lắng nghe nền *"Hey JARVIS"* hoặc hẹn giờ kịch bản `WorkManager`, hãy mở *Cài đặt ứng dụng → JARVIS → Tiết kiệm pin → chọn Không hạn chế* để HyperOS không tự đóng dịch vụ nền.

---

## 6. Hướng dẫn cấu hình AI Provider

1. Từ **Main HUD**, nhấn **AI Provider** (hoặc vào **Cài đặt & Cá nhân hóa → Cấu hình AI Provider**).
2. Chọn một trong 5 chế độ:
   - **JARVIS Offline Core:** Mặc định, không cần mạng hay API key, xử lý tức thì các lệnh điều khiển điện thoại, giọng nói, OCR/QR và kịch bản.
   - **Google Gemini API:** Nhập Gemini API Key, chọn model (mặc định `gemini-2.0-flash`).
   - **OpenAI API / OpenAI-Compatible:** Nhập API Key, Base URL và model (VD: `gpt-4o-mini`).
   - **Local LLM (`http://127.0.0.1:11434/v1`):** Kết nối mô hình chạy cục bộ qua Ollama / llama.cpp / Termux mà không gửi dữ liệu ra Internet.
3. Nếu dùng Cloud AI, bật công tắc **"Đồng ý gửi câu lệnh lên AI Cloud"**, nhấn **Lưu Cấu Hình** rồi bấm **Kiểm tra Kết nối**.

---

## 7. Hướng dẫn sử dụng Giọng nói & Hội thoại tiếp nối

- Nhấn nút **MIC** ở góc dưới bên phải Main HUD và nói tự nhiên bằng tiếng Việt hoặc tiếng Anh:
  - *"JARVIS, mở YouTube."* → sau đó nói tiếp: *"Tìm video về AI."*
  - *"JARVIS, chuẩn bị cho tôi chơi Delta Force."*
  - *"Bật đèn pin"* / *"Tăng âm lượng lên 80%"* / *"Đặt báo thức 6 giờ 30"*
  - *"Thời tiết Hà Nội hôm nay"* / *"Kiểm tra pin và nhiệt độ máy"*
  - *"JARVIS, đây là vật gì?"* (tự động chuyển sang màn hình Thị giác Camera).
- Trong màn hình **Điều khiển Giọng nói**, bạn có thể xem và **sửa lại câu lệnh nhận diện** trước khi nhấn Thực thi.
- Nhấn nút đỏ **STOP ALL** trên thanh tiêu đề bất kỳ lúc nào để hủy ngay lập tức mọi tác vụ, micro và giọng đọc TTS.

---

## 8. Hướng dẫn chuyển đổi HUD 2D / 3D

- Ngay trên **Main HUD**, nhấn nút **Đổi 2D / Đổi 3D** ở góc dưới khung Hologram để chuyển tức thì giữa hai chế độ.
- Nhấn **Toàn màn hình** để mở bảng điều khiển chuyên biệt **HUD 2D Tactical Radar** hoặc **HUD 3D OpenGL ES 3.0 Core** (hỗ trợ vuốt 1 ngón xoay mô hình 3D 360°, chụm 2 ngón thu phóng, và chuyển đổi giữa `PERFORMANCE` / `HIGH_QUALITY`).
- Khi nhiệt độ pin ≥ 41°C, tính năng **Auto Thermal Throttle** sẽ tự động hạ số lượng hạt 3D để giữ máy mát trên Xiaomi 15.

---

## 9. Hướng dẫn cài đặt môi trường & Build từ mã nguồn (Windows / Linux / macOS)

### Cài đặt công cụ nếu máy chưa có JDK 17 & Android SDK (Windows)
```powershell
# 1. Cài đặt OpenJDK 17 qua Winget
winget install EclipseAdoptium.Temurin.17.JDK

# 2. Cài Android Studio (bao gồm Android SDK 35 & Build-Tools 35.0.0)
winget install Google.AndroidStudio
```
Sau khi cài, đảm bảo biến môi trường `JAVA_HOME` trỏ tới thư mục JDK 17 và `ANDROID_HOME` trỏ tới `%LOCALAPPDATA%\Android\Sdk` (hoặc tạo tệp `local.properties` với dòng `sdk.dir=C:\\Users\\<TenBan>\\AppData\\Local\\Android\\Sdk`).

### Lệnh chạy kiểm thử và build APK
```bash
# Chạy toàn bộ Unit Tests (:core, :feature, :app)
./gradlew testDebugUnitTest

# Build bản APK Debug để cài đặt trực tiếp
./gradlew assembleDebug
# Tệp đầu ra: app/build/outputs/apk/debug/app-debug.apk
```

### Thiết lập ký số `JARVIS-release.apk` trên GitHub Actions
Để workflow `.github/workflows/android-build.yml` tự động ký và xuất bản cả `JARVIS-release.apk`, hãy tạo tệp `.jks` riêng (không bao giờ commit vào Git) và thêm 4 **GitHub Actions Secrets** trong Repository Settings:
- `KEYSTORE_BASE64`: Chuỗi Base64 của tệp keystore (`base64 -w 0 release.jks`).
- `KEYSTORE_PASSWORD`: Mật khẩu kho khóa.
- `KEY_ALIAS`: Tên bí danh khóa.
- `KEY_PASSWORD`: Mật khẩu khóa.

---

## 10. Giới hạn bảo mật của hệ điều hành Android (Minh bạch)

JARVIS tuân thủ nghiêm ngặt kiến trúc bảo mật Android 10–15:
- **Bật/tắt Wi-Fi & Bluetooth trực tiếp:** Từ Android 10 (API 29+), ứng dụng thông thường không được tự tắt/bật Wi-Fi ngầm; JARVIS sẽ mở trực tiếp bảng **Settings Panel Wi-Fi / Bluetooth** chính thức để bạn chạm xác nhận 1 lần.
- **Độ sáng hệ thống & Không làm phiền (DND):** Nếu chưa cấp quyền `WRITE_SETTINGS` hoặc `ACCESS_NOTIFICATION_POLICY`, JARVIS không giả lập thành công mà chuyển thẳng tới trang cài đặt tương ứng.
- **Gọi điện, SMS & Gỡ ứng dụng:** Luôn mở giao diện hệ thống Android và yêu cầu người dùng xác nhận trực tiếp.
- **Thông số CPU/GPU thô:** Android 10+ khóa `/proc/stat` đối với ứng dụng không root; System Monitor chỉ hiển thị thông số Pin, Nhiệt độ, Điện áp, RAM, Bộ nhớ và Mạng xác thực từ API chính thức.

---

## 11. Lịch sử phiên bản

- **v0.1.0 (2026-12-27):** Phiên bản nền tảng đầu tiên với đầy đủ 21 màn hình Hologram, HUD 2D & HUD 3D OpenGL ES 3.0, Voice STT/TTS/Wake Word, AI Brain đa nhà cung cấp + Keystore AES-256-GCM, 24 công cụ & Task Engine 3 mức tự chủ, CameraX + ML Kit Vision, SAF File/PDF Assistant, Room Memory, WorkManager Automation và GitHub Actions CI/CD. Xem chi tiết tại [CHANGELOG.md](CHANGELOG.md) và [ROADMAP.md](ROADMAP.md).
