# VPN Switch (Android, Kotlin + Compose)

App client VPN: lưu nhiều server, import từ link `ss://`, `vmess://`, `vless://`, `trojan://`
(kể cả VLESS + Reality), bật/tắt và đổi server nhanh bằng `VpnService` + core sing-box.

## Đã có
- Giao diện Compose: trạng thái, nút Kết nối/Ngắt, danh sách server, dán link từ clipboard.
- `LinkParser`: phân tích link, gồm tham số Reality (`security=reality`, `pbk`, `sid`, `fp`).
- `SingBoxConfig`: sinh cấu hình sing-box (tun inbound, outbound theo giao thức, DNS đi qua proxy,
  uTLS + Reality, transport ws/grpc) và kiểm tra cấu hình thiếu trường.
- `TunnelService`: xin quyền VPN, tạo TUN, thông báo foreground, đổi server khi đang kết nối.
- `SingBoxRunner` (`app/src/libbox/java/...`): nối libbox vào `CoreRunner`.

## Bước bắt buộc: lấy libbox.aar
App **chưa kết nối được** cho tới khi có `app/libs/libbox.aar`. Khi file này không có, project vẫn
build được nhưng bấm Kết nối sẽ báo lỗi "Chưa gắn core".

1. Lấy `libbox.aar`: build từ mã nguồn sing-box (`go run ./cmd/internal/build_libbox -target android`,
   xem tài liệu sing-box, mục Build from source / Android), hoặc dùng bản build sẵn bạn tin cậy.
   Nên dùng nhánh 1.12 để khớp với cấu hình đang sinh.
2. Đặt vào `app/libs/libbox.aar`, rồi sync Gradle. `SingBoxRunner` tự được biên dịch khi file có mặt.
3. Nếu Gradle báo lỗi trong `SingBoxRunner.kt` (unresolved reference, thiếu method abstract), chỉnh cho
   khớp bản libbox của bạn. Hay gặp nhất:
   - tên package (`io.nekohasu.libbox` có thể khác);
   - chữ ký `PlatformInterface` và `SetupOptions` đổi giữa các phiên bản;
   - `updateDefaultInterface(...)` có thể có số tham số khác.
4. Nếu dùng bản libbox cũ hơn 1.12, sửa phần `dns` và `route` trong `SingBoxConfig.kt`
   (định dạng DNS server và rule `action` đã đổi ở 1.11/1.12).

Phần nối libbox **chưa được biên dịch thử** trong môi trường này, vì không có Android SDK lẫn AAR.

## Cấu hình khuyên dùng
VLESS + Reality, `flow=xtls-rprx-vision`, fingerprint `chrome`. Ví dụ dạng link:
`vless://UUID@host:443?type=tcp&security=reality&sni=example.com&pbk=PUBLIC_KEY&sid=SHORT_ID&fp=chrome&flow=xtls-rprx-vision#Tên`

## Build
Mở thư mục bằng Android Studio (Ladybug trở lên), để Gradle sync, chạy trên máy thật.
Chưa có `gradle-wrapper`; Android Studio sẽ tạo khi sync, hoặc chạy `gradle wrapper`.

## Lưu ý
- Chỉ dùng server của bạn hoặc server bạn được phép dùng.
- `minSdk` 24, `compileSdk` 35.
