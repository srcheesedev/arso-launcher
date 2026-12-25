# Android Launcher

Launcher minimalista para Android, de código abierto (MIT). Sin anuncios, sin telemetría, sin red.

## Estado (v0.1.0)
- Lista A-Z de apps (`LauncherApps`), incluidos perfiles de trabajo.
- Barra lateral A-Z (toque o arrastre).
- Búsqueda sin acentos ni mayúsculas; *Enter* abre el primer resultado.
- Pulsación larga: ocultar/mostrar app e info de la app. Las apps ocultas aparecen al buscar.
- Cero trabajo en reposo: el callback de paquetes y los flujos solo viven mientras el launcher es visible.

Pendiente: packs de iconos (`:iconpacks`), widgets (`:widgets`), plegables (`:foldables`), `:macrobenchmark` y Baseline Profile, barra de estado/batería y tipografías.

## Módulos
- `:app` — Activity HOME y UI en Compose.
- `:core-launcher` — `LauncherApps`, lógica de lista (con tests), apps ocultas en DataStore.

## Compilar
Requiere JDK 21 y Android SDK 36.

```bash
./gradlew testDebugUnitTest lintDebug assembleRelease
```

## Contribuir
Gitflow (`feature/*` desde `develop`) y Conventional Commits. Ver `CLAUDE.md`.
