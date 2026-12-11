# Настройка Telegram-ботов BLACKGRAM

## 1. BLACKGRAM APK BOT (`BOT_TOKEN`)
1. Создайте бота в `@BotFather`, скопируйте токен в `BOT_TOKEN` в `.env`, задайте `BOT_USERNAME=BlackgramApkBot`.
2. Команды: `/latest`, `/versions`, `/verify`, `/subscribe`, `/stop`.
3. Добавьте бота администратором в канал релизов и укажите `BOT_CHANNEL=@your_channel`.

## 2. BLACKGRAM AUTH BOT (`AUTH_BOT_TOKEN`)
1. Создайте второго бота в `@BotFather`, скопируйте токен в `AUTH_BOT_TOKEN` в `.env`, задайте `AUTH_BOT_USERNAME=BlackgramAuthBot`.
2. Установите команды в `@BotFather`:
   ```
   number - Получить виртуальный номер BLACKGRAM
   code - Получить одноразовый код BLACKGRAM
   status - Проверить привязку аккаунта
   ```
3. Бот никогда не запрашивает пароль Telegram или коды входа Telegram.

## 3. Подпись релизов Android
Смотрите workflow `.github/workflows/android.yml` и секреты `ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, `ANDROID_KEY_PASSWORD`, `CI_UPLOAD_TOKEN`.
