# Quản Lý Giờ YouTube (YouTube Time Guard) — Android App

Ứng dụng Android hỗ trợ **phụ huynh quản lý thời gian xem YouTube và YouTube Kids** của trẻ em một cách khoa học, bảo mật bằng **mã PIN 4 chữ số**, kèm cảnh báo sớm, nhắc nghỉ mắt định kỳ 20-20-20 và thử thách giải toán xin thêm giờ.

---

## Tính năng nổi bật

1. **Chế độ Phụ huynh bảo mật bằng mã PIN (SHA-256 + Salt)**
   - Thiết lập mã PIN 4 chữ số ngay lần đầu mở ứng dụng.
   - Tự động khóa khu vực **Cài đặt Phụ huynh** ngay khi chuyển tab hoặc tắt màn hình.
   - Chống dò mã PIN: tự động tạm khóa 30 giây nếu nhập sai 5 lần liên tiếp.

2. **Quản lý đồng thời cả YouTube & YouTube Kids**
   - Đo chính xác thời gian hiển thị thực tế trên màn hình thông qua `UsageStatsManager` (`UsageEvents`).
   - Hỗ trợ bật/tắt giám sát riêng hoặc gộp chung hạn mức cho `com.google.android.youtube` và `com.google.android.apps.youtube.kids`.

3. **Cảnh báo sớm & Màn hình chặn trực tiếp (Overlay)**
   - Gửi thông báo nhắc trẻ chuẩn bị kết thúc video trước khi hết giờ (`5`, `10` hoặc `15 phút`).
   - Hiển thị màn hình chặn toàn màn hình (`SYSTEM_ALERT_WINDOW`) đè trực tiếp lên YouTube khi hết hạn mức ngày, chỉ cho phép quay về Màn hình chính hoặc xin thêm giờ hợp lệ.
   - Tự động khởi động lại dịch vụ bảo vệ nền sau khi khởi động lại điện thoại (`BOOT_COMPLETED`).

4. **Xin thêm giờ thông minh (Mã PIN hoặc Giải toán)**
   - **Phụ huynh mở khóa**: Nhập mã PIN ngay trên màn hình chặn để cộng nhanh `+15`, `+30` hoặc `+60 phút`.
   - **Thử thách Toán học**: Trẻ giải đúng 3 phép tính liên tiếp (3 cấp độ: *Cơ bản*, *Trung bình*, *Nâng cao*) để nhận phút thưởng giới hạn theo số lần/ngày do phụ huynh quy định.

5. **Nhắc nghỉ mắt định kỳ (Quy tắc 20-20-20)**
   - Theo dõi phiên xem liên tục và tự động bật màn hình đếm ngược nghỉ mắt (ví dụ nghỉ `2 phút` sau mỗi `30 phút` xem liên tục).

6. **Biểu đồ thống kê 7 ngày gần nhất**
   - Biểu đồ cột chồng trực quan tách riêng thời lượng **YouTube** và **YouTube Kids**, so sánh với đường giới hạn mục tiêu mỗi ngày.

---

## Cấu trúc mã nguồn

```text
YouTubeTimeGuard/
└── app/src/
    ├── main/
    │   ├── AndroidManifest.xml
    │   └── kotlin/com/antigravity/youtubetimeguard/
    │       ├── MainActivity.kt
    │       ├── data/
    │       │   ├── GuardConfig.kt            # Mô hình cấu hình & trạng thái hạn mức ngày
    │       │   └── GuardRepository.kt        # Lưu trữ cấu hình, băm PIN & lịch sử 7 ngày
    │       ├── domain/
    │       │   ├── ContinuousSessionTracker.kt # Bộ đếm phiên xem liên tục & nghỉ mắt
    │       │   ├── MathChallengeGenerator.kt   # Bộ sinh câu đố toán học 3 cấp độ
    │       │   ├── MonitoredApps.kt            # Định danh gói YouTube & YouTube Kids
    │       │   └── PinSecurityManager.kt       # Băm SHA-256 có Salt & kiểm tra mã PIN
    │       ├── overlay/
    │       │   ├── LockOverlayScreen.kt        # Giao diện chặn hết giờ & đếm ngược nghỉ mắt
    │       │   ├── OverlayComposeLifecycleOwner.kt
    │       │   └── OverlayWindowController.kt  # Quản lý cửa sổ nổi WindowManager
    │       ├── permissions/
    │       │   └── PermissionHelper.kt         # Kiểm tra & điều hướng cấp 3 quyền hệ thống
    │       ├── service/
    │       │   ├── BootCompletedReceiver.kt    # Tự chạy lại dịch vụ khi khởi động máy
    │       │   ├── LockScreenActivity.kt       # Màn hình khóa dự phòng & chế độ xem thử
    │       │   ├── NotificationHelper.kt       # Kênh thông báo nền & cảnh báo sớm
    │       │   └── YouTubeGuardService.kt      # Foreground Service giám sát thời gian thực
    │       ├── ui/
    │       │   ├── GuardApp.kt                 # Điều hướng 3 tab chính & vòng đời bảo mật
    │       │   ├── GuardViewModel.kt           # Quản lý StateFlow toàn ứng dụng
    │       │   ├── components/NumericKeypad.kt # Bàn phím số nội bộ không phụ thuộc bàn phím ảo
    │       │   ├── dashboard/DashboardScreen.kt
    │       │   ├── onboarding/PinSetupScreen.kt
    │       │   ├── settings/ParentSettingsScreen.kt
    │       │   ├── stats/StatsScreen.kt
    │       │   └── theme/                      # Hệ màu Material 3 Sáng / Tối
    │       └── usage/
    │           ├── UsageIntervalCalculator.kt  # Thuật toán tính thời lượng chính xác qua đêm
    │           └── UsageTracker.kt             # Truy vấn UsageEvents & phát hiện app tiền cảnh
    └── test/kotlin/com/antigravity/youtubetimeguard/
        └── YouTubeTimeGuardUnitTest.kt         # Kiểm thử đơn vị cho các thuật toán lõi
```

---

## Hướng dẫn cài đặt trên điện thoại Android

1. Chép file APK (`YouTubeTimeGuard-v1.0.0.apk` hoặc `app/build/outputs/apk/debug/app-debug.apk`) vào điện thoại Android (Android 8.0 trở lên) và nhấn cài đặt.
2. Mở ứng dụng **Quản Lý Giờ YouTube**, tạo **mã PIN 4 chữ số** của phụ huynh và chọn giới hạn phút/ngày.
3. Trên màn hình **Tổng quan**, nhấn cấp đủ 3 quyền hệ thống:
   - **Truy cập dữ liệu sử dụng** (*Usage Access*)
   - **Hiển thị trên ứng dụng khác** (*Appear on top / Draw over other apps*)
   - **Thông báo** (*Notifications*)
4. *(Khuyên dùng trên máy Xiaomi / Samsung / Oppo / Vivo)*: Vào **Cài đặt Pin của ứng dụng** -> chọn **Không hạn chế (Unrestricted)** và bật **Tự khởi chạy (Autostart)** để hệ điều hành không tự tắt dịch vụ bảo vệ chạy nền.

---

## Lệnh biên dịch & kiểm thử (CLI / Android Studio)

```bash
# Chạy toàn bộ Unit Test
./gradlew testDebugUnitTest

# Biên dịch gói cài đặt APK
./gradlew assembleDebug
```
