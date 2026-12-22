# Femto original en Android 7.1.1

Esta rama adapta el módulo `app` y conserva el tablero Compose de Femto. La opción
de compilación activa API 25, la compatibilidad con las bibliotecas Java y el
renderizador 2D de recorridos en lugar del componente Vulkan de 64 bits.
El paquete sigue siendo `io.github.seijikohara.femto`.

```sh
./gradlew -Pfemto.nougat=true :app:assembleStableRelease
```

El APK optimizado para uso diario (con R8 y reducción de recursos) queda en
`app/build/outputs/apk/stable/release/app-stable-release.apk`. Si no se definen
variables de firma de publicación, usa la misma clave local que la variante de
depuración (`:app:assembleStableDebug`), de modo que actualiza sobre una
instalación previa de pruebas sin perder los ajustes. Una instalación con otra
firma no admite esta actualización. Conserva los datos y el launcher de fábrica
al hacer las pruebas.

## Optimizaciones para pantallas Android 7.1.1

- La compilación release para API 25 activa R8 y reducción de recursos, pasando
  de ~37.6 MB (26 archivos DEX) a ~6.3 MB (2 archivos DEX) y reduciendo memoria
  y tiempo de arranque.
- En API < 31 (donde Android no soporta `RenderEffect`), las tarjetas dibujan
  directamente el fondo translúcido equivalente sin capturar el mapa como fuente
  de desenfoque ni crear una capa hardware adicional para el mapa raster 2D.
- `map/legacy.html` desplaza las teselas con `translate3d` sobre el contenedor,
  omite redibujados cuando la cámara no cambia y evita reasignar el lienzo de
  ruta cuando no hay ruta activa.
- Para ganar aún más fluidez en equipos con CPU/GPU limitadas (como Allwinner
  T3 / Mali-400), en **Ajustes → Apariencia** puedes cambiar las animaciones
  (`Motion`) a **Reducidas** o **Desactivadas** y desactivar las sombras de las
  tarjetas.

## Límites de compatibilidad

- En WebView anterior a Chromium 101 el mapa OSM utiliza la página local
  `map/legacy.html` con perspectiva 3D/2D configurable (Ajustes → Mapa →
  Inclinación), modo norte arriba o seguimiento del rumbo, modo claro/oscuro,
  arrastre manual, pulsación larga y trazado de rutas. Las teselas de
  [OpenStreetMap](https://www.openstreetmap.org/copyright) se guardan en una
  caché persistente en disco (`files/offline_raster_tiles`, hasta 250 MB) con
  respaldo automático de niveles de zoom anteriores al quedarse sin conexión,
  de modo que el mapa y el seguimiento GPS funcionan offline en las zonas ya
  visitadas. No reproduce edificios vectoriales 3D extruidos ni relieve DEM.
  La página original sigue activa en WebView moderno.
- En el dock, tocar los íconos de Wi-Fi y Bluetooth abre directamente los
  ajustes correspondientes del sistema; la pulsación larga sigue abriendo el
  menú de edición del dock.
- Android 7 no ofrece colores dinámicos del sistema. Se usan las paletas de
  reserva de Femto. Si el fondo dificulta la lectura, sube la opacidad de
  las tarjetas en Apariencia. El emulador se probó con aproximadamente 85 %.
- Algunos datos del diagnóstico y de intensidad de señal requieren Android
  posterior. La instalación automática de actualizaciones no se admite en API 25.
- En la pantalla real, prueba con el coche estacionado antes de seleccionar
  el inicio predeterminado. Verifica GPS, audio, mandos, cámara de reversa
  y retorno al launcher de fábrica. El emulador x86 no reproduce el hardware ARM.

## Repetir las pruebas en un emulador aislado

1. Crea un dispositivo x86 API 25 con pantalla 1024 × 600 a 160 dpi y arráncalo.
2. Instala el APK con `adb -e install --no-streaming -r app/build/outputs/apk/stable/debug/app-stable-debug.apk`.
3. Ejecuta `adb -e shell am start -W -n io.github.seijikohara.femto/.MainActivity`.
   Concede ubicación en el emulador. En Ajustes elige km/h y °C.
4. Envía `adb -e emu geo fix -69.8827 18.474 10 9 12`. Comprueba 43 km/h,
   el marcador y los botones de zoom. Reinicia el contador de viaje si el
   emulador saltó entre países durante la inicialización.
5. Desde Apps abre Calculadora y vuelve con Atrás. Reinicia Femto y verifica
   que las unidades elegidas se conservaron.
6. Con una sesión multimedia activa y permiso de acceso a notificaciones,
   comprueba título, pausa y reanudación. Esto prueba el control de sesiones,
   sin verificar la integración del equipo con la radio o Bluetooth del coche.

Pruebas del proyecto con un solo emulador conectado:

```sh
./gradlew -Pfemto.nougat=true :app:connectedStableDebugAndroidTest
./gradlew -Pfemto.nougat=true :app:testStableDebugUnitTest :app:lintStableDebug --continue
```
