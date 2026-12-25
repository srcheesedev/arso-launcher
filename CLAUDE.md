# CLAUDE.md

## Propósito del proyecto
Launcher minimalista para Android estilo Niagara, de **código abierto bajo licencia MIT**, enfocado en:
- **Eficiencia y bajo consumo** como restricción de diseño #1.
- **Soporte nativo para plegables** (perfiles independientes por postura/pantalla).
- **Personalización sin muros de pago**: packs de iconos (ADW/Nova/Apex), `AppWidgetHost` con control fino de espacio, barra lateral A-Z, ocultación de barra de estado, indicador de batería reubicable, tipografías locales y ocultación de apps.
- Sin anuncios, sin telemetría ni dependencias de red en el flujo principal.

## Licencia y código abierto (MIT)
- Todo el código del repositorio se distribuye bajo la **licencia MIT** (`LICENSE` en la raíz).
- No incorporar dependencias, assets, tipografías o snippets con licencias incompatibles o restrictivas (p. ej. GPL/AGPL) sin confirmación explícita.
- Mantener la documentación, comentarios clave y `README.md` claros para facilitar contribuciones externas.

## Flujo de trabajo con Git (Gitflow)
- **Ramas principales:**
  - `main`: código estable y listo para release; cada versión publicada lleva su tag semántico (`vX.Y.Z`). Prohibido commitear directamente aquí.
  - `develop`: rama de integración continua de las próximas características.
- **Ramas de trabajo:**
  - `feature/<nombre-corto>`: se crean desde `develop` y se fusionan de vuelta en `develop` mediante Pull Request.
  - `release/vX.Y.Z`: se crean desde `develop` para estabilización y bump de versión; se fusionan en `main` (con tag) y de vuelta en `develop`.
  - `hotfix/<nombre-corto>`: se crean desde `main` solo para fallos críticos en producción; se fusionan en `main` y `develop`.
- **Commits:** seguir Conventional Commits (`feat:`, `fix:`, `perf:`, `refactor:`, `test:`, `docs:`, `chore:`).
- Antes de crear o cambiar ramas, verificar `git status` y no realizar pushes forzados sobre `main` o `develop`.

## Estructura de módulos (Gradle KTS)
- `:app` — Activity principal (`HOME`/`DEFAULT`), navegación mínima, configuración de tema/inmersión, ensamblaje de pantallas y empaquetado R8/Baseline Profiles.
- `:core-launcher` — `LauncherApps`, perfiles de trabajo/espacio privado, `BroadcastReceiver` acotados al ciclo de vida, modelos de dominio.
- `:iconpacks` — Descubrimiento de packs, parser XML (`appfilter.xml`), caché en disco/memoria por densidad y tamaño final, invalidación segura.
- `:widgets` — `AppWidgetHost`, `AppWidgetManager`, persistencia de layout/márgenes/escalas y reutilización segura de hosts entre cambios de configuración.
- `:foldables` — `WindowInfoTracker`, `FoldingFeature`, cálculo de zonas seguras respecto a la bisagra y resolución de perfiles de layout.
- `:macrobenchmark` — Pruebas de arranque en frío, scroll/jank y trazas de rendimiento (no entra en el APK de usuario).

## Reglas de eficiencia y batería (no negociables)
- **Cero trabajo en reposo**: prohibidos `ForegroundService`, `WorkManager` periódico, alarmas recurrentes o collectors infinitos cuando el launcher no está visible.
- **Ciclo de vida estricto**: registrar receptores (batería, cambios relevantes) en visibilidad activa (`repeatOnLifecycle` / `ON_RESUME`–`ON_PAUSE` o `ON_START`–`ON_STOP` según API) y liberar referencias pesadas al salir.
- **Caché de iconos**: nunca decodificar drawables grandes en cada frame; persistir bitmaps/drawables ya escalados al tamaño exacto de destino.
- **Persistencia ligera**: DataStore Preferences para ajustes simples; Room solo para entidades estructuradas (perfiles por postura, overrides de apps/widgets).

## Convenciones de Kotlin y Jetpack Compose
- Separar **estado inmutable** (`UiState`) y eventos (`onEvent`) de los composables; evitar lógica de I/O o reflexión dentro de funciones `@Composable`.
- Usar `key` estables en listas (`LazyColumn`/`LazyRow`) y `derivedStateOf` para estados derivados de scroll o búsqueda.
- Priorizar animaciones en `graphicsLayer` y respetar ajustes de reducción de movimiento del sistema.
- Mantener **R8 full mode** activo y revisar reglas de keep para `AppWidgetHost` y reflexión mínima si aplica.

## Plegables y pantallas grandes
- Reaccionar a `WindowLayoutInfo` (`FLAT`, `HALF_OPENED`, cubierta vs. interior) sin destruir ni recargar innecesariamente los widgets.
- Resolver siempre un perfil efectivo (márgenes, ancho máximo, lado de la barra A-Z, visibilidad de widgets) combinando postura actual y preferencias del usuario.
- Evitar que contenido interactivo o widgets queden atrapados sobre la bisagra.

## Flujo de trabajo para cambios
1. Crear o situarse en la rama Gitflow correspondiente (`feature/...`, `release/...` o `hotfix/...`).
2. Proponer el plan de archivos/módulos y el impacto en memoria, recomposiciones y *wakeups* antes de tocar código complejo.
3. Implementar cambios acotados al módulo correspondiente.
4. Añadir o actualizar tests unitarios para parsers, cachés y resolución de perfiles de plegable.
5. Ejecutar los comandos de verificación y reportar resultados reales (sin asumir que pasan).

## Comandos de verificación
Ejecutar desde la raíz del repo (ajustar `./gradlew` si usas Gradle wrapper local):

```bash
# Compilación y análisis estático rápido
./gradlew testDebugUnitTest lintDebug

# Build release con R8 (comprobar reglas y tamaño)
./gradlew assembleRelease

# Macrobenchmark (requiere dispositivo/emulador conectado con depuración)
./gradlew :macrobenchmark:connectedCheck

# Generación de Baseline Profile (cuando aplique)
./gradlew :app:generateBaselineProfile
