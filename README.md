<div align="center">
  <img src="img/icons/logo.svg" alt="Pixel-Svitla" width="300" />
  <h1>Pixel-Svitla</h1>
  <p>Графіки погодинних відключень електроенергії у Хмельницькій області</p>

  [![Cloudflare Worker](https://img.shields.io/badge/Cloudflare_Worker-cron_%2A%2F2_min-F38020?logo=cloudflare&logoColor=white)](cloudflare-worker/wrangler.toml)
  [![GitHub Pages](https://github.com/KUB-Corporation/Pixel-Svitla/actions/workflows/pages.yml/badge.svg?branch=main)](https://github.com/KUB-Corporation/Pixel-Svitla/actions/workflows/pages.yml)
  [![Android Build](https://github.com/KUB-Corporation/Pixel-Svitla/actions/workflows/build-android.yml/badge.svg?branch=main)](https://github.com/KUB-Corporation/Pixel-Svitla/actions/workflows/build-android.yml)
  [![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)

  **[Відкрити вебзастосунок](https://kub-corporation.github.io/Pixel-Svitla/)**
</div>

## Огляд

Pixel-Svitla показує графіки погодинних відключень для черг Хмельницької області у вебзастосунку/PWA та нативному Android-застосунку. Джерелом графіків є [Хмельницькобленерго](https://hoe.com.ua/page/pogodinni-vidkljuchennja); опубліковані дані спільні для обох клієнтів.

## Архітектура

```mermaid
flowchart LR
    H["hoe.com.ua<br/>графік відключень"] -->|"перевірка кожні 2 хв"| W["Cloudflare Worker"]
    W -->|"GitHub Contents API"| D["GitHub<br/>data/schedule.json"]
    D -->|"raw JSON"| P["GitHub Pages<br/>PWA"]
    D -->|"вбудовані дані + оновлення"| A["Нативний Android APK"]
```

Worker запускається за cron `*/2 * * * *`, зберігає стан у Cloudflare KV та оновлює `data/schedule.json` у GitHub лише коли дані змінилися. Відкрита вкладка вебзастосунку перевіряє оновлення кожні дві хвилини. Android-застосунок містить актуальні на момент збірки дані та може отримувати нові; фоновий періодичний моніторинг Android залежить від системних обмежень.

## Можливості

- Поточний стан електропостачання, найближча зміна та лічильник часу.
- Графіки для черг і підчерг, включно з попередніми відключеннями та зміщеннями.
- Вебзастосунок, який можна встановити як PWA, та нативний Android-застосунок.
- Android-сповіщення про зміни стану й розклад.
- Спільне JSON-джерело даних та автоматичне оновлення через Cloudflare Worker.

## Структура проєкту

| Шлях | Призначення |
| --- | --- |
| `index.html`, `js/`, `css/` | Вебзастосунок |
| `manifest.webmanifest`, `sw.js` | Налаштування PWA та Service Worker |
| `img/`, `fonts/` | Іконки, логотипи та шрифти |
| `data/schedule.json` | Актуальні дані графіка |
| `cloudflare-worker/` | Worker, cron, KV та тести |
| `android-app/` | Нативний Android-застосунок і Gradle wrapper |
| `.github/workflows/` | Перевірки, GitHub Pages та збірка APK |

## Швидкий старт

### Вебзастосунок

Відкрийте [Pixel-Svitla на GitHub Pages](https://kub-corporation.github.io/Pixel-Svitla/). Для локального перегляду з кореня репозиторію запустіть:

```powershell
python -m http.server 8000
```

Перейдіть на <http://localhost:8000>. Service Worker працює на `localhost` або HTTPS.

### Збірка Android APK

Потрібні JDK 17 та Android SDK. У PowerShell з кореня репозиторію:

```powershell
cd android-app
.\gradlew.bat assembleDebug
```

APK з'явиться у `android-app/app/build/outputs/apk/debug/app-debug.apk`. Збірка автоматично пакує `data/schedule.json` у застосунок. У GitHub Actions APK також публікується як артефакт і завантажується до GitHub Release `latest`.

### Перевірки локально

```powershell
cd cloudflare-worker
npm ci
npm test
cd ..
node .github/scripts/validate-schedule.mjs
```

CI також перевіряє синтаксис та лінтує JavaScript. Файли шрифтів у `fonts/` мають окремі ліцензії OFL у `fonts/licenses/`.

## Розгортання Cloudflare Worker

1. Встановіть Node.js і авторизуйте Wrangler: `npx wrangler login`.
2. Створіть fine-grained GitHub token лише для `KUB-Corporation/Pixel-Svitla` із дозволом **Contents: Read and write** (дозвіл Metadata надається автоматично).
3. У каталозі `cloudflare-worker/` передайте токен у секрет Cloudflare:

   ```powershell
   npx wrangler secret put GITHUB_TOKEN
   ```

4. Перевірте налаштування KV namespace `SCHEDULE_KV` у `wrangler.toml` та розгорніть Worker:

   ```powershell
   npx wrangler deploy
   ```

Не додавайте токен до Git. Для локального запуску Worker використовуйте `cloudflare-worker/.dev.vars`; цей файл ігнорується Git.

## Автоматизація

- `validate.yml` перевіряє JavaScript і Worker-тести для змін коду.
- `validate-schedule.yml` перевіряє `data/schedule.json` при його зміні, без запуску лінтера та Android-збірки.
- `pages.yml` публікує вебзастосунок на GitHub Pages.
- `build-android.yml` збирає Android APK при змінах `android-app/` або самого workflow. Оновлення лише `data/schedule.json`, які надходять від Worker, не запускають збірку APK.

## Внесок і безпека

Перед створенням pull request перегляньте [CONTRIBUTING.md](CONTRIBUTING.md). Інструкції з приватного повідомлення про вразливості наведені у [SECURITY.md](SECURITY.md).

## Ліцензія

Проєкт поширюється за ліцензією [MIT](LICENSE).
