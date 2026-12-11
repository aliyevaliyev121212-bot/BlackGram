# BLACKGRAM

Самостоятельный современный мессенджер и цифровая экосистема:
- **Backend**: Kotlin + Ktor + PostgreSQL (Flyway + Exposed) + WebSockets (`/ws/chat`)
- **Android**: Kotlin + Jetpack Compose + Material 3 (20 экранов)
- **Telegram-боты**:
  - **BLACKGRAM APK BOT** (`BOT_TOKEN`) — выдача официальных APK-сборок, SHA-256 проверка, история версий, уведомления
  - **BLACKGRAM AUTH BOT** (`AUTH_BOT_TOKEN`) — выдача бесплатных виртуальных номеров, привязка Telegram user ID, одноразовые коды BLACKGRAM

## Реализованная функциональность
1. **BLACKGRAM AUTH и приветственный бонус 1000 STARS**:
   - Регистрация по логину/паролю или через одноразовый код BLACKGRAM AUTH BOT.
   - При первой успешной регистрации сервер транзакционно начисляет **1000 BLACKGRAM STARS** (строго 1 раз, с записью в `star_ledger` и уведомлением «Добро пожаловать в BLACKGRAM! Вам начислено 1000 STARS»).
   - Сессии с JTI-трекингом (`user_sessions`), отзыв текущей или всех сессий.
2. **Виртуальные номера**:
   - Бесплатные регионы `+1`, `+52`, `+222` (автовыбор из пула).
   - Платный регион `+888` с выбором собственного номера (разная длина, проверка доступности `/api/numbers/check`, атомарное списание Stars).
3. **Экономика BLACKGRAM STARS и Premium**:
   - Переводы STARS между пользователями (идемпотентность, защита от минуса), журнал операций.
   - BLACKGRAM Premium с настраиваемой OWNER ценой и сроком действия, историей подписок.
4. **Подарки, Коллекции и Инвентарь**:
   - Каталог коллекций и моделей, прямая покупка, отправка другим пользователям, передача из инвентаря, история перемещений.
5. **BLACKGRAM Marketplace**:
   - Поиск, фильтрация по редкости/цене, сортировка, атомарные сделки с настраиваемой комиссией (по умолчанию 5%), история сделок, жалобы и модерация OWNER.
6. **Чаты и медиа**:
   - Личные диалоги, WebSocket в реальном времени, статусы `SENT`/`DELIVERED`/`READ`, загрузка фото/видео/документов с проверкой доступа (`/api/media/*`), отправка подарков в чате.
7. **Каталог ботов и OWNER-панель**:
   - 7 категорий ботов, избранное, настройка разрешений, возрастная маркировка.
   - Полная OWNER-панель: пользователи и бан, экономика и настройки, Premium, каталог и редкость, регионы, модерация маркета, релизы APK, боты, журнал аудита.

## Запуск сервера (Docker)
1. Скопируйте `.env.example` в `.env` и заполните секреты (`POSTGRES_PASSWORD`, `JWT_SECRET`, `OWNER_USERNAME`, `OWNER_PASSWORD`, `PUBLIC_BASE_URL`, `CI_UPLOAD_TOKEN`, `BOT_TOKEN`, `AUTH_BOT_TOKEN`).
2. Запустите стек:
   ```bash
   docker compose up -d --build
   ```
3. Проверьте здоровье: `curl http://localhost:8080/health`

## Сборка сервера и Android вручную
- Серверные тесты и дистрибутив:
  ```bash
  gradle :server:test :server:installDist -PserverOnly
  ```
- Сборка Android APK:
  ```bash
  gradle :app:assembleDebug -PserverUrl=https://api.your-domain.com
  ```
- Сквозная проверка сервера:
  ```bash
  bash scripts/smoke.sh http://localhost:8080 owner <OWNER_PASSWORD> <CI_UPLOAD_TOKEN>
  ```

## Облачная сборка APK (GitHub Actions)
Если на машине нет Android SDK / JDK, используйте готовый workflow `.github/workflows/android.yml`:
1. Загрузите содержимое проекта в GitHub-репозиторий.
2. Откройте **Actions → Android APK (Cloud Build) → Run workflow** (в режиме `auto` или `debug` не требуются ключи подписи; при необходимости укажите `server_url`).
3. Скачайте готовый `.apk` из блока **Artifacts (`blackgram-apk`)** и установите на телефон.

Подробная инструкция (включая выпуск подписанного `release.apk` и автопубликацию в `BLACKGRAM APK BOT`): [docs/CLOUD_APK_BUILD.md](docs/CLOUD_APK_BUILD.md).



## Развёртывание

Инструкция по запуску Ktor API и PostgreSQL на Render: [docs/DEPLOY_RENDER.md](docs/DEPLOY_RENDER.md).
