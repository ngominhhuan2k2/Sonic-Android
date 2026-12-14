# Sonic – quản lý tai nghe và loa Bluetooth (Android)

Kotlin + Jetpack Compose, Material You. Tự nhận diện thiết bị Bluetooth, chỉnh EQ, bass, âm không gian, hồ sơ riêng cho từng thiết bị.

## Build trên máy
Android Studio (Ladybug trở lên) > Open thư mục này > Run hoặc Build > Build APK(s).

## Build bằng GitHub Actions
1. Tạo repo trống trên GitHub, rồi trong thư mục này chạy:
   git init && git add . && git commit -m "Sonic"
   git branch -M main
   git remote add origin https://github.com/<ten-ban>/<ten-repo>.git
   git push -u origin main
2. Vào tab Actions > "Build Sonic APK" > chờ xong > tải mục Artifacts "Sonic-APK" (có app-debug.apk, cài thẳng được).
3. Muốn tạo bản phát hành: git tag v1.0 && git push --tags. APK sẽ tự gắn vào trang Releases.
4. Muốn APK release có ký số: tạo khóa rồi thêm 4 secret trong Settings > Secrets and variables > Actions:
   keytool -genkey -v -keystore release.jks -keyalg RSA -keysize 2048 -validity 10000 -alias sonic
   base64 -w0 release.jks   (dán kết quả vào KEYSTORE_BASE64)
   KEYSTORE_PASSWORD, KEY_ALIAS, KEY_PASSWORD  (theo lúc tạo khóa)
   Không có secret thì workflow vẫn build bản debug.
   Giữ file release.jks ở nơi an toàn, không đưa lên repo (.gitignore đã chặn).

## Dùng app
- Ghép đôi tai nghe/loa trong Cài đặt Bluetooth, mở Sonic.
- Chạm nhãn nhỏ dưới hình thiết bị để bật/tắt chức năng.
- Tab Chỉnh âm: chọn, thêm, xóa hồ sơ riêng cho thiết bị.
- Ô "Sonic" trong Quick Settings: bật/tắt chạy nền.
