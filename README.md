# Zalo Web Companion (Zalo Web PC cho Android)

Ứng dụng Android bọc `https://chat.zalo.me/` dưới dạng trình duyệt Chrome Desktop (Windows) để đăng nhập song song trên điện thoại thứ 2 mà không làm đăng xuất điện thoại chính, kèm dịch vụ chạy ngầm bắt thông báo tin nhắn.

## Cách build file APK bằng GitHub Actions
1. Tạo repository mới trên GitHub và đẩy toàn bộ mã nguồn trong thư mục này lên nhánh `main` (hoặc `master`).
2. Vào tab **Actions** trên GitHub -> chọn workflow **Build Zalo Web Companion APK** (hoặc chờ chạy tự động khi push).
3. Sau khi build xong, tải artifact **ZaloWebCompanion-debug** để lấy file `app-debug.apk` và cài lên điện thoại thứ 2.

## Cách sử dụng để nhận thông báo ổn định
1. Mở app và quét mã QR từ Zalo trên điện thoại chính để đăng nhập vào `chat.zalo.me`.
2. Trong cài đặt của Zalo Web (biểu tượng bánh răng -> Cài đặt -> Thông báo), bật **Thông báo trên màn hình (Desktop Notification)**.
3. Nhấn nút **Chạy ngầm** trên thanh công cụ để cấp quyền bỏ qua tối ưu pin (đặc biệt quan trọng trên HyperOS/MIUI: nên bật thêm **Tự khởi chạy (Autostart)** và **Khóa app trong đa nhiệm**).
