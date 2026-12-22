# Femto CR-V para Android 7

Prototipo independiente en Java para API 24 y 25. Reutiliza el icono de Femto.
El módulo original app conserva su mínimo de Android 13. Este APK no incluye
el mapa integrado, el clima, las rutas ni los demás servicios de Femto.

## Compilación

En Linux con JDK 17, zip, Android SDK Platform 24 y Build Tools 34.0.0,
define ANDROID_HOME y ejecuta `./build.sh` desde este directorio.
Puedes indicar BUILD_TOOLS y ANDROID_JAR para rutas alternativas.
El resultado es build/Femto-CRV.apk, firmado para pruebas con una clave local
en ~/.android/femto-debug.jks. No uses esta clave en producción.

## Prueba con el vehículo estacionado

Instala y abre Femto CR-V desde Aplicaciones. Si Android pide elegir inicio,
usa Solo una vez. Conserva el launcher de fábrica. El APK no pide permisos.
Los cuatro accesos iniciales dependen de las apps instaladas. Si falta una,
toca el acceso para asignar otra. Mantén pulsado para cambiar cualquier acceso.
Los controles multimedia dependen de que el reproductor acepte teclas Android.

En un emulador Android 7.1.1 x86 a 1024 × 600 y 160 dpi se verificó la
instalación, el inicio y la persistencia de un acceso tras cerrar el proceso.
Para repetir la prueba, asigna Calculadora a Mapas, cierra y abre Femto y
comprueba que el primer botón abre Calculadora. Verifica por separado la
radio, Bluetooth, los mandos y la cámara de reversa en el equipo real antes
de considerar un cambio de inicio. Desinstala Femto CR-V desde Ajustes
para retirar el prototipo.
