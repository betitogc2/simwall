# Textos listos para Google Play Console — SimWall

## 1. Ficha de la tienda (Español)

- **Nombre de la app (máx. 30 caracteres):**
  `SimWall - Filtro Dual SIM` *(25 caracteres)*

- **Descripción breve (máx. 80 caracteres):**
  `Filtra llamadas por separado en tu SIM física y tu eSIM con horarios y listas.` *(78 caracteres)*

- **Descripción completa:**
  > ¿Usas dos líneas en tu celular —una SIM física personal y una eSIM del trabajo— pero los bloqueadores normales te bloquean ambas? **SimWall** te da control total e independiente sobre cada tarjeta SIM y eSIM.
  >
  > **Funciones principales:**
  > • **Reglas independientes por línea (SIM física y eSIM):** permite solo contactos en tu SIM personal mientras dejas tu eSIM laboral sin bloqueos.
  > • **Números privados/ocultos por línea:** bloquéalos en tu línea personal y permítelos en tu línea de trabajo.
  > • **Horarios automáticos por SIM:** activa un horario laboral en tu eSIM para bloquear llamadas fuera de oficina o en fines de semana.
  > • **Rechazar o modo Anti-buzón:** cuelga al instante o usa el modo anti-buzón para evitar el desvío a buzón de voz.
  > • **Lista blanca y lista negra:** añade excepciones globales o solo para una SIM específica (compatible con prefijos internacionales como +52).
  > • **Historial claro por línea:** consulta qué línea recibió cada llamada, si fue permitida o bloqueada y el motivo exacto.
  > • **Privacidad total:** 100% local, sin anuncios, sin cuenta y sin conexión a internet.

---

## 2. Seguridad de datos (Data Safety)

- ¿Tu app recopila o comparte datos de usuario? → **No** (todo es 100% local).

---

## 3. Declaraciones importantes en Play Console

- **CallScreeningService (`ROLE_CALL_SCREENING`):** explica que la funcionalidad principal de SimWall es el filtrado de llamadas entrantes de forma independiente por SIM/eSIM.
- **Permisos sensibles (`READ_CALL_LOG`, `ANSWER_PHONE_CALLS`, `FOREGROUND_SERVICE_SPECIAL_USE`):**
  > SimWall utiliza `ROLE_CALL_SCREENING` junto con un monitor ligero por `subscriptionId` (`TelephonyCallback`) únicamente cuando el usuario lo activa, para identificar con precisión qué línea (SIM física o eSIM) recibe una llamada entrante en dispositivos donde `Call.Details.accountHandle` no está disponible antes de timbrar, y para aplicar la acción de rechazo o colgado configurada por el usuario en esa línea específica.

---

## 4. Archivos listos en esta carpeta

- `simwall-icon-512x512.png` → Ícono de la app (512 × 512 px)
- `simwall-feature-graphic-1024x500.png` → Gráfico de funciones (1024 × 500 px)
- `privacy-policy.html` → Política de privacidad lista para alojar gratis en GitHub Pages o Google Sites
- `SimWall-v1.0.0-release.aab` → Archivo para subir a Google Play Console
- `SimWall-v1.0.0-release.apk` → APK firmado de producción para instalar y probar en tu celular
