plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}
android {
    namespace = "org.fit.rewrite"
    compileSdk = 35
    defaultConfig {
        applicationId = "org.fit.rewrite"
        minSdk = 24
        targetSdk = 35
        versionCode = 5
        versionName = "0.4.1"
    }
    buildFeatures { compose = true }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
}
dependencies {
    implementation(project(":core:protocol"))
    implementation(project(":core:designsystem"))
    implementation(project(":core:database"))
    implementation(project(":core:bluetooth"))
    implementation(project(":feature:health"))
    implementation(project(":feature:music"))
    implementation(project(":feature:watch"))
    implementation(project(":feature:home"))
    implementation(project(":feature:settings"))
    implementation("androidx.lifecycle:lifecycle-viewmodel:2.8.7")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.compose.material3:material3:1.3.1")
}
