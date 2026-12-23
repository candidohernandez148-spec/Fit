import java.util.zip.ZipFile
import java.security.MessageDigest
plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}
val personalZip = providers.gradleProperty("personalJieliZip").orElse(providers.environmentVariable("FIT_JIELI_ZIP"))
val personal = personalZip.isPresent
val personalJni = layout.buildDirectory.dir("generated/personalJni")
val personalHashes = mapOf(
    "arm64-v8a" to "70c859271d153093b379356102ae32257f5ea36558b9775756660db21958a5f4",
    "armeabi-v7a" to "8cd3b9dc44f86b37ae6aa7ae226d0ae3f87404297715f1ebe4370dddbe0d4236"
)
fun digest(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it.toInt() and 255) }

val importPersonalJieli by tasks.registering {
    onlyIf { personal }
    if (personal) inputs.file(rootProject.file(personalZip.get()))
    outputs.dir(personalJni)
    doLast {
        val root = personalJni.get().asFile
        root.deleteRecursively()
        ZipFile(rootProject.file(personalZip.get())).use { zip ->
            for ((abi, hash) in personalHashes) {
                val entry = zip.getEntry("resources/lib/$abi/libjl_bmp_convert.so")
                    ?: error("Missing Jieli library for $abi")
                val bytes = zip.getInputStream(entry).use { it.readBytes() }
                check(digest(bytes) == hash) { "Unexpected Jieli library for $abi; use the original Fere Fit 5.6.74 ZIP" }
                root.resolve("$abi/libjl_bmp_convert.so").apply { parentFile.mkdirs(); writeBytes(bytes) }
            }
        }
    }
}

android {
    namespace = "org.fit.rewrite"
    compileSdk = 35
    defaultConfig {
        applicationId = "org.fit.rewrite"
        minSdk = 24
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"
        if (personal) ndk { abiFilters.addAll(personalHashes.keys) }
    }
    if (personal) {
        sourceSets.getByName("main").jniLibs.srcDir(personalJni)
        packaging.jniLibs.keepDebugSymbols.add("**/libjl_bmp_convert.so")
    }
    buildFeatures { compose = true }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
}
dependencies {
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.compose.material3:material3:1.3.1")
}

if (personal) {
    tasks.named("preBuild") { dependsOn(importPersonalJieli) }
    val verifyPersonalApk by tasks.registering {
        dependsOn("assembleDebug")
        doLast {
            val apk = layout.buildDirectory.file("outputs/apk/debug/app-debug.apk").get().asFile
            ZipFile(apk).use { zip ->
                for ((abi, hash) in personalHashes) {
                    for (lib in listOf("libfit_core.so", "libjl_bmp_convert.so")) {
                        val entry = zip.getEntry("lib/$abi/$lib") ?: error("APK missing $abi/$lib")
                        if (lib == "libjl_bmp_convert.so") {
                            check(digest(zip.getInputStream(entry).use { it.readBytes() }) == hash) { "APK converter hash mismatch" }
                        }
                    }
                }
                check(zip.entries().asSequence().none { it.name.startsWith("lib/") && it.name.split('/').getOrNull(1) !in personalHashes.keys }) {
                    "Personal APK must not offer an ABI without its converter"
                }
            }
            val dest = rootProject.layout.projectDirectory.file("dist/Fit-WAT101-personal.apk").asFile
            dest.parentFile.mkdirs()
            apk.copyTo(dest, overwrite = true)
            println("Verified personal APK: ${dest.absolutePath}")
        }
    }
}
