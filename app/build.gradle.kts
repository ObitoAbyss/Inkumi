import mihon.buildlogic.Config
import mihon.buildlogic.getBuildTime
import mihon.buildlogic.getCommitCount
import mihon.buildlogic.getGitSha

plugins {
    id("mihon.android.application")
    id("mihon.android.application.compose")

    kotlin("plugin.parcelize")
    kotlin("plugin.serialization")
    alias(libs.plugins.aboutLibraries)
    alias(libs.plugins.metro)
}

if (Config.includeTelemetry) {
    pluginManager.apply {
        apply(libs.plugins.google.services.get().pluginId)
        apply(libs.plugins.firebase.crashlytics.get().pluginId)
    }
}

android {
    namespace = "eu.kanade.tachiyomi"

    defaultConfig {
        applicationId = "app.inkumi"

        // These need to be updated for every new release that should be automatically pushed
        versionCode = 1
        versionName = "0.1.0"

        buildConfigField("String", "COMMIT_COUNT", "\"${getCommitCount()}\"")
        buildConfigField("String", "COMMIT_SHA", "\"${getGitSha()}\"")
        buildConfigField("String", "BUILD_TIME", "\"${getBuildTime(useLastCommitTime = false)}\"")
        buildConfigField("boolean", "TELEMETRY_INCLUDED", "${Config.includeTelemetry}")
        buildConfigField("boolean", "UPDATER_ENABLED", "${Config.enableUpdater}")
        // INKUMI --> Overridable OAuth tracker registrations (via gradle.properties or -P flags).
        buildConfigField("String", "ANILIST_CLIENT_ID", "\"${Config.anilistClientId}\"")
        // KMK --> Overridable with -PmalClientId=..., so a fork can authenticate with its own
        // MyAnimeList application instead of the bundled one (issue #72).
        buildConfigField("String", "MAL_CLIENT_ID", "\"${Config.malClientId}\"")
        buildConfigField("String", "BANGUMI_CLIENT_ID", "\"${Config.bangumiClientId}\"")
        buildConfigField("String", "BANGUMI_CLIENT_SECRET", "\"${Config.bangumiClientSecret}\"")
        buildConfigField("String", "BANGUMI_REDIRECT_URI", "\"${Config.bangumiRedirectUri}\"")
        buildConfigField("String", "SHIKIMORI_CLIENT_ID", "\"${Config.shikimoriClientId}\"")
        buildConfigField("String", "SHIKIMORI_CLIENT_SECRET", "\"${Config.shikimoriClientSecret}\"")
        buildConfigField("String", "SHIKIMORI_REDIRECT_URI", "\"${Config.shikimoriRedirectUri}\"")
        buildConfigField("String", "MANGABAKA_CLIENT_ID", "\"${Config.mangaBakaClientId}\"")
        buildConfigField("String", "MANGABAKA_REDIRECT_URI", "\"${Config.mangaBakaRedirectUri}\"")
        buildConfigField("String", "HIKKA_CLIENT_REFERENCE", "\"${Config.hikkaClientReference}\"")
        buildConfigField("String", "HIKKA_CLIENT_SECRET", "\"${Config.hikkaClientSecret}\"")
        buildConfigField("String", "COMICK_CLIENT_ID", "\"${Config.comickClientId}\"")
        buildConfigField("String", "COMICK_REDIRECT_URI", "\"${Config.comickRedirectUri}\"")
        buildConfigField(
            "String",
            "GOOGLE_DRIVE_CLIENT_ID",
            "\"338374070943-socvervhedtd22k69vm50l38fk4rgmgv.apps.googleusercontent.com\"",
        )
        buildConfigField(
            "String",
            "GOOGLE_DRIVE_REDIRECT",
            "\"com.googleusercontent.apps.338374070943-socvervhedtd22k69vm50l38fk4rgmgv:/oauth2redirect\"",
        )
        manifestPlaceholders["googleDriveRedirectScheme"] =
            "com.googleusercontent.apps.338374070943-socvervhedtd22k69vm50l38fk4rgmgv"
        // KMK <--
        // INKUMI <--

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    val releaseKeystoreFile = rootProject.file("inkumi-release.jks")
    val inkumiKeyAlias = project.findProperty("inkumiKeyAlias") as String?
    val inkumiStorePassword = project.findProperty("inkumiStorePassword") as String?
    val inkumiKeyPassword = project.findProperty("inkumiKeyPassword") as String?
    val hasReleaseSigning = releaseKeystoreFile.isFile &&
        !inkumiKeyAlias.isNullOrBlank() &&
        !inkumiStorePassword.isNullOrBlank() &&
        !inkumiKeyPassword.isNullOrBlank()

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = releaseKeystoreFile
                storePassword = inkumiStorePassword
                keyAlias = inkumiKeyAlias
                keyPassword = inkumiKeyPassword
            }
        }
    }

    buildTypes {
        val debug by getting {
            applicationIdSuffix = ".dev"
            versionNameSuffix = "-${getCommitCount()}"
            isPseudoLocalesEnabled = true
        }
        val release by getting {
            isMinifyEnabled = Config.enableCodeShrink
            isShrinkResources = Config.enableCodeShrink

            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }

            proguardFiles("proguard-android-optimize.txt", "proguard-rules.pro")

            buildConfigField("String", "BUILD_TIME", "\"${getBuildTime(useLastCommitTime = true)}\"")
        }

        val commonMatchingFallbacks = listOf(release.name)

        create("releaseTest") {
            initWith(release)

            applicationIdSuffix = ".rt"
            isMinifyEnabled = false
            isShrinkResources = false

            matchingFallbacks.addAll(commonMatchingFallbacks)
        }
        create("foss") {
            initWith(release)

            applicationIdSuffix = ".foss"

            matchingFallbacks.addAll(commonMatchingFallbacks)
        }
        create("preview") {
            initWith(release)

            applicationIdSuffix = ".beta"

            versionNameSuffix = debug.versionNameSuffix
            signingConfig = debug.signingConfig

            matchingFallbacks.addAll(commonMatchingFallbacks)

            buildConfigField("String", "BUILD_TIME", "\"${getBuildTime(useLastCommitTime = false)}\"")
            buildConfigField(
                "String",
                "GOOGLE_DRIVE_CLIENT_ID",
                "\"338374070943-c9kikjon2ekf303kkt6ibrn9h0otjs26.apps.googleusercontent.com\"",
            )
            buildConfigField(
                "String",
                "GOOGLE_DRIVE_REDIRECT",
                "\"com.googleusercontent.apps.338374070943-c9kikjon2ekf303kkt6ibrn9h0otjs26:/oauth2redirect\"",
            )
            manifestPlaceholders["googleDriveRedirectScheme"] =
                "com.googleusercontent.apps.338374070943-c9kikjon2ekf303kkt6ibrn9h0otjs26"
        }
        create("benchmark") {
            initWith(release)

            isDebuggable = false
            isProfileable = true
            versionNameSuffix = "${debug.versionNameSuffix}-benchmark"
            applicationIdSuffix = ".benchmark"

            signingConfig = debug.signingConfig

            matchingFallbacks.addAll(commonMatchingFallbacks)
        }
    }

    sourceSets {
        getByName("preview").res.srcDirs("src/beta/res")
        getByName("benchmark").res.srcDirs("src/debug/res")
    }

    splits {
        abi {
            isEnable = true
            // Universal APK packages all 4 ABIs (≈120MB native libs) and, with legacy packaging,
            // compresses them serially — hangs at 99% for 40m+ (packageDebug). Debug
            // install uses per-ABI splits; release universal is produced via bundle if needed.
            isUniversalApk = false
            reset()
            include("armeabi-v7a", "arm64-v8a", "x86", "x86_64")
        }
    }

    packaging {
        dex {
            useLegacyPackaging = true
        }
        jniLibs {
            // Uncompressed native libs match minSdk 26 best practice: fast incremental builds,
            // no ApkCreator hang, and no duplicate .so extraction on device.
            useLegacyPackaging = false
            keepDebugSymbols += listOf(
                "libandroidx.graphics.path",
                "libarchive-jni",
                "libconscrypt_jni",
                "libimagedecoder",
                "libquickjs",
                "libsqlite3x",
            )
                .map { "**/$it.so" }
        }
        resources {
            excludes += setOf(
                "kotlin-tooling-metadata.json",
                "LICENSE.txt",
                "META-INF/**/*.properties",
                "META-INF/**/LICENSE.txt",
                "META-INF/*.properties",
                "META-INF/*.version",
                "META-INF/INDEX.LIST",
                "META-INF/DEPENDENCIES",
                "META-INF/LICENSE",
                "META-INF/NOTICE",
                "META-INF/README.md",
                // webgpu + brotli + yuku bring duplicate AL2.0 / LGPL files that trip IncrementalSplitter
                "META-INF/AL2.0",
                "META-INF/LGPL2.1",
                "META-INF/*.kotlin_module",
                "META-INF/com/android/build/gradle/aar-metadata.properties",
            )
            // pickFirst for any remaining duplicates (IncrementalSplitter otherwise fails without legacy mode)
            pickFirsts += setOf(
                "**/libc++_shared.so",
                "**/libwebgpu.so",
                "**/libjxl.so",
                "**/*.so",
                "META-INF/**",
            )
        }
    }

    dependenciesInfo {
        includeInApk = Config.includeDependencyInfo
        includeInBundle = Config.includeDependencyInfo
    }

    buildFeatures {
        viewBinding = true
        buildConfig = true
        aidl = true

        // Disable some unused things
        renderScript = false
        shaders = false
    }

    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }
}

