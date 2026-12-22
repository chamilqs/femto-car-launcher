# Femto CR-V para Android 7

Edición 0.2 independiente en Java para API 24 y 25. Reutiliza el icono de
Femto y adapta su tablero a Android 7. El módulo original app conserva su
mínimo de Android 13. Este APK no incluye rutas, mapas sin conexión ni clima.

## Tablero y privacidad

- **Activar GPS** solicita ubicación precisa para mostrar la velocidad y centrar
  el mapa. Solo escucha el GPS mientras el tablero está visible. El guion indica
  velocidad desconocida. Descarta posiciones con más de 100 m de incertidumbre
  o 6 segundos de antigüedad. No guarda recorridos.
- **Activar mapa** permite descargar las imágenes visibles por HTTPS desde
  [OpenStreetMap](https://www.openstreetmap.org/copyright). El servidor recibe
  la IP y las zonas consultadas. La caché HTTP local de hasta 48 MiB puede
  revelar zonas visitadas. Para borrarla usa los ajustes de Android.
  Usa + y − para ajustar el zoom. El acceso Mapas abre una app externa.
- **Elegir música local** pide lectura del almacenamiento compartido para
  consultar canciones indexadas en MediaStore. La reproducción depende de la
  actividad y puede terminar si Android la destruye. Volver al audio del sistema
  detiene el archivo y devuelve los controles al reproductor externo.
- **Ajustes** permite cambiar unidades, color y modo diurno o nocturno del
  mapa, desactivar el GPS o el mapa y restaurar los accesos originales.

## Compilación

En Linux con JDK 17, zip, Android SDK Platform 24 y Build Tools 34.0.0,
define ANDROID_HOME y ejecuta `./build.sh` desde este directorio.
Puedes indicar BUILD_TOOLS y ANDROID_JAR para rutas alternativas.
El script ejecuta las pruebas de velocidad antes de empaquetar. El resultado es build/Femto-CRV.apk, firmado para pruebas con una clave local
en ~/.android/femto-debug.jks. No uses esta clave en producción.

## Prueba con el vehículo estacionado

Instala y abre Femto CR-V desde Aplicaciones. Si Android pide elegir inicio,
usa Solo una vez. Conserva el launcher de fábrica. Puedes rechazar ubicación y almacenamiento.
Los cuatro accesos iniciales dependen de las apps instaladas. Si falta una,
toca el acceso para asignar otra. Mantén pulsado para cambiar cualquier acceso.
Los controles multimedia dependen de que el reproductor acepte teclas Android.

En un emulador Android 7.1.1 x86 a 1024 × 600 y 160 dpi se verificó la
instalación, el inicio, la denegación de permisos, el mapa y su zoom, la
reproducción de un MP3, la pausa, el cambio de unidades y la persistencia de un acceso tras cerrar el proceso.
Para repetir la prueba, asigna Calculadora a Mapas, cierra y abre Femto y
comprueba que el primer botón abre Calculadora. Verifica por separado la
radio, Bluetooth, los mandos y la cámara de reversa en el equipo real antes
de considerar un cambio de inicio. Desinstala Femto CR-V desde Ajustes
para retirar el prototipo.


Para probar con GPS simulado en un emulador, activa la ubicación en Android
y el mapa en Femto. Ejecuta `adb -e emu geo fix -69.883 18.474 10 9 27`.
Espera 97 km/h o 60 mph. Desactiva la ubicación de Android y comprueba que
desaparecen la velocidad y el marcador.
