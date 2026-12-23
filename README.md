# Fit: Rust + Kotlin
Nueva implementación independiente de Fere Fit V5.6.74. Referencia analizada: paquete com.czw.freefit, API mínima 24, objetivo 36; archivo decompilado con 261 métodos fallidos. Se identificaron com.zwzn.fitble, com.jieli.jl_rcsp y com.jieli.jl_bt_ota. No se redistribuye el código decompilado ni sus recursos en este repositorio público.
## Primera fase
El núcleo implementa decodificación del servicio estándar BLE Heart Rate Measurement (no se afirma que el reloj original lo soporte). Kotlin expone un puente JNI y una pantalla inicial. La pantalla no conecta todavía a un reloj.
## Compilación
Requiere JDK 17, Gradle 8.9, Android SDK 35, NDK y Rust. Desde la raíz del repositorio:
- cargo test --manifest-path native/Cargo.toml
- cargo install cargo-ndk
- rustup target add aarch64-linux-android armv7-linux-androideabi x86_64-linux-android
- cd native && cargo ndk -t arm64-v8a -t armeabi-v7a -t x86_64 -o ../app/src/main/jniLibs build --release && cd ..
- gradle :app:assembleDebug
SDK 35 es una base inicial, no paridad con el SDK 36 original. No hay wrapper aún.
## Próximos pasos
Inventariar UUID y protocolos por fabricante; capturar tráfico autorizado de un reloj propio; implementar escaneo, GATT y reconexión; persistencia Room; pasos, sueño y salud; notificaciones opt-in; pruebas en hardware. No implementar OTA sin validación de firmware.
