import java.io.File
import java.io.ByteArrayOutputStream

plugins {
    alias(libs.plugins.aboutlibraries)
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.compose.compiler)
}

android {
    namespace = "gg.celeste.manager"
    compileSdk = 36

    defaultConfig {
        applicationId = "gg.celeste.manager"
        minSdk = 28
        targetSdk = 36
        versionCode = 1620
        versionName = "1.6.2"

        buildConfigField("String", "GIT_BRANCH", "\"${getCurrentBranch()}\"")
        buildConfigField("String", "GIT_COMMIT", "\"${getLatestCommit()}\"")
        buildConfigField("boolean", "GIT_LOCAL_COMMITS", "${hasLocalCommits()}")
        buildConfigField("boolean", "GIT_LOCAL_CHANGES", "${hasLocalChanges()}")

        buildConfigField("int", "MODULE", "${moduleVersion()}")
        buildConfigField("String[]", "KEYS", releaseKeys())
        for ((name, words) in linkWords()) buildConfigField("String[]", name, words)
        for ((name, value) in firebaseWords()) buildConfigField("String", name, "\"$value\"")

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = true
        }
    }

    sourceSets.named("main") { java.srcDirs(rootProject.file("../links/kotlin"), rootProject.file("../signed/kotlin")) }

    signingConfigs {
        create("release") {
            storeFile = rootProject.file("celeste-debug.jks")
            storePassword = "celeste123"
            keyAlias = "celeste"
            keyPassword = "celeste123"
        }
    }

    buildTypes {
        named("release") {
            signingConfig = signingConfigs.getByName("release")
            isCrunchPngs = true
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_21
    }

    kotlinOptions {
        jvmTarget = "21"
        freeCompilerArgs += listOf(
            "-Xcontext-receivers",
            "-P",
            "plugin:androidx.compose.compiler.plugins.kotlin:reportsDestination=" +
                    layout.buildDirectory.get().asFile.resolve("report").absolutePath,
        )
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    composeOptions {
        kotlinCompilerExtensionVersion = "1.5.6"
    }

    androidComponents {
        onVariants(selector().withBuildType("release")) {
            it.packaging.resources.excludes.apply {
                // Debug metadata
                add("/**/*.version")
                add("/kotlin-tooling-metadata.json")
                // Kotlin debugging (https://github.com/Kotlin/kotlinx.coroutines/issues/2274)
                add("/DebugProbesKt.bin")
            }
        }
    }

    packaging {
        resources {
            // Reflection symbol list (https://stackoverflow.com/a/41073782/13964629)
            excludes += "/**/*.kotlin_builtins"
        }
    }

    configurations {
        all {
            exclude(module = "listenablefuture")
            exclude(module = "error_prone_annotations")
        }
    }
}

dependencies {
    implementation(platform(libs.compose.bom))

    implementation(libs.bundles.accompanist)
    implementation(libs.bundles.androidx)
    implementation(libs.bundles.coil)
    implementation(libs.bundles.compose)
    implementation(libs.bundles.koin)
    implementation(libs.bundles.ktor)
    implementation(libs.bundles.shizuku)
    implementation(libs.bundles.voyager)

    implementation(files("libs/lspatch.aar"))

    implementation(libs.aboutlibraries.core)
    implementation(libs.binaryResources) {
        exclude(module = "checker-qual")
        exclude(module = "jsr305")
        exclude(module = "guava")
    }
    implementation(libs.kotlinx.datetime)
    implementation(libs.kotlinx.collections)
    implementation(libs.zip.android) {
        artifact {
            type = "aar"
        }
    }

    testImplementation("junit:junit:4.13.2")
}

fun getCurrentBranch(): String? =
    exec("git", "symbolic-ref", "--short", "HEAD")

fun getLatestCommit(): String? =
    exec("git", "rev-parse", "--short", "HEAD")

fun hasLocalCommits(): Boolean {
    val branch = getCurrentBranch() ?: return false
    return exec("git", "log", "origin/$branch..HEAD")?.isNotBlank() ?: false
}

fun hasLocalChanges(): Boolean =
    exec("git", "status", "-s")?.isNotEmpty() ?: false

fun exec(vararg command: String): String? {
    return try {
        val stdout = ByteArrayOutputStream()
        val errout = ByteArrayOutputStream()

        exec {
            commandLine = command.toList()
            standardOutput = stdout
            errorOutput = errout
            isIgnoreExitValue = true
        }

        if(errout.size() > 0)
            throw Error(errout.toString(Charsets.UTF_8))

        stdout.toString(Charsets.UTF_8).trim()
    } catch (e: Throwable) {
        e.printStackTrace()
        null
    }
}

// app/google-services.json is Google's own file for Celeste's Firebase project (README, "Notifications"), never committed
fun firebaseWords(): Map<String, String> {
    val file = project.file("google-services.json")
    val root = if (file.exists()) groovy.json.JsonSlurper().parse(file) as Map<*, *> else emptyMap<Any, Any>()
    fun Map<*, *>.child(key: String) = this[key] as? Map<*, *> ?: emptyMap<Any, Any>()
    val info = root.child("project_info")
    val client = (root["client"] as? List<*>)?.firstOrNull() as? Map<*, *> ?: emptyMap<Any, Any>()
    val key = (client["api_key"] as? List<*>)?.firstOrNull() as? Map<*, *> ?: emptyMap<Any, Any>()
    fun word(from: Map<*, *>, name: String) = from[name] as? String ?: ""
    return mapOf(
        "FIREBASE_PROJECT_ID" to word(info, "project_id"),
        "FIREBASE_SENDER_ID" to word(info, "project_number"),
        "FIREBASE_APP_ID" to word(client.child("client_info"), "mobilesdk_app_id"),
        "FIREBASE_API_KEY" to word(key, "current_key"),
        "FIREBASE_STORAGE_BUCKET" to word(info, "storage_bucket"),
        "FIREBASE_DATABASE_URL" to word(info, "firebase_url"),
    )
}

// links/links.json, the one list of what opens in the app
fun linkWords(): Map<String, String> {
    val held = groovy.json.JsonSlurper().parse(rootProject.file("../links/links.json")) as Map<*, *>
    return mapOf("LINKS_IN_APP" to "app", "LINK_PAGES" to "pages").mapValues { (_, key) -> (held[key] as List<*>).joinToString(",", "{", "}") { "\"$it\"" } }
}

// the versionCode of the CelesteXposed that goes out with this installer: an older one is not put in the app
fun moduleVersion(): Int =
    Regex("""versionCode = (\d+)""").find(rootProject.file("../CelesteXposed/app/build.gradle.kts").readText())!!.groupValues[1].toInt()

// the public halves of the keys that sign our releases, the later one outranks the first; a trial brings its own, signed/release.py gives none of it out
fun releaseKeys(): String =
    (System.getenv("CELESTE_TRIAL_KEYS")?.let(::File) ?: rootProject.file("../signed/keys.txt")).readLines().filter { it.isNotBlank() }.joinToString(",", "{", "}") { "\"$it\"" }
