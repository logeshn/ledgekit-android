plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
    id("io.gitlab.arturbosch.detekt")
    id("jacoco")
}

val robolectricSdk34 by configurations.creating {
    isTransitive = false
}
val robolectricSdk35 by configurations.creating {
    isTransitive = false
}

val prepareRobolectricOfflineJars by tasks.registering(Sync::class) {
    from(robolectricSdk34)
    from(robolectricSdk35)
    into(layout.buildDirectory.dir("robolectric-jars"))
}

android {
    namespace = "com.ledgekit.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.ledgekit.app"
        minSdk = 26
        targetSdk = 36
        versionCode = 291
        versionName = "6.0.104"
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

    flavorDimensions += "distribution"
    productFlavors {
        create("direct") {
            dimension = "distribution"
            buildConfigField("boolean", "ENABLE_SWIGGY_ACCESSIBILITY", "true")
            proguardFile("proguard-rules-direct.pro")
        }
        create("play") {
            dimension = "distribution"
            buildConfigField("boolean", "ENABLE_SWIGGY_ACCESSIBILITY", "false")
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
            enableUnitTestCoverage = true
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
            isIncludeAndroidResources = true
            all {
                it.maxHeapSize = "2g"
                it.dependsOn(prepareRobolectricOfflineJars)
                it.systemProperty("robolectric.offline", "true")
                it.systemProperty(
                    "robolectric.dependency.dir",
                    layout.buildDirectory.dir("robolectric-jars").get().asFile.absolutePath
                )
            }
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
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.biometric)
    implementation(libs.androidx.profileinstaller)

    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)

    // Google Identity AuthorizationClient (Google Sign-In + Drive AppData)
    implementation(libs.play.services.auth)
    implementation(libs.play.services.location)

    // Unbundled Play Services ML Kit OCR (downloads model via Google Play Services; saves ~15-20 MB in APK)
    implementation(libs.play.services.mlkit.text.recognition)

    // On-device PDF text extraction for generic payment & bank statement imports
    implementation(libs.pdfbox.android)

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
    implementation(libs.kotlinx.coroutines.android)
    // Align kotlinx-serialization runtime with Kotlin 2.1.21 & Room 2.8.5 migration tests
    // (prevents transitive 1.7.3 downgrade causing AbstractMethodError on androidTest).
    implementation(libs.kotlinx.serialization.core)

    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)

    // Unit tests (pure JVM, no device needed in CI).
    testImplementation(libs.junit)
    testImplementation(libs.org.json)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.androidx.room.testing)
    testImplementation(composeBom)
    testImplementation(libs.robolectric)
    robolectricSdk34("org.robolectric:android-all-instrumented:14-robolectric-10818077-i7")
    robolectricSdk35("org.robolectric:android-all-instrumented:15-robolectric-12650502-i7")
    testImplementation(libs.androidx.compose.ui.test.junit4)
    testImplementation(libs.androidx.test.ext.junit)
    testImplementation(libs.androidx.test.core.ktx)

    // Instrumented tests (Android Keystore, SQLCipher, Room migrations, and Compose UI).
    androidTestImplementation(composeBom)
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.core.ktx)
    androidTestImplementation(libs.androidx.room.testing)
    androidTestImplementation(libs.kotlinx.serialization.json)
    androidTestImplementation(libs.kotlinx.coroutines.test)
}

jacoco {
    toolVersion = "0.8.12"
}

tasks.register<org.gradle.testing.jacoco.tasks.JacocoReport>("jacocoTestDebugUnitTestReport") {
    dependsOn("testDirectDebugUnitTest")

    reports {
        xml.required.set(true)
        html.required.set(true)
        csv.required.set(false)
    }

    val excludes = listOf(
        "**/R.class",
        "**/R$*.class",
        "**/BuildConfig.*",
        "**/Manifest*.*",
        "**/*Test*.*",
        "**/*_Impl*.*",
        "**/ComposableSingletons*.*"
    )

    val kotlinDebugClasses = fileTree(layout.buildDirectory.dir("tmp/kotlin-classes/directDebug")) {
        exclude(excludes)
    }
    classDirectories.setFrom(files(kotlinDebugClasses))
    sourceDirectories.setFrom(files("$projectDir/src/main/java"))
    executionData.setFrom(
        fileTree(layout.buildDirectory) {
            include(
                "jacoco/testDirectDebugUnitTest.exec",
                "outputs/unit_test_code_coverage/directDebugUnitTest/testDirectDebugUnitTest.exec"
            )
        }
    )
}

detekt {
    buildUponDefaultConfig = false
    config.setFrom(files("$rootDir/config/detekt/detekt.yml"))
    source.setFrom(
        files(
            listOf("src/main/java", "src/direct/java", "src/play/java")
                .filter { file(it).isDirectory }
        )
    )
    parallel = true
}