kotlin {
    compilerOptions {
        freeCompilerArgs.addAll(
            "-opt-in=androidx.compose.animation.ExperimentalAnimationApi",
            "-opt-in=androidx.compose.animation.graphics.ExperimentalAnimationGraphicsApi",
            "-opt-in=androidx.compose.foundation.ExperimentalFoundationApi",
            "-opt-in=androidx.compose.foundation.layout.ExperimentalLayoutApi",
            "-opt-in=androidx.compose.material3.ExperimentalMaterial3Api",
            "-opt-in=androidx.compose.material3.ExperimentalMaterial3ExpressiveApi",
            "-opt-in=androidx.compose.ui.ExperimentalComposeUiApi",
            "-opt-in=coil3.annotation.ExperimentalCoilApi",
            "-opt-in=kotlinx.coroutines.ExperimentalCoroutinesApi",
            "-opt-in=kotlinx.coroutines.FlowPreview",
            "-opt-in=kotlinx.coroutines.InternalCoroutinesApi",
            "-opt-in=kotlinx.serialization.ExperimentalSerializationApi",
        )
    }
}

// KMK -->
// MaterialKolor 5.x transitively requires JetBrains Compose Material3
// 1.11.0-alphas, which resolve to androidx.compose.material3 1.5.0-alphas and
// override the Compose BOM through highest-version-wins. Those alphas are not
// binary compatible with the BOM's foundation build (AbstractMethodError on
// CustomStyle.applyStyle inside TextFieldDefaults), crashing minified builds
// on any screen with a text field. Force the BOM-tested pairing until
// MaterialKolor aligns with stable androidx material3 again.
configurations.all {
    resolutionStrategy {
        force("androidx.compose.material3:material3:1.4.0")
        force("androidx.compose.material3:material3-android:1.4.0")
    }
    // KMK --> One image decoder in this APK. The old com.github.tachiyomiorg decoder arrives
    // transitively (the subsampling view depends on it, among others) and its libimagedecoder.so
    // is the same soname as upstream's ca.mpreg one, so mergeNativeLibs fails. Excluded centrally
    // so a future dependency cannot reintroduce it by accident.
    exclude(group = "com.github.tachiyomiorg", module = "image-decoder")
}
// KMK <--

