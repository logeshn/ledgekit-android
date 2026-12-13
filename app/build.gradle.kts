plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

android {
    namespace = "com.ledgekit.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.ledgekit.app"
        minSdk = 26
        targetSdk = 36
        versionCode = 153
        versionName = "4.0.19"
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
    val composeBom = platform("androidx.compose:compose-bom:2025.05.01")
    implementation(composeBom)

    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.9.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.1")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.biometric:biometric:1.1.0")

    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    // Google Identity AuthorizationClient (Google Sign-In + Drive AppData)
    implementation("com.google.android.gms:play-services-auth:21.3.0")

    // Unbundled Play Services ML Kit OCR (downloads model via Google Play Services; saves ~15-20 MB in APK)
    implementation("com.google.android.gms:play-services-mlkit-text-recognition:19.0.1")

    // Room (SQLite) + SQLCipher at-rest encryption (16KB page-aligned AAR)
    val roomVersion = "2.7.2"
    implementation("androidx.room:room-runtime:$roomVersion")
    implementation("androidx.room:room-ktx:$roomVersion")
    implementation("androidx.room:room-paging:$roomVersion")
    ksp("androidx.room:room-compiler:$roomVersion")
    implementation("net.zetetic:sqlcipher-android:4.6.1@aar")
    implementation("androidx.sqlite:sqlite:2.5.1")

    // Paging 3: bounded lists for 100k+ row ledgers (DAO exposes PagingSource).
    implementation("androidx.paging:paging-runtime-ktx:3.3.2")
    implementation("androidx.paging:paging-compose:3.3.2")
    implementation("androidx.work:work-runtime-ktx:2.10.2")

    debugImplementation("androidx.compose.ui:ui-tooling")

    // Unit tests (pure JVM, no device needed in CI).
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.8.1")
    testImplementation("androidx.room:room-testing:$roomVersion")

    // Instrumented tests (Android Keystore + SQLCipher on-device verification).
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test:core-ktx:1.6.1")
    androidTestImplementation("androidx.room:room-testing:$roomVersion")
    androidTestImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.8.1")
}
