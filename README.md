# Pixel-Svitlo

<div align="center">

[![Cloudflare Workers](https://img.shields.io/badge/Cloudflare-Workers-F38020?logo=cloudflare&logoColor=white)](https://workers.cloudflare.com/)
[![PWA](https://img.shields.io/badge/PWA-enabled-5A0FC8?logo=pwa&logoColor=white)](https://web.dev/progressive-web-apps/)
[![Vanilla JS](https://img.shields.io/badge/JavaScript-Vanilla-F7DF1E?logo=javascript&logoColor=222222)](https://developer.mozilla.org/docs/Web/JavaScript)
[![License: MIT](https://img.shields.io/badge/License-MIT-2EA44F.svg)](LICENSE)
[![Status](https://img.shields.io/badge/Status-production-2EA44F)](https://pixel-svitla.pixel-svitla.workers.dev/)

<br>

**Веб-PWA та API для відстеження погодинних графіків відключень електроенергії в Хмельницькій області.**

[Відкрити продакшн-сайт](https://pixel-svitla.pixel-svitla.workers.dev/) · [API графіка](https://pixel-svitla.pixel-svitla.workers.dev/api/schedule.json)

</div>

Pixel-Svitlo показує актуальний стан світла для 12 черг Хмельницької області, графіки на сьогодні та завтра, час наступної зміни і зміни відключень за даними Хмельницькобленерго.

Сайт повністю розміщений на Cloudflare. GitHub використовується лише як сховище вихідного коду: він не публікує сайт, не запускає деплой і не є джерелом графіка.

## Архітектура

```mermaid
flowchart LR
    S["Хмельницькобленерго<br/>hoe.com.ua"] -->|"запит кожні 15 хв"| W["Cloudflare Worker"]
    W -->|"збереження актуального JSON"| K["Cloudflare KV"]
    K -->|"GET /api/schedule.json"| A["Static Assets"]
    A -->|"інтерфейс і PWA"| P["Веб / PWA"]
    K -->|"JSON через тот же домен"| X["Android APK / сторонні клієнти"]

    G["GitHub: чистий бекап коду"] -.->|"ручний push"| K
```

Worker має Cron Trigger `*/15 * * * *`, оновлює лише Cloudflare KV і повертає JSON з `application/json`, `Cache-Control` та `Access-Control-Allow-Origin: *`. PWA перевіряє оновлення кожні 15 хвилин, при поверненні вкладки та у мережі автоматично, а Service Worker зберігає оболонку й останні дані для офлайн-доступу.

## Можливості

- Поточний стан і час найближчої зміни.
- Графіки на вчора, сьогодні та завтра.
- Графічна шкала, інтервали та попередні зміни графіка.
- Вибір черги 1.1–6.2 та локальне збереження налаштувань.
- Автоматичне оновлення кожні 15 хвилин.
- Офлайн-кеш через PWA Service Worker.
- Модальні шторки з плавними анімаціями та свайпом.
- CORS-доступ до API для майбутнього Android APK і сторонніх клієнтів.

## Структура проєкту

```text
Pixel-Svitla/
├── index.html                 # Точка входу PWA
├── manifest.webmanifest       # Метадані встановлюваного застосунку
├── sw.js                      # Service Worker і офлайн-кеш
├── .editorconfig              # Єдина стилізація текстових файлів
├── .gitignore                 # Чистота локального й Git репозиторію
├── LICENSE                    # MIT license
├── css/
│   ├── index.css              # Підключення CSS-модулів
│   ├── core/                  # Reset, змінні, шрифти, layout
│   ├── header/                # Хедер і кнопки
│   ├── sidebar/               # Hero-картка й швидкі дії
│   ├── main/                  # Графік, інтервали та перемикачі днів
│   └── modals/                # Шторки, налаштування, черги, toast
├── js/
│   ├── config.js              # API endpoint і параметри оновлення
│   ├── core/                  # Storage, час і UI helper-и
│   ├── header/                # Хедер, черги й модальні контролери
│   ├── sidebar/               # Поточний стан у sidebar
│   ├── main/                  # Timeline, інтервали й завантаження графіка
│   └── modals/                # Налаштування та сповіщення
├── cloudflare-worker/
│   ├── src/index.js           # Парсер, cron, KV та API
│   ├── test/worker.test.js    # Тести парсера й синхронізації
│   ├── wrangler.toml          # Worker, Cron, Assets і KV binding
│   ├── package.json
│   └── package-lock.json
├── fonts/                     # Локальні шрифти й ліцензії OFL
└── img/icons/                 # Єдине сховище PWA і favicon іконок
```

## Локальний запуск

Потрібні Node.js 20+ та npm.

```powershell
cd C:\Users\andri\Desktop\Pixel-Svitla-v2
cd cloudflare-worker
npm ci
npm test
npx wrangler login
npx wrangler dev
```

Локальний Worker і PWA доступні виведеним Wrangler URL. Для перевірки лише статичного фронтенду можна використовувати будь-який HTTPS або localhost-сервер:

```powershell
cd C:\Users\andri\Desktop\Pixel-Svitla-v2
python -m http.server 8000
```

Відкрити: http://localhost:8000

## Деплой Cloudflare

Перед деплоєм перевірте назву Worker, Cron Trigger і KV binding у `cloudflare-worker/wrangler.toml`.

```powershell
cd C:\Users\andri\Desktop\Pixel-Svitla-v2\cloudflare-worker
npm ci
npm test
npx wrangler deploy
```

Після деплою перевірте:

- Сайт: https://pixel-svitla.pixel-svitla.workers.dev/
- Health: https://pixel-svitla.pixel-svitla.workers.dev/health
- Дані: https://pixel-svitla.pixel-svitla.workers.dev/api/schedule.json

## GitHub як сховище коду

GitHub не використовується як хостинг, CDN даних, джерело PWA чи CI/CD-платформа для Cloudflare. Релізний потік:

```powershell
git add -A
git commit -m "feat: update production PWA"
git push origin main

cd cloudflare-worker
npx wrangler deploy
```

## Ліцензія

Код поширюється за ліцензією [MIT](LICENSE). Ліцензії локальних шрифтів знаходяться у [fonts/licenses/](fonts/licenses/).
