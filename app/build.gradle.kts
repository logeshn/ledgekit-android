plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
    id("io.gitlab.arturbosch.detekt")
}

android {
    namespace = "com.ledgekit.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.ledgekit.app"
        minSdk = 26
        targetSdk = 36
        versionCode = 220
        versionName = "6.0.33"
        val splitViewerUrl = providers.gradleProperty("ledgekit.splitViewerBaseUrl")
            .orElse("https://logeshn.github.io/ledgekit-android/split.html")
            .get()
        buildConfigField("String", "SPLIT_VIEWER_BASE_URL", "\"$splitViewerUrl\"")
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = true
        }
        // Tell KSP where Room should write schema JSONs so exportSchema=true
        // works (required for MigrationTestHelper and future migrations).
        ksp {
            arg("room.schemaLocation", "$projectDir/schemas")
        }
    }

    signingConfigs {
        create("fixed") {
            val ksFile = rootProject.file("ledgekit.jks")
            if (ksFile.exists()) {
                storeFile = ksFile
                storePassword = System.getenv("KEYSTORE_PASSWORD") ?: ""
                keyAlias = System.getenv("KEY_ALIAS") ?: "ledgekit"
                keyPassword = System.getenv("KEY_PASSWORD") ?: ""
            }
        }
    }

    buildTypes {
        getByName("debug") {
            if (rootProject.file("ledgekit.jks").exists()) {
                signingConfig = signingConfigs.getByName("fixed")
            }
        }
        release {
            // Multi-millionaire release hardening: R8 + resource shrinking
            // so the shipped binary is small, obfuscated and not debuggable.
            isMinifyEnabled = true
            isShrinkResources = true
            isDebuggable = false
            // 32-bit ARM devices are not supported in release; debug keeps all ABIs for x86/x86_64 emulators.
            ndk {
                abiFilters += listOf("arm64-v8a")
            }
            if (rootProject.file("ledgekit.jks").exists()) {
                signingConfig = signingConfigs.getByName("fixed")
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    packaging {
        resources {
            excludes += setOf(
                "META-INF/DEPENDENCIES",
                "META-INF/LICENSE",
                "META-INF/LICENSE.txt",
                "META-INF/NOTICE",
                "META-INF/NOTICE.txt"
            )
        }
    }
    lint {
        // Fail on errors; warnings are triaged in CI. Release builds
        // are what ships to users, so they must pass lint.
        abortOnError = true
        checkReleaseBuilds = true
        warningsAsErrors = false
        disable += setOf(
            "MissingTranslation",
            "ExtraTranslation",
            // False positives from META-INF packaging in kotlinx / okio
            // transitive deps — these are not real code problems.
            "InvalidPackage"
        )
    }
    sourceSets {
        getByName("androidTest").assets.srcDir("$projectDir/schemas")
    }
    testOptions {
        unitTests {
            isReturnDefaultValues = true
        }
    }
}

dependencies {
    val composeBom = platform(libs.androidx.compose.bom)
    implementation(composeBom)

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.biometric)

    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)

    // Google Identity AuthorizationClient (Google Sign-In + Drive AppData)
    implementation(libs.play.services.auth)

    // Unbundled Play Services ML Kit OCR (downloads model via Google Play Services; saves ~15-20 MB in APK)
    implementation(libs.play.services.mlkit.text.recognition)

    // Room (SQLite) + SQLCipher at-rest encryption (16KB page-aligned AAR)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    implementation(libs.androidx.room.paging)
    ksp(libs.androidx.room.compiler)
    implementation(libs.sqlcipher.android)
    implementation(libs.androidx.sqlite)

    // Paging 3: bounded lists for 100k+ row ledgers (DAO exposes PagingSource).
    implementation(libs.androidx.paging.runtime.ktx)
    implementation(libs.androidx.paging.compose)
    implementation(libs.androidx.work.runtime.ktx)

    debugImplementation(libs.androidx.compose.ui.tooling)

    // Unit tests (pure JVM, no device needed in CI).
    testImplementation(libs.junit)
    testImplementation(libs.org.json)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.androidx.room.testing)

    // Instrumented tests (Android Keystore + SQLCipher on-device verification).
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.core.ktx)
    androidTestImplementation(libs.androidx.room.testing)
    androidTestImplementation(libs.kotlinx.coroutines.test)
}

detekt {
    buildUponDefaultConfig = false
    config.setFrom(files("$rootDir/config/detekt/detekt.yml"))
    source.setFrom(files("src/main/java"))
    parallel = true
}
