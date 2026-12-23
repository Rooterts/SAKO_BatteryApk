# SAKO Energy

Monitor Android nativo para baterías inteligentes **SAKO LiFePO4 (BMS JBD/Xiaoxiang por BLE)** construido con **Kotlin**, **Jetpack Compose** y una interfaz moderna estilo Apple iOS (tema claro por defecto y modo oscuro OLED opcional).

## Descarga directa (APK compilada)

La versión debug ya compilada se encuentra incluida en este repositorio:

- **`releases/SAKO-Energy-debug.apk`** (~20 MB)

> Para instalarla en Android, descarga el archivo `.apk` desde `releases/` y habilita la instalación desde fuentes desconocidas en tu navegador o gestor de archivos.

## Características principales

- **Conexión Bluetooth Low Energy (BLE) real**: Compatible con los perfiles estándar de BMS JBD/Xiaoxiang (`0xFF00`, `0xFFE0` y Nordic UART).
- **Modo Simulación interactivo**: Incluye un paquete 16S LiFePO4 (51.2 V · 100 Ah) claramente identificado para probar la interfaz sin una batería física conectada.
- **Monitorización en vivo**: Anillo de estado de carga (SoC), flujo de energía animado, potencia, corriente, voltaje y temperaturas.
- **Ecualizador de celdas**: Vista detallada del voltaje individual de cada celda y su dispersión.
- **Historial y analíticas**: Registro local persistente con **Room** y gráficas interactivas de telemetría.
- **Widgets de pantalla de inicio**:
  - **Compacto (2×2)** y **Panel completo (4×2)** con sincronización en vivo del estado y del tema claro/oscuro.
  - Botones rápidos de **Añadir** directamente desde la pestaña de **Ajustes**.
- **Auto-conexión BLE**: Opción en **Ajustes** para reconectarse automáticamente (usando `autoConnect` de bajo consumo de Android) a la última batería SAKO guardada cuando vuelve a estar cerca.

> **Nota sobre segundo plano**: En Android moderno, detectar continuamente una batería *nueva* no vinculada o mantener una reconexión constante con la app totalmente cerrada requiere un servicio en primer plano.

## Requisitos y compilación local

- **Android Studio** (con AGP y JDK 11+ compatibles)
- **Android SDK** `minSdk 24` / `targetSdk 37`

```bash
./gradlew :app:assembleDebug
```

El APK generado se guarda en `app/build/outputs/apk/debug/app-debug.apk`.
