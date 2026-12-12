import java.util.Properties
import java.time.LocalDate
import java.time.format.DateTimeFormatter

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}


// Automatic LightCircle release versioning.
//
// Format: YY.MM.DD-lc.N
// The release number advances when a new release is prepared.
// Once the current commit is tagged, rebuilding it retains that tag's version, on whatever day it is built.
// Release tags are written "vYY.MM.DD-lc.N" (the "v" is optional, and both are understood).

val today = LocalDate.now().format(DateTimeFormatter.ofPattern("yy.MM.dd"))
val releaseTag = Regex("""^v?(\d{2})\.(\d{2})\.(\d{2})-lc\.(\d+)$""")

val gitRoot = rootProject.projectDir

fun gitOutput(vararg args: String): String? {
    return try {
        val process = ProcessBuilder(listOf("git") + args)
            .directory(gitRoot)
            .redirectErrorStream(true)
            .start()

        val output = process.inputStream.bufferedReader().readText().trim()
        if (process.waitFor() == 0) output else null
    } catch (_: Exception) {
        null
    }
}

/** A release tag as (date "YY.MM.DD", release number of that day), or null for any other tag. */
fun releaseOf(tag: String): Pair<String, Int>? = releaseTag.matchEntire(tag.trim())?.let { m ->
    "${m.groupValues[1]}.${m.groupValues[2]}.${m.groupValues[3]}" to m.groupValues[4].toInt()
}

// Every release the repository has, with or without the "v".
val allReleases = gitOutput("tag", "--list")
    .orEmpty()
    .lineSequence()
    .mapNotNull { releaseOf(it) }
    .toList()

// If HEAD is tagged as a release, retain that version (the highest one, when two releases were made from the same commit).
val headRelease = gitOutput("tag", "--points-at", "HEAD")
    .orEmpty()
    .lineSequence()
    .mapNotNull { releaseOf(it) }
    .maxWithOrNull(compareBy({ it.first }, { it.second }))

val versionDate = headRelease?.first ?: today
val releaseNumber = headRelease?.second
    ?: ((allReleases.filter { it.first == today }.maxOfOrNull { it.second } ?: 0) + 1)

val generatedVersionName = "$versionDate-lc.$releaseNumber"

// Android versionCode: YYMMDDNN
val generatedVersionCode = (
    versionDate.replace(".", "") + releaseNumber.toString().padStart(2, '0')
).toInt()


android {
    base.archivesName.set("Zwielicht-Keyboard-$generatedVersionName")
    namespace = "com.metrowin.keyboard"
    compileSdk = 35
    buildToolsVersion = "35.0.0"

    defaultConfig {
        applicationId = "com.zwielicht.keyboard"
        minSdk = 26
        targetSdk = 35
        versionCode = generatedVersionCode
        versionName = generatedVersionName
    }

    // The key of the official release comes from keystore.properties in the root of the project (never committed): storeFile,
    // storePassword, keyAlias and keyPassword. Without it the release build is unsigned, which is what F-Droid wants; for a test
    // build that installs over the debug build, pass -PsignWithDebugKey=true.
    val keystoreFile = rootProject.file("keystore.properties")
    val official = keystoreFile.takeIf { it.exists() }?.let { file ->
        val keys = Properties().apply { file.inputStream().use { load(it) } }
        signingConfigs.create("official") {
            storeFile = rootProject.file(keys.getProperty("storeFile"))
            storePassword = keys.getProperty("storePassword")
            keyAlias = keys.getProperty("keyAlias")
            keyPassword = keys.getProperty("keyPassword")
        }
    }

    buildTypes {
        release {
            // Shrunk and optimised; the few classes that are created by name (the settings screens) are kept in proguard-rules.pro.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            isDebuggable = false
            signingConfig = when {
                official != null -> official
                providers.gradleProperty("signWithDebugKey").orNull == "true" -> signingConfigs.getByName("debug")
                else -> null
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }

    // F-Droid style: no dependency metadata blob inside the APK.
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    testOptions {
        unitTests {
            isReturnDefaultValues = true
            // Robolectric needs the merged resources and assets to run the keyboard.
            isIncludeAndroidResources = true
            // The correction benchmark loads five full dictionaries next to the Robolectric tests.
            all { it.maxHeapSize = "2g" }
        }
    }
    lint { abortOnError = true }
}

dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("androidx.preference:preference-ktx:1.2.1")
    implementation("androidx.recyclerview:recyclerview:1.3.2")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("androidx.test:core:1.6.1")
}
