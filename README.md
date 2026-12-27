# SimWall — Filtro de Llamadas Multi-SIM y eSIM

Aplicación nativa de Android (**Kotlin + Jetpack Compose / Material 3**) diseñada para aplicar reglas de bloqueo **independientes por línea** en teléfonos Multi-SIM (SIM física y una o varias eSIMs).

> **Creada por `betitogc2` • Desarrollada con IA**

## Descargar última versión (APK)

- **Descarga directa (`v1.3.2`):** **[Descargar `SimWall-v1.3.2-release.apk`](https://github.com/betitogc2/simwall/raw/main/releases/SimWall-v1.3.2-release.apk)**
- **Notas de la versión:** [GitHub Releases (`v1.3.2`)](https://github.com/betitogc2/simwall/releases/latest)

## Características principales

- **Idioma inglés y español automático:** interfaz, notificaciones, simulador y motivos de bloqueo adaptados automáticamente al idioma del sistema.
- **Reglas independientes por SIM física y eSIM (`SimInspector`):** detecta automáticamente `SubscriptionInfo.isEmbedded` y operadora para configurar cada línea por separado (*Sin bloqueo*, *Solo agenda* o *Bloquear todo*).
- **Números privados/ocultos por línea:** bloquéalos en tu línea personal y permítelos en tu eSIM de trabajo.
- **Horarios automáticos por línea (`CallDecisionEngine`):** activa un horario laboral en tu eSIM para bloquear llamadas fuera de oficina o fines de semana.
- **Rechazar o modo Anti-buzón:** cuelga al instante o usa el modo *Anti-buzón* (contestar y colgar) para evitar desvíos al buzón de voz.
- **Lista blanca y lista negra:** excepciones globales o por SIM específica con normalización de prefijos (`+52` / 10 dígitos).
- **Historial detallado por línea:** muestra si la llamada entró por SIM física o eSIM, motivo y método de detección.

## Requisitos técnicos

- **Android mínimo:** Android 10 (API 29)
- **Target / Compile SDK:** Android 16 (API 36)
- **Package ID:** `com.simwall.callfilter`

## Compilación

```bash
./gradlew testDebugUnitTest
./gradlew bundleRelease assembleRelease
```
