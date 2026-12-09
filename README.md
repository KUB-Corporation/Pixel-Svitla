# Pixel-Svitla

Графіки погодинних відключень електроенергії у Хмельницькій області.

## Архітектура

Cloudflare Worker перевіряє офіційну сторінку Хмельницькобленерго кожні 2 хвилини (`*/2 * * * *`). Якщо графік змінився, Worker оновлює `data/schedule.json` у GitHub через Contents API. GitHub Pages публікує вебсайт/PWA; активна вкладка опитує JSON кожні 2 хвилини. Нативний Android-застосунок у `android-app/` завантажує ті самі дані та також оновлює відкритий екран кожні 2 хвилини. Фоновий Android `WorkManager` перевіряє зміни з системним мінімальним інтервалом 15 хвилин.

```text
Хмельницькобленерго
        │ Cloudflare Worker (кожні 2 хв)
        ▼
GitHub data/schedule.json
        ├── GitHub Pages → PWA
        └── Android APK
```

## Швидкий запуск

### Веб/PWA

Відкрийте GitHub Pages: <https://kub-corporation.github.io/Pixel-Svitla/>.

Для локального перегляду з кореня репозиторію:

```powershell
python -m http.server 8000
```

Потім відкрийте <http://localhost:8000>. Для повноцінної роботи Service Worker використовуйте HTTPS або `localhost`.

### Android APK

Потрібні JDK 17 та Android SDK. Із каталогу `android-app/`:

```powershell
.\gradlew.bat assembleDebug
```

Поточний `data/schedule.json` автоматично додається до APK під час збірки. APK буде створено тут: `android-app/app/build/outputs/apk/debug/app-debug.apk`. У GitHub Actions збірка запускається для змін Android-коду або `data/schedule.json`.

## Налаштування Cloudflare Worker

1. Установіть Node.js та авторизуйте Wrangler: `npx wrangler login`.
2. Із `cloudflare-worker/` додайте секрет із правом `Contents: Read and write` для репозиторію:

   ```powershell
   npx wrangler secret put GITHUB_TOKEN
   ```

3. Переконайтеся, що KV namespace `SCHEDULE_KV` налаштований у `wrangler.toml`, і розгорніть Worker:

   ```powershell
   npx wrangler deploy
   ```

Секрет не зберігається в репозиторії. Для локального запуску використовуйте `cloudflare-worker/.dev.vars` і не додавайте цей файл до Git.

## Перевірки

```powershell
cd android-app
.\gradlew.bat assembleDebug
```

Запустити Worker-тести:

```powershell
cd cloudflare-worker
npm test
```

Перевірити стан розгортання можна запитом `GET /health` Worker-а.
