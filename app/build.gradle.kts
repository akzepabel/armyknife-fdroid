import java.net.URI
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// Versions: versionName major.minor-yyyyMMdd.n and versionCode yyyyMMddnn (n counts the day's releases from 1).
// A release is stamped into version.properties (code, name) on its tagged commit, so every build of a tag has
// the same version, as F-Droid's build server and reproducible builds need; a release build without a stamp
// stops. Debug builds get today's date with n = 99 (name …-dev), so each one installs over earlier debug builds.
// major and minor live in version.properties too.
val appVersion = Properties().apply { rootProject.file("version.properties").inputStream().use(::load) }
val releaseBuild = gradle.startParameter.taskNames.any { it.substringAfterLast(':') in setOf("assembleRelease", "installRelease", "bundleRelease") }
var appId = "de.akzepabel.armyknife.foss"
var appSources = "src/public"

/** For debug builds: yyyyMMdd99, so it's never below an earlier build (each day's releases stop at 99). */
fun devVersion(): Pair<Long, String> {
    val today = LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE).toLong()
    return today * 100 + 99 to "${appVersion.getProperty("major")}.${appVersion.getProperty("minor")}-$today-dev"
}

val stampedCode = appVersion.getProperty("code")?.toLong()
val stampedName = appVersion.getProperty("name")
check(!releaseBuild || (stampedCode != null && stampedName != null)) { "No release version (code, name) in version.properties" }
var appVersionPair = if (stampedCode != null && stampedName != null) stampedCode to stampedName else devVersion()

val (appVersionCode, appVersionName) = appVersionPair

// Debug builds take the dev version even on a stamped checkout; release builds keep the one above.
androidComponents {
    onVariants(selector().withBuildType("debug")) { variant ->
        val (code, name) = devVersion()
        variant.outputs.forEach { it.versionCode.set(code.toInt()); it.versionName.set(name) }
    }
}

android {
    namespace = "de.akzepabel.armyknife"
    compileSdk = 37

    defaultConfig {
        applicationId = appId
        minSdk = 26
        targetSdk = 36
        versionCode = appVersionCode.toInt()
        versionName = appVersionName
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    // English (default) and German; the generated locale config lets Android 13+ offer the
    // app's language in system settings too.
    androidResources {
        generateLocaleConfig = true
        localeFilters += listOf("en", "de")
    }
    // The language can be switched in the app, so bundles keep every language in the base APK.
    bundle {
        language { enableSplit = false }
    }

    // Release key: path and passwords live next to the key in ~/.android/keystores (never the repo).
    // Without that file, assembleRelease falls back to an unsigned APK.
    val releaseKeyProps = File(System.getProperty("user.home"), ".android/keystores/de.akzepabel.properties")
    signingConfigs {
        if (releaseKeyProps.isFile) {
            val key = Properties()
            releaseKeyProps.inputStream().use { key.load(it) }
            create("release") {
                storeFile = file(key.getProperty("storeFile"))
                storePassword = key.getProperty("storePassword")
                keyAlias = key.getProperty("keyAlias")
                keyPassword = key.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.findByName("release")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }
    sourceSets.getByName("main").assets.srcDir(layout.buildDirectory.dir("generated/whatsnew").get().asFile.path)
    sourceSets.getByName("main").kotlin.srcDir("$appSources/java")
}

// Ship the entry for this build's minor version. CHANGELOG.md is currently English only.
val generateWhatsNew = tasks.register("generateWhatsNew") {
    val source = rootProject.file("CHANGELOG.md")
    val output = layout.buildDirectory.dir("generated/whatsnew/whatsnew")
    inputs.file(source)
    inputs.property("minorVersion", "${appVersion.getProperty("major")}.${appVersion.getProperty("minor")}")
    outputs.dir(output)
    doLast {
        val version = "${appVersion.getProperty("major")}.${appVersion.getProperty("minor")}"
        val markdown = source.readText()
        val headings = Regex("(?m)^## (\\d+\\.\\d+)\\b").findAll(markdown).toList()
        val match = headings.indexOfFirst { it.groupValues[1] == version }
        check(match >= 0) { "No CHANGELOG.md section for $version" }
        val raw = markdown.substring(headings[match].range.first,
            headings.getOrNull(match + 1)?.range?.first ?: markdown.length)
        var kept = raw.lines()
        val section = kept.joinToString("\n").trim() + "\n"
        output.get().asFile.apply {
            mkdirs()
            resolve("en.md").writeText(section)
            resolve("de.md").writeText(section)
        }
    }
}
tasks.named("preBuild") { dependsOn(generateWhatsNew) }

// Frink's units file, for the converter's cross-check test (FrinkCrossCheckTest). It has no licence
// of its own and derives from GPL'd GNU units, so it is fetched into build/, never committed.
// Offline, the test is skipped rather than failing the build.
val frinkUnits = layout.buildDirectory.file("frink/units.txt")
val fetchFrinkUnits = tasks.register("fetchFrinkUnits") {
    val target = frinkUnits
    outputs.file(target)
    onlyIf { !target.get().asFile.isFile }
    doLast {
        val file = target.get().asFile
        file.parentFile.mkdirs()
        runCatching {
            URI("https://frinklang.org/frinkdata/units.txt").toURL().openStream().use { input ->
                file.outputStream().use { input.copyTo(it) }
            }
        }.onFailure {
            file.delete()
            logger.warn("Could not fetch Frink's units.txt (${it.message}); the Frink cross-check will be skipped.")
        }
    }
}
tasks.withType<Test>().configureEach {
    dependsOn(fetchFrinkUnits)
    systemProperty("frink.units", frinkUnits.get().asFile.absolutePath)
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.navigation.compose)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.latex.renderer)
    implementation(libs.latex.fonts.katex)
    debugImplementation(libs.compose.ui.tooling)

    implementation(libs.datastore.preferences)
    implementation(libs.camera.camera2)
    implementation(libs.camera.lifecycle)
    implementation(libs.camera.view)
    implementation(libs.zxing.core)
    // Sun and moon times for the Sun tool (Apache 2.0, no dependencies, offline).
    implementation(libs.suncalc)
    // Offline eclipse predictions and local visibility (MIT).
    implementation(libs.astronomy)
    // Exact results: fractions, roots and π stay exact (AOSP, Apache 2.0); see exactreal/build.gradle.kts.
    implementation(project(":exactreal"))

    testImplementation(libs.junit)
    testImplementation("org.json:json:20240303")
    // The same time zone names Android ships as android.icu, for testing the world clock's zone list.
    testImplementation(libs.icu4j)
    testImplementation(libs.kotlinx.coroutines.test)
    // On a device: every Formelsammlung card laid out at the phone's width and font scale.
    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.junit)
    // newer than the one ui-test brings, which can't inject input on Android 16
    androidTestImplementation(libs.androidx.test.espresso)
    debugImplementation(libs.compose.ui.test.manifest)
}
