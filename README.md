# SAKO Energy

Monitor Android nativo para baterías inteligentes **SAKO LiFePO4 (BMS JBD/Xiaoxiang por BLE)** construido con **Kotlin**, **Jetpack Compose** y una interfaz moderna estilo Apple iOS (tema claro por defecto y modo oscuro OLED optimizado).

## Descarga directa (APKs compiladas)

Ambas versiones compiladas se encuentran en la carpeta `releases/`:

- **`releases/SAKO-Energy-release-optimized.apk`** (**2.1 MB**) — Compilación **release optimizada** con R8, recorte de recursos y perfil ART para arranque y animaciones mucho más rápidas (firmada con la clave de prueba del proyecto para instalación directa; para publicar en Google Play, fírmala con tu propia clave de subida).
- **`releases/SAKO-Energy-debug.apk`** (**20 MB**) — Compilación **debug** con información completa de depuración.

> Para instalarlas en Android, descarga el archivo `.apk` desde `releases/` y habilita la instalación desde fuentes desconocidas en tu navegador o gestor de archivos.

## Características principales

- **Conexión Bluetooth Low Energy (BLE) + Emparejados + Fallback BT clásico**:
  - Compatible con perfiles estándar BMS JBD/Xiaoxiang (`0xFF00`, `0xFFE0` y Nordic UART).
  - Muestra directamente los dispositivos **emparejados en los ajustes del teléfono** (ideal para **Huawei Nova 13i / EMUI**).
  - Incluye escaneo BLE agresivo compatible con BLE 4.x, búsqueda BT clásica de respaldo, aviso de Ubicación (GPS) si está desactivada y reconexión automática rápida tras cortes o errores GATT 133.
- **Historial real persistente**: Al registrar una batería real se desactiva y limpia el modo simulación automáticamente, guardando hasta **14 días** de muestras reales (rangos `1m`, `15m`, `1h`, `24h`, `7d`).
- **Widgets redimensionables y apilables** (MagicOS / Honor Magic 6 Pro, One UI y Android 12+):
  - **Mini (2×1)**, **Compacta (2×2)**, **Barra (4×1)** y **Panel (4×2)** con diseño responsivo (`SizeF`) para redimensionar y apilar junto con otras tarjetas del sistema.
  - Personalización en vivo desde **Ajustes**: estilo de tarjeta (Auto / Claro / Oscuro / Cristal), bordes y datos visibles.
- **Rendimiento fluido e interfaz adaptable**: Animaciones en fase de dibujo (`Canvas`/`graphicsLayer`), pausadas en segundo plano, tema oscuro OLED sin sombras pesadas y encapsulación responsiva de texto (`FlowRow`, `BoxWithConstraints` y elipsis) para pantallas compactas o escalado de fuente en **Huawei Nova 13i / EMUI**.
- **Banner rápido de reconexión**: Cuando se pierde la conexión con una batería real guardada, la pantalla principal ofrece un acceso directo de **Reconectar** adaptable al ancho de pantalla y tamaño de fuente.
- **Modo Simulación interactivo**: Disponible manualmente para probar la interfaz con un paquete 16S LiFePO4 (51.2 V · 100 Ah) si no hay batería física registrada.

## Requisitos y compilación local

- **Android Studio** (AGP y JDK 11+ compatibles)
- **Android SDK** `minSdk 24` / `targetSdk 37`

```bash
# Debug
./gradlew :app:assembleDebug

# Release optimizada (con R8 y shrinkResources)
./gradlew :app:assembleRelease
```
