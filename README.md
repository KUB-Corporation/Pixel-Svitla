<p align="center">
  <img src="img/icons/logo.svg" alt="Pixel-Svitla" width="88" height="88" />
</p>

<h1 align="center">Pixel-Svitla</h1>

<p align="center">
  Графіки погодинних відключень електроенергії у Хмельницькій області
  для вебу, PWA та Android.
</p>

<p align="center">
  <a href="https://github.com/KUB-Corporation/Pixel-Svitla/releases/latest">
    <img src="https://img.shields.io/github/v/release/KUB-Corporation/Pixel-Svitla?label=Android%20APK&style=for-the-badge" alt="Android APK release" />
  </a>
  <a href="https://github.com/KUB-Corporation/Pixel-Svitla/actions/workflows/build-android.yml">
    <img src="https://img.shields.io/github/actions/workflow/status/KUB-Corporation/Pixel-Svitla/build-android.yml?label=Android%20build&style=for-the-badge" alt="Android build status" />
  </a>
  <a href="https://kub-corporation.github.io/Pixel-Svitla/">
    <img src="https://img.shields.io/website?url=https%3A%2F%2Fkub-corporation.github.io%2FPixel-Svitla%2F&label=Web%20app&up_message=online&style=for-the-badge" alt="Web app status" />
  </a>
  <img src="https://img.shields.io/badge/Cloudflare%20Worker-Cron%20%2F2%20min-F38020?logo=cloudflare&logoColor=white&style=for-the-badge" alt="Cloudflare Worker schedule" />
  <img src="https://img.shields.io/badge/Android-1.0.0-6852F0?style=for-the-badge" alt="Android app version" />
  <img src="https://img.shields.io/badge/license-not%20specified-lightgrey?style=for-the-badge" alt="License not specified" />
</p>

<p align="center">
  <a href="https://kub-corporation.github.io/Pixel-Svitla/"><strong>Відкрити вебсайт / PWA</strong></a>
  ·
  <a href="https://github.com/KUB-Corporation/Pixel-Svitla/releases/latest/download/Pixel-Svitla.apk"><strong>Завантажити Android APK</strong></a>
</p>

---

## Можливості

- Графіки для 12 підчерг Хмельницькобленерго — від `1.1` до `6.2`.
- Поточний стан електропостачання, таймер до наступної зміни та добовий таймлайн.
- Перегляд графіків за вчора, сьогодні й завтра, статистика годин та ручне оновлення.
- Встановлення як PWA та кешування оболонки для офлайн-відкриття.
- Android-додаток на Kotlin і Jetpack Compose з локальним кешем, фоновим оновленням та системними сповіщеннями.
- Сповіщення про новий графік на завтра, зміни розкладу, переходи стану та попередження за 15 хвилин до відключення.

> У браузері автоматичні сповіщення працюють, поки сторінка відкрита й активна. Статичний сайт не може гарантувати фоновий push після закриття браузера. Android фонові перевірки виконує через WorkManager; їхній час може коригуватися системою.

## Як працює синхронізація

```text
Хмельницькобленерго
        │
        ▼
Cloudflare Worker (Cron кожні 2 хвилини)
        │
        ├── порівняння стану в Cloudflare KV
        └── зміни графіка → GitHub Contents API → data/schedule.json
                                                   │
                           ┌───────────────────────┴────────────────────┐
                           ▼                                            ▼
                    GitHub Pages / PWA                         Android APK
                                                               WorkManager
```

Worker отримує дані з джерела, формує графіки для підчерг і зберігає стан у KV. Якщо графік змінився, Worker оновлює [`data/schedule.json`](data/schedule.json) у гілці `main`; вебклієнт та Android завантажують актуальний JSON. Нативний застосунок має локальну копію даних для роботи без мережі.

**Примітка щодо розгортання:** cron у `cloudflare-worker/wrangler.toml` налаштований на 2 хвилини. Публічний Worker endpoint `/schedule.json` під час останньої перевірки повертав `404`; застосунок використовує GitHub Raw як джерело/fallback. Для перевірки deployment відкрийте `/health` після розгортання Worker.

## Структура репозиторію

| Шлях | Призначення |
| --- | --- |
| `index.html`, `css/`, `js/` | Адаптивний вебінтерфейс і клієнтська логіка |
| `manifest.webmanifest`, `sw.js`, `img/icons/` | PWA, Service Worker та іконки |
| `data/schedule.json` | Актуальні дані графіка |
| `status.json` | Сумісний локальний файл даних, підключений у `config.js` |
| `android-app/` | Нативний Android-застосунок на Kotlin / Jetpack Compose |
| `cloudflare-worker/` | Worker для отримання, порівняння та синхронізації графіка |
| `.github/workflows/pages.yml` | Публікація сайту на GitHub Pages |
| `.github/workflows/build-android.yml` | Збірка APK, GitHub Release та Actions artifact |

## Розробка

### Вебсайт

Проєкт не потребує кроку збірки: відкрийте `index.html` через локальний HTTP-сервер. Для коректної перевірки PWA потрібен HTTPS або `localhost`.

### Cloudflare Worker

Потрібні Node.js, обліковий запис Cloudflare та GitHub token із правом запису вмісту репозиторію.

```powershell
cd cloudflare-worker
npm install
npx wrangler secret put GITHUB_TOKEN
npx wrangler deploy
```

Namespace KV `SCHEDULE_KV` і його binding задаються у `wrangler.toml`. Перевірка стану: `GET /health`; ручна синхронізація: `POST /trigger` із заголовком `Authorization: Bearer <GITHUB_TOKEN>`.

### Android APK

Потрібні JDK 17, Android SDK та Gradle 8.9 або сумісний. Локальна debug-збірка:

```powershell
cd android-app
gradle assembleDebug
```

APK з'явиться в `app/build/outputs/apk/debug/app-debug.apk`. Workflow автоматично збирає застосунок при змінах у `android-app/` і за ручним запуском; готовий файл публікується як `Pixel-Svitla.apk` у [GitHub Releases](https://github.com/KUB-Corporation/Pixel-Svitla/releases/latest) та як Actions artifact.

## Ліцензія

Ліцензію репозиторію не зазначено. До її додавання використання та повторне поширення матеріалів не надається на умовах відкритої ліцензії.
