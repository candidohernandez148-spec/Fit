# Fit 0.3: Gradle modularization
Nine Android libraries plus app. JNI and component class names remain stable (org.fit.rewrite); distinct resource namespaces. Rust binaries still packaged by app. HealthData compile fix replaces invalid inline local expression function with typed lambda. Database v4 retained.
- core:protocol: JNI
- core:database: SQLite, health, sleep, sport and GPS decoding/storage
- core:bluetooth: BLE, sync, weather transport and phone integrations
- core:designsystem: Material 3 theme, cards, icons
- feature:home: dashboard
- feature:health: health cards, sleep/sport charts
- feature:music: media sessions and audio controls
- feature:watch: configuration, alarms, contacts, weather and camera
- feature:settings: privacy, alerts and diagnostics
App owns lifecycle/permissions, navigation, and lifecycle ViewModel. Existing Bluetooth session remains shared. Explicit dependencies; Hilt, StateFlow and Navigation Compose not yet migrated. No dial functions reintroduced. CI and device runtime not yet verified.
