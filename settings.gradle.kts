pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement { repositories { google(); mavenCentral() } }
rootProject.name = "FitRewrite"
include(":app")
include(":core:protocol")
include(":core:designsystem")
include(":core:database")
include(":core:bluetooth")
include(":feature:health")
include(":feature:music")
include(":feature:watch")
include(":feature:home")
include(":feature:settings")
