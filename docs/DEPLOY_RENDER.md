# Развёртывание BlackGram на Render

Этот репозиторий содержит Render Blueprint `render.yaml` для Ktor API и PostgreSQL.

## Запуск

1. В Render выберите **New → Blueprint**.
2. Подключите GitHub-репозиторий `aliyevaliyev121212-bot/BlackGram`.
3. Render прочитает `render.yaml` и покажет сервис `blackgram-api` и базу `blackgram-db`. Проверьте параметры и подтвердите создание.
4. Дождитесь статуса **Live** у API. Проверка доступности: `https://<адрес-сервиса>/health`.
5. В настройках сервиса откройте Environment и сохраните сгенерированные значения `OWNER_PASSWORD`, `JWT_SECRET` и `CI_UPLOAD_TOKEN` в надёжном менеджере паролей. Не отправляйте их в чат и не коммитьте в GitHub.
6. Для авторизации через Telegram создайте отдельного бота у `@BotFather` и добавьте его токен в `AUTH_BOT_TOKEN`. Встроенный BLACKGRAM AUTH BOT использует команды `/number`, `/code`, `/status`.
7. Добавьте `BOT_TOKEN` для BLACKGRAM APK BOT. Этот бот отвечает за публикацию релизов, а не за вход пользователей.
8. Создайте приватный Telegram-канал для хранения APK, добавьте туда BLACKGRAM APK BOT администратором с правом публикации сообщений и задайте `BOT_CHANNEL` (например, `@имя_канала` или числовой chat ID). Бот загрузит APK в канал и сохранит Telegram `file_id` в PostgreSQL, чтобы выдача релизов продолжала работать после перезапуска Render. Без `BOT_CHANNEL` APK останется только на временном диске Render и может пропасть при перезапуске; проверка SHA-256 намеренно заблокирует выдачу такого файла.

## OWNER

При первом запуске сервер создаёт OWNER-аккаунт из `OWNER_USERNAME` и `OWNER_PASSWORD`. По умолчанию логин — `owner`, пароль генерирует Render. Если такой логин уже занят обычным пользователем, сервер намеренно остановится и не повысит существующую учётную запись до OWNER. В этом случае задайте свободный `OWNER_USERNAME` и перезапустите сервис.

## Ограничения бесплатного тарифа

Бесплатный web service может засыпать при отсутствии запросов. Локальные файлы на диске контейнера не следует считать постоянным хранилищем: для важных медиа и APK-релизов понадобится постоянный диск или внешнее объектное хранилище. Перед реальным запуском проверьте ограничения выбранного плана Render и настройте резервное копирование PostgreSQL.

## APK

Workflow `.github/workflows/android.yml` собирает debug APK автоматически при изменениях Android-кода. Для сборки с адресом API укажите GitHub Actions variable `SERVER_URL`. Чтобы workflow загружал release APK на сервер, добавьте GitHub Actions secret `CI_UPLOAD_TOKEN` с тем же значением, что Render сгенерировал для API. Release-подпись требует отдельного keystore и секретов `ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, `ANDROID_KEY_PASSWORD`.
