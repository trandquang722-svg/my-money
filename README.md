# My Money

App Android theo dõi dòng tiền từ thông báo ngân hàng. Mọi thứ chạy và lưu trên máy, app không có quyền Internet.

- **Tổng quan**: tổng tiền, thu chi theo thời gian, khoản sắp đến hạn
- **Giao dịch**: lịch sử, thông báo cần xem lại
- **Ngân hàng**: tài khoản và số dư hiện tại
- **Hũ tiền**: để dành theo mục đích, cảnh báo khi chi lẹm
- **Lịch**: khoản phải trả và sẽ nhận, tự đánh dấu theo ghi chú giao dịch

## Build

Cần JDK 17 và Android SDK (platform 37).

```sh
./gradlew testDebugUnitTest assembleDebug
```

Bản phát hành cần `keystore.properties` và thư mục `keystore/` (không có trong repo):

```sh
./gradlew assembleRelease
cp app/build/outputs/apk/release/app-release.apk site/MyMoney.apk
```

## Trang tải app

Thư mục `site/` được triển khai lên Cloudflare Workers theo `wrangler.jsonc`.

## Cấu trúc

- `core/`: đọc thông báo, tính toán, xếp lịch (Kotlin thuần, có unit test)
- `data/`: Room database và đường ghi duy nhất `Recorder`
- `service/`: dịch vụ đọc thông báo và cảnh báo hũ
- `ui/`: giao diện Jetpack Compose
