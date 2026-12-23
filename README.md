# TioAnime Classic

Reconstrucción fiel de `base.apk` (`com.axiel7.tioanime3`, v3.1.2 / versionCode 36) en Kotlin con vistas XML.

## Origen

- Recursos propios de la app extraídos con apktool y filtrados por clausura de referencias (se descartaron los de librerías: AppCompat, Material, ExoPlayer, Cast, OneSignal…).
- Código reescrito a mano a partir de la salida de jadx. La app estaba compilada con R8: las clases de `com.axiel7.tioanime3.*` conservaban su nombre, pero fragments, adapters y la API estaban ofuscados en `j.b.a.*`. Cada archivo indica en su KDoc de qué clase ofuscada proviene.
- Salida cruda de la descompilación: `../_decompiled/` (`apktool/` y `jadx/`).

## Novedades para el usuario

### Reproductor

- **Reproductor nativo restaurado ("dash")**: la API ya no entrega el servidor dash. Ahora aparece un servidor **dash** que reproduce el video de YourUpload en el reproductor de la app. Los demás servidores (Tohru Plus, Mega, Voe, YourUpload) funcionan igual que antes.
- **Episodio anterior / siguiente** funcionan desde cualquier servidor.
- **Gestos**: deslizar en vertical por la mitad izquierda cambia el brillo y por la mitad derecha el volumen, con un indicador en pantalla.
- **Bloqueo de pantalla**: un candado oculta los controles e ignora los toques; se desbloquea con el botón que aparece al tocar la pantalla.
- **Imagen en imagen (PiP)**: botón en la barra superior o al salir de la app con el video en reproducción. Incluye control de reproducir/pausar en la ventana flotante.
- **Adelantar / retroceder** con iconos circulares estilo iPhone que muestran los segundos (5 s atrás, 15 s adelante, igual que antes) y una animación al tocarlos.

### Descargas

- **Descargas funcionando**: en el original los botones "Descargar" nunca hacían nada. Ahora se descarga el episodio (vía YourUpload) con el gestor de descargas de Android.
- **Pantalla de Descargas** agrupada por anime y número de episodio, con portada, progreso de la descarga y opción de borrar (pulsación larga). Los episodios descargados se reproducen sin conexión en el reproductor de la app.

### Cuenta y sincronización

- **Inicio de sesión corregido**: antes fallaba con "Error connecting to server" aunque los datos fueran correctos. Ahora también muestra mensajes de error claros (correo o contraseña inválidos, respuesta inesperada del servidor).
- **Credenciales cifradas**: el correo y la contraseña guardados se cifran con una clave del Android Keystore. No se incluyen en las copias de seguridad; tras restaurar una copia hay que volver a iniciar sesión.
- **Episodios vistos sincronizados entre dispositivos** (opcional): si se configura un proyecto Firebase propio y hay sesión iniciada. Sin sesión, nada sale del dispositivo.
- **Cerrar sesión** ya no cierra la app por completo.

### Navegación y contenido

- **Compartir anime**: genera un enlace a la página web pública de TioAnime, que funciona también para quien no tiene la app. Los enlaces antiguos (`tioanime.page.link`, servicio que Google cerró en 2025) se siguen abriendo.
- **Orden de episodios**: se puede alternar entre más recientes primero y más antiguos primero.
- **Emisión**: los animes que se emiten el domingo ahora aparecen (el original nunca los mostraba).
- **Información del anime**: la temporada y el estado se muestran correctamente (el original usaba el mismo dato para ambos).
- **Portadas, sinopsis y datos externos** vuelven a cargar: la API externa de la que dependían (Jikan v3) fue dada de baja y se migró a Jikan v4.

### General

- Compatible con versiones actuales de Android (target SDK 35) y librerías actualizadas (reproductor Media3, OneSignal 5).

## Compilar

Requiere JDK 17 y Android SDK 35. Antes de compilar, cada proyecto necesita archivos que **no están en el repositorio**:

| Archivo | Contenido |
|---|---|
| `local.properties` | `sdk.dir=...` y `tioanime.auth=<clave de la API de TioAnime>` |
| `app/google-services.json` | Configuración de Firebase |
| `app/watched-sync.json` (opcional) | Proyecto Firebase propio para sincronizar episodios vistos; sin él, la sincronización queda desactivada |


```
gradlew assembleDebug
```

## Cambios respecto al original (necesarios o correcciones de bugs)

| Original | Ahora | Motivo |
|---|---|---|
| ExoPlayer 2.13.3 | Media3 1.5 | ExoPlayer 2 está deprecado. En `player_controls.xml`, `exo_play`/`exo_pause` pasan a `exo_play_pause`. |
| OneSignal 4 (`setAppId`, `NotificationExtender`) | OneSignal 5 (`initWithContext`) | La API 4 ya no existe. El extender original no hacía nada, así que se eliminó. |
| Jikan v3 (`api.jikan.moe/v3`) | Jikan v4 | Jikan v3 fue dado de baja. |
| Librerías AndroidX de 2021 | Versiones actuales | targetSdk 35 |
| `google-services.json` (no está en el APK) | Reconstruido con los valores de `strings.xml` del APK | |
| Listener de la barra inferior | Reconstruido | R8 eliminó el cuerpo del método; se rehízo con la relación obvia menú → fragment. |
| Emisión: los animes de domingo nunca aparecían (`DAY_OF_WEEK - 1`) | Corregido | Bug del original |
| Info: la temporada y el estado usaban `season` para ambos | `season` → temporada, `status` → estado | Bug del original (jadx mostraba la lógica de temporadas corrupta) |
| Cerrar sesión llamaba a `Runtime.exit(0)` | Se quitó | Mala práctica; limpiar la pila de actividades es suficiente |

## Comportamiento que se mantiene a propósito

- **Enlaces desactivados**: el original consultaba `/api/user/{id}`, pero el callback siempre guardaba `false`, así que el botón "Enlaces" nunca hacía nada. Se respeta (`checkUserCanDownload` en `api/Network.kt`). Las descargas sí funcionan ahora, vía YourUpload (ver "Novedades para el usuario").
- Clave `auth` de la API (en `local.properties` como `tioanime.auth`, fuera del repositorio), API `https://tioanime.com/api/`, App ID de OneSignal y Firebase del APK.
- El extractor de Fembed (`femax20.com` → `fvs.io`) se portó tal cual, aunque probablemente esos dominios ya no funcionen.
