import java.io.File
plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    kotlin("plugin.serialization") version "2.1.10"
}

android {
    namespace = "gg.celeste.xposed"
    compileSdk = 36

    defaultConfig {
        applicationId = "gg.celeste.xposed"
        minSdk = 24
        targetSdk = 36
        versionCode = 1720
        versionName = "1.7.2"

        buildConfigField("String[]", "KEYS", releaseKeys())
        for ((name, words) in linkWords()) buildConfigField("String[]", name, words)
    }

    sourceSets.named("main") { java.srcDirs(rootProject.file("../links/kotlin"), rootProject.file("../signed/kotlin")); assets.srcDir(scriptFolder()) }

    signingConfigs {
        create("release") {
            storeFile = rootProject.file("celeste-debug.jks")
            storePassword = "celeste123"
            keyAlias = "celeste"
            keyPassword = "celeste123"
        }
    }

    buildTypes {
        debug {
            isDebuggable = true
            isMinifyEnabled = false
            applicationIdSuffix = ".debug"
        }
        release {
            signingConfig = signingConfigs.getByName("release")
            isDebuggable = false
            isMinifyEnabled = false
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_1_8
        targetCompatibility = JavaVersion.VERSION_1_8
    }
    kotlinOptions {
        jvmTarget = "1.8"
    }
    buildFeatures {
        buildConfig = true
    }
}

dependencies {
    compileOnly("de.robv.android.xposed:api:82")

    implementation("androidx.core:core-ktx:1.17.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.9.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    implementation("io.ktor:ktor-client-core:3.3.1")
    implementation("io.ktor:ktor-client-cio:3.3.1")
    implementation("dev.rushii:libunbound:1.0.0")
}

// links/links.json, the one list of what opens in the app
fun linkWords(): Map<String, String> {
    val held = groovy.json.JsonSlurper().parse(rootProject.file("../links/links.json")) as Map<*, *>
    return mapOf("LINKS_IN_APP" to "app", "LINK_PAGES" to "pages").mapValues { (_, key) -> (held[key] as List<*>).joinToString(",", "{", "}") { "\"$it\"" } }
}

// the public halves of the keys that sign our releases, the later one outranks the first; a trial brings its own, signed/release.py gives none of it out
fun releaseKeys(): String =
    (System.getenv("CELESTE_TRIAL_KEYS")?.let(::File) ?: rootProject.file("../signed/keys.txt")).readLines().filter { it.isNotBlank() }.joinToString(",", "{", "}") { "\"$it\"" }

// celeste.js and its own signed list, as signed/release.py script writes them; a trial has them beside its keys
fun scriptFolder(): File {
    val folder = System.getenv("CELESTE_TRIAL_KEYS")?.let { File(it).parentFile } ?: rootProject.file("../signed/out")
    for (name in listOf("celeste.js", "celeste.json", "celeste.json.sig")) check(folder.resolve("assets/script/$name").exists()) { "$folder has no signed script: signed/release.py script" }
    return folder.resolve("assets")
}
