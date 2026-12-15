# Vendored libraries

Served as static files, so the app needs no build step and no CDN.

- `alpine-3.17.6.min.js`: [Alpine.js](https://alpinejs.dev) 3.17.6, `dist/cdn.min.js` from the npm package `alpinejs`. MIT License, Copyright (c) 2019-2025 Caleb Porzio and contributors.

To upgrade, replace the file with a newer `dist/cdn.min.js`, rename it with the new version, and update the `<script>` tags that load it.
