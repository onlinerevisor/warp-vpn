# WARP VPN

Android-приложение без root: туннель Cloudflare WARP (WireGuard) только для выбранных программ:
Zello (com.denz / com.zello), WhatsApp, Telegram, Facebook, YouTube, Instagram.

- Конфигурация WARP регистрируется автоматически, аккаунт Cloudflare не нужен.
- Перебор серверов WARP, переподключение при потере соединения, новая конфигурация при устаревании.
- Автообновление: приложение проверяет versions.json на GitHub Pages и предлагает обновиться поверх с сохранением данных.

Сборка: Termux на Android, `bash build.sh` (OpenJDK 17, Android SDK 35, aapt2/d8/apksigner).
Движок: com.wireguard.android:tunnel (libs/).
