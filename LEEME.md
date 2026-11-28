# Mi Launcher (Android TV / Google TV)

## Generar el APK en GitHub

1. Descomprimí el .zip en tu computadora.
2. En GitHub creá un repositorio nuevo, preferentemente **privado** (incluye la clave de firma).
3. En el repositorio vacío elegí **uploading an existing file** y arrastrá el *contenido* de la carpeta
   `MiLauncher` (no el .zip ni la carpeta contenedora). Confirmá con **Commit changes**.
4. La carpeta `.github` suele estar oculta. Si no se subió: **Add file > Create new file**, escribí como
   nombre `.github/workflows/compilar-apk.yml`, pegá el contenido de ese archivo y confirmá.
5. Abrí la pestaña **Actions** y esperá a que "Compilar APK" termine en verde. Si no arrancó, elegilo y
   tocá **Run workflow**.
6. Entrá en esa ejecución y, abajo, en **Artifacts**, descargá `MiLauncher-apk`. Es un .zip que contiene
   `MiLauncher.apk`.

## Instalar en la TV

Copiá el APK a un pendrive o envialo a la TV, y abrilo con un administrador de archivos (hay que permitir
la instalación de apps desconocidas).

## Si Google Play Protect bloquea la instalación

Play Protect bloquea apps instaladas por fuera de la tienda que piden permisos delicados, como accesibilidad.
Desde la versión 1.4 ese permiso ya no está. Si aun así la bloquea, no hace falta desactivar Play Protect:
se puede apelar en https://developers.google.com/android/play-protect/warning-dev-guidance o instalar desde
una computadora con la depuración activada:

    adb connect IP_DE_LA_TV
    adb install -r MiLauncher.apk

## Uso

- Botón de entradas (arriba a la izquierda): abre el selector propio de la TV, si el fabricante lo permite.
- **+ Agregar apps** (en el inicio): marcar las favoritas.
- Mantener presionado **OK** sobre una app: favoritas, mover, ocultar, desinstalar (no disponible en apps de
  fábrica) o ver su información.
- Botón de controles deslizantes (arriba): fondo, tema, tamaño de íconos, reloj, apps ocultas y launcher predeterminado.
- **Inicio** estando en el launcher lleva a la barra superior (requiere que sea el launcher de inicio).
- El tema "Según el sistema" usa el modo oscuro si la TV no informa ninguno.

## Launcher original (si el botón Inicio abre el de fábrica)

En los ajustes del launcher, **Poner Mi Launcher predeterminado** y **Volver al launcher original** ejecutan
sus comandos en la propia TV (requieren la depuración activada).

1. En la TV activá las **Opciones para desarrolladores** y la **depuración por USB o por red**.
2. En Mi Launcher: ajustes del launcher > **Deshabilitar launcher original**.
3. Aceptá el aviso de depuración de la TV.

Para volver atrás: **Habilitar launcher original**. No desinstales Mi Launcher mientras el original esté
deshabilitado. Al terminar podés apagar la depuración.

### Desde una computadora (Linux, Fedora: `sudo dnf install android-tools`)

Si la app no logra conectarse, `adb tcpip 5555` habilita el puerto hasta el próximo reinicio:

    adb connect IP_DE_LA_TV
    adb tcpip 5555

Los mismos cambios, a mano (en Android TV el paquete es `com.google.android.tvlauncher`):

    adb shell pm disable-user --user 0 com.google.android.apps.tv.launcherx
    adb shell pm enable com.google.android.apps.tv.launcherx
