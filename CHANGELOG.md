## 2.1.3 — 2026-12-13
- Dashboard shows all 20 decoded PID cards by default, including unsupported and missing values; live valid/supported counts and PID hex identifiers.
- Optional favorites view; new preference key avoids hiding newly available cards after upgrade.
- Adapter benchmark and per-PID historical reliability remain pending. CI and physical validation pending.

## 2.1.2 — 2026-12-13
- Explicit ATCAF1 / ATCFC1 setup, with adapter replies recorded in RAW logs; unsupported commands remain visible.
- Display Android versionCode 23.
- CI and physical multiframe validation pending; no claim of repaired vehicle communication.

# Changelog
## 2.0 RC1
- Migrazione a Kotlin e Compose. Scansione automatica, dashboard configurabile, DTC e letture sperimentali DPF.
- Trasporto Bluetooth a comandi limitati. Rimossi input libero e interrogazioni proprietarie non documentate.
- Simulatore dinamico, viaggi locali, GPS opzionale, stime ed esportazione CSV/JSON.
- Wrapper Gradle, test JVM e build Actions. Corretto il campione CAN per C1234.
## 1.0 alpha · 1f2018b
- Prototipo Java con lettura manuale, scansione, demo e condivisione log.