dependencies {
    implementation(projects.i18n)
    // KMK -->
    implementation(projects.i18nKmk)
    // KMK <--
    // SY -->
    implementation(projects.i18nSy)
    // SY <--
    implementation(projects.core.archive)
    implementation(projects.core.common)
    implementation(projects.core.concurrency)
    implementation(projects.coreMetadata)
    implementation(projects.sourceApi)
    implementation(projects.sourceLocal)
    implementation(projects.data)
    implementation(projects.domain)
    implementation(projects.presentationCore)
    implementation(projects.presentationWidget)
    implementation(projects.telemetry)

    // Compose
    implementation(compose.activity)
    implementation(compose.foundation)
    implementation(compose.material3.core)
    implementation(compose.material.icons)
    implementation(compose.animation)
    implementation(compose.animation.graphics)
    debugImplementation(compose.ui.tooling)
    implementation(compose.ui.tooling.preview)
    implementation(compose.ui.util)

    implementation(androidx.interpolator)

    implementation(androidx.paging.runtime)
    implementation(androidx.paging.compose)

    implementation(libs.bundles.sqlite)
    // SY -->
    implementation(sylibs.sqlcipher)
    // SY <--

    implementation(kotlinx.reflect)
    implementation(kotlinx.immutables)

    implementation(platform(kotlinx.coroutines.bom))
    implementation(kotlinx.bundles.coroutines)

    // AndroidX libraries
    implementation(androidx.annotation)
    implementation(androidx.appcompat)
    implementation(androidx.biometricktx)
    implementation(androidx.constraintlayout)
    implementation(androidx.corektx)
    implementation(androidx.splashscreen)
    implementation(androidx.recyclerview)
    implementation(androidx.viewpager)
    implementation(androidx.profileinstaller)

    implementation(androidx.bundles.lifecycle)

    // Job scheduling
    implementation(androidx.workmanager)

    // RxJava
    implementation(libs.rxjava)

    // Networking
    implementation(libs.bundles.okhttp)
    implementation(libs.okio)
    implementation(libs.conscrypt.android) // TLS 1.3 support for Android < 10

    // Data serialization (JSON, protobuf, xml)
    implementation(kotlinx.bundles.serialization)

    // KMK --> Novel plugins execute in the same QuickJS runtime the extension JS engine uses.
    // core/common keeps this as an implementation dependency, so the app needs its own.
    implementation(libs.bundles.js.engine)
    // KMK <--

    // HTML parser
    implementation(libs.jsoup)

    // Disk
    implementation(libs.disklrucache)
    implementation(libs.unifile)

    // Preferences
    implementation(libs.preferencektx)

    // Dependency injection
    implementation(libs.injekt)
    implementation(projects.core.metro)
    implementation(libs.metro.runtime)
    implementation(libs.metrox.viewmodel)
    implementation(libs.metrox.viewmodel.compose)

    // Image loading
    implementation(platform(libs.coil.bom))
    implementation(libs.bundles.coil)
    implementation(libs.subsamplingscaleimageview) {
        // KMK --> Its transitive com.github.tachiyomiorg:image-decoder is gone from this app: that
        // AAR ships libimagedecoder.so, the same soname as upstream's ca.mpreg decoder, and two
        // copies fail mergeNativeLibs. This library's *tiled* decoder is compiled against
        // tachiyomi.decoder.ImageDecoder, so the app supplies that class itself as a bridge over
        // the MPReg decoder (core/common/.../tachiyomi/decoder/ImageDecoder.kt). Without it every
        // page big enough to tile crashes with NoClassDefFoundError (issue #91).
        exclude(module = "image-decoder")
    }

    // Mihon -->
    implementation("ca.mpreg:webgpuviewer:0.0.0")
    // KMK --> androidx.webgpu comes transitively from the library (api dependency), exactly as in
    // Mihon. Do not pin it here: the custom mpreg-ca repo re-published 1.0.0-dev06 with a native
    // library whose JNI entry points no longer match its classes, which broke every GPU call with
    // "No implementation found for androidx.webgpu.GPU.createInstance". The official alpha06 from
    // google() is the coordinate Mihon ships and the one the library is built against.
    implementation(libs.imagedecoder)
    // Readium Kotlin Toolkit for reliable, lag-free EPUB rendering
    implementation(libs.readium.shared)
    implementation(libs.readium.streamer)
    implementation(libs.readium.navigator)
    implementation(libs.kim)
    // Mihon <--

    // UI libraries
    implementation(libs.material)
    implementation(libs.flexibleAdapter)
    // PhotoView classes are already bundled inside readium-navigator-3.4.0.aar.
    implementation(libs.directionalviewpager) {
        exclude(group = "androidx.viewpager", module = "viewpager")
    }
    implementation(libs.richeditor.compose)
    implementation(libs.aboutLibraries.compose)
    implementation(projects.core.navigation)
    implementation(projects.core.viewmodel)
    implementation(androidx.bundles.navigation3)
    implementation(androidx.lifecycle.viewmodelNavigation3)
    implementation(libs.compose.materialmotion)
    implementation(libs.swipe)
    implementation(libs.compose.webview)
    implementation(libs.compose.grid)
    implementation(libs.reorderable)
    implementation(libs.bundles.markdown)
    implementation(libs.materialKolor)

    // KMK -->
    implementation(libs.palette.ktx)
    implementation(libs.haze)
    implementation(compose.colorpicker)
    implementation(projects.flagkit)
    // KMK <--

    // Logging
    implementation(libs.timber)
    implementation(libs.logcat)

    // Shizuku
    implementation(libs.bundles.shizuku)

    // String similarity
    implementation(libs.stringSimilarity)

    // Tests
    testImplementation(libs.bundles.test)
    testRuntimeOnly(libs.junit.platform.launcher)

    // For detecting memory leaks; see https://square.github.io/leakcanary/
    // debugImplementation(libs.leakcanary.android)
    implementation(libs.leakcanary.plumber)

    testImplementation(kotlinx.coroutines.test)

    // SY -->
    // Better logging (EH)
    implementation(sylibs.xlog)

    // RatingBar (SY)
    implementation(sylibs.ratingbar)
    implementation(sylibs.composeRatingbar)

    // Google drive
    implementation(sylibs.google.api.services.drive)

    // ZXing Android Embedded
    implementation(sylibs.zxing.android.embedded)
}

androidComponents {
    onVariants(selector().withFlavor("default" to "standard")) {
        // Only excluding in standard flavor because this breaks
        // Layout Inspector's Compose tree
        it.packaging.resources.excludes.add("META-INF/*.version")
    }
}

buildscript {
    dependencies {
        classpath(kotlinx.gradle)
    }
}
