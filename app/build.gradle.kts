import java.util.Properties
import java.time.LocalDate

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}


// Automatic calendar-based stable versioning, following the upstream YY.M[.N]S convention.
// The first stable release of a month is YY.MS; later releases that month are YY.M.2S, YY.M.3S, etc.
// A tagged commit always keeps its tag's version when rebuilt.

data class StableRelease(val year: Int, val month: Int, val sequence: Int) {
    fun versionName(): String = if (sequence == 1) "$year.$month" + "S" else "$year.$month.$sequence" + "S"

    // Monotonic Android versionCode: YY * 10,000,000 + MM * 100,000 + monthly release sequence.
    // This also moves above the previous YYMMDDNN LightCircle versionCode range.
    fun versionCode(): Int = (year * 10_000_000L + month * 100_000L + sequence).toInt()
}

val stableReleaseTag = Regex("""^v?(\d{2})\.(1[0-2]|[1-9])(?:\.(\d+))?S$""")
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

/** A stable release tag, with the first release of a month represented by an omitted sequence. */
fun stableReleaseOf(tag: String): StableRelease? = stableReleaseTag.matchEntire(tag.trim())?.let { m ->
    val rawSequence = m.groupValues[3]
    val sequence = rawSequence.ifBlank { "1" }.toIntOrNull() ?: return@let null
    // The first monthly release omits the sequence; explicit .1S tags are not canonical.
    if (sequence !in 1..99_999 || (rawSequence.isNotBlank() && sequence == 1)) return@let null
    StableRelease(m.groupValues[1].toInt(), m.groupValues[2].toInt(), sequence)
}

val allStableReleases = gitOutput("tag", "--list")
    .orEmpty()
    .lineSequence()
    .mapNotNull(::stableReleaseOf)
    .toList()

// If HEAD is already tagged, rebuilding it must keep that exact release version.
val headRelease = gitOutput("tag", "--points-at", "HEAD")
    .orEmpty()
    .lineSequence()
    .mapNotNull(::stableReleaseOf)
    .maxWithOrNull(compareBy({ it.year }, { it.month }, { it.sequence }))

val today = LocalDate.now()
val currentYear = today.year % 100
val currentMonth = today.monthValue
val nextRelease = StableRelease(
    currentYear,
    currentMonth,
    (allStableReleases
        .filter { it.year == currentYear && it.month == currentMonth }
        .maxOfOrNull { it.sequence } ?: 0) + 1,
)
val generatedRelease = headRelease ?: nextRelease
require(generatedRelease.sequence <= 99_999) { "Too many stable releases in one month" }
val generatedVersionName = generatedRelease.versionName()
val generatedVersionCode = generatedRelease.versionCode()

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

// AGP 9.5.3 exposes outputFileName on the public Variant API. Keep the release APK name exact,
// without the build-type suffix that AGP normally appends.
androidComponents {
    onVariants(selector().withBuildType("release")) { variant ->
        variant.outputs.forEach { output ->
            output.outputFileName.set("Zwielicht-Keyboard-$generatedVersionName.apk")
        }
    }
}

// Print the tag to use for the next release, without editing version numbers by hand.
tasks.register("printReleaseVersion") {
    group = "versioning"
    description = "Prints the current commit's stable release version, or the next version for this month."
    doLast { println(generatedVersionName) }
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
