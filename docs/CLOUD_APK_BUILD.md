# Облачная сборка Android APK для BLACKGRAM

Локальный контейнер без установленных JDK, Gradle и Android SDK не может скомпилировать `.apk`. Проект полностью подготовлен для **облачной сборки через GitHub Actions** на базе готового workflow `.github/workflows/android.yml`.

## Быстрый способ получить APK для установки на телефон (Debug APK)

Этот вариант не требует создания release-ключа и настройки сервера заранее:

1. Скачайте `blackgram-complete.zip` и распакуйте его в отдельную папку.
2. Создайте репозиторий на GitHub (публичный или приватный) и загрузите содержимое распакованной папки `blackgram/` так, чтобы в корне репозитория лежали файлы `build.gradle.kts`, `settings.gradle.kts`, `app/`, `server/` и папка `.github/workflows/`.
3. Откройте репозиторий на GitHub → вкладка **Actions**.
4. В списке слева выберите **Android APK (Cloud Build)** → нажмите **Run workflow**:
   - **build_type**: оставьте `auto` (или выберите `debug`)
   - **server_url**: укажите URL вашего развёрнутого backend BLACKGRAM (например `https://api.your-domain.com`), либо оставьте пустым для тестового запуска.
5. Дождитесь зелёного статуса сборки (обычно 3–5 минут).
6. Откройте завершённый запуск → блок **Artifacts** внизу страницы → скачайте **blackgram-apk**.
7. Распакуйте скачанный артефакт, перенесите `blackgram-0.1.X-debug.apk` на Android-телефон и откройте его (разрешив установку из браузера / проводника).

> Подробности: debug-сборка автоматически подписывается встроенным отладочным ключом Android, поэтому сразу ставится на телефон.

## Сборка подписанного Release APK и автопубликация в BLACKGRAM APK BOT

Для публичного релиза и обновлений «поверх» без переустановки добавьте в GitHub (**Settings → Secrets and variables → Actions**):

### Variables (переменные)
- `SERVER_URL` — публичный HTTPS-адрес вашего backend BLACKGRAM (например `https://blackgram.example.com`).

### Secrets (секреты)
1. Сгенерируйте keystore (один раз на любом ПК с JDK):
   ```bash
   keytool -genkeypair -v -keystore blackgram-release.jks -alias blackgram -keyalg RSA -keysize 2048 -validity 10000
   base64 -w0 blackgram-release.jks
   ```
2. Добавьте секреты в GitHub:
   - `ANDROID_KEYSTORE_BASE64` — строка base64 из шага выше
   - `ANDROID_KEYSTORE_PASSWORD` — пароль хранилища
   - `ANDROID_KEY_ALIAS` — alias ключа (`blackgram`)
   - `ANDROID_KEY_PASSWORD` — пароль ключа
   - `CI_UPLOAD_TOKEN` — тот же токен, что указан в `.env` вашего сервера (опционально, для автозагрузки в `BLACKGRAM APK BOT`)

После этого при запуске **Android APK (Cloud Build)** с `auto` или `release` будет собран подписанный `blackgram-0.1.X-release.apk`, проверена подпись через `apksigner`, файл загрузится на ваш сервер (`/api/ci/releases`) и появится в артефактах `blackgram-apk`.
