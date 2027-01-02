plugins {
    id("com.android.application") version "8.7.3"
    id("org.jetbrains.kotlin.android") version "2.1.0"
    id("org.jetbrains.kotlin.plugin.compose") version "2.1.0"
    id("com.google.devtools.ksp") version "2.1.0-1.0.29"
}

android {
    namespace = "com.inbakumar.finance.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.inbakumar.finance"
        minSdk = 29
        targetSdk = 36
        versionCode = 27
        versionName = "1.4.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // Each device test starts from a cleared app, like a fresh install.
        testInstrumentationRunnerArguments["clearPackageData"] = "true"
        // The walk-through test saves a picture of every screen here; Gradle pulls them off the test phone (#95).
        testInstrumentationRunnerArguments["useTestStorageService"] = "true"
    }

    // Room's exported layouts, so on-device migration tests can build each old version.
    sourceSets.getByName("androidTest").assets.srcDir("$projectDir/schemas")

    testOptions {
        unitTests {
            // Robolectric renders the screens for the screenshot tests.
            isIncludeAndroidResources = true
            all { it.systemProperty("roborazzi.test.record", "true") }
        }
        execution = "ANDROIDX_TEST_ORCHESTRATOR"
    }

    lint {
        // Report everything; CI prints the report for review. A lint error stops the build.
        abortOnError = true
        warningsAsErrors = false
        // Second audit Y21: lint's security checks stop the build; other warnings are for review.
        fatal += setOf(
            "TrustAllX509TrustManager", "BadHostnameVerifier", "SetJavaScriptEnabled", "HardcodedDebugMode",
            "WorldReadableFiles", "WorldWriteableFiles", "PackagedPrivateKey", "SecureRandom", "GetInstance",
        )
        checkDependencies = false
        textReport = true
        textOutput = file("build/reports/lint.txt")
    }

    // One fixed signing key, so a new build installs over the old one and keeps the data.
    // CI writes the key from the repo secrets SIGNING_KEYSTORE_B64 and SIGNING_PASSWORD;
    // without them (a fork, or before the secrets exist) builds fall back to a throwaway debug key.
    val keystorePath = System.getenv("SIGNING_KEYSTORE_FILE")
    val fixedKey = if (keystorePath != null && file(keystorePath).exists()) {
        signingConfigs.create("fixed") {
            storeFile = file(keystorePath)
            storeType = "PKCS12"
            storePassword = System.getenv("SIGNING_PASSWORD")
            keyAlias = "finance"
            keyPassword = System.getenv("SIGNING_PASSWORD")
        }
    } else null

    buildTypes {
        debug {
            if (fixedKey != null) signingConfig = fixedKey
        }
        // What Don installs from 0.7.0 on (sheet rows 4, 5, 20): not debuggable, shrunk by R8, only the
        // arm64 libraries his phone needs, and the same key as 0.6.0, so it installs over it and keeps
        // his data. The preview screen (ui-tooling) is a debug-only library, so it is not in this build.
        release {
            if (fixedKey != null) signingConfig = fixedKey
            isMinifyEnabled = true
            isShrinkResources = true
            isDebuggable = false
            ndk { abiFilters += "arm64-v8a" }
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
        // The release build for the x86 test phones in CI, which can't run arm64-only apps: identical
        // except for the CPU types, so an upgrade over 0.6.0 and the shrunk code can be checked there.
        create("releaseCheck") {
            if (fixedKey != null) signingConfig = fixedKey
            isMinifyEnabled = true
            isShrinkResources = true
            isDebuggable = false
            ndk { abiFilters += listOf("arm64-v8a", "x86_64") }
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            matchingFallbacks += listOf("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    // Poka-yoke: any compiler warning stops the build.
    kotlinOptions { jvmTarget = "17"; allWarningsAsErrors = true }
    buildFeatures { compose = true }
    // E1 (1.1.1): the installed app carries no sample card rules (test data) and no build or debug files.
    packaging {
        resources {
            excludes += listOf(
                "rewards/sample-card-rules.json",
                "DebugProbesKt.bin",
                "kotlin-tooling-metadata.json",
                "META-INF/version-control-info.textproto",
            )
        }
    }
}

ksp {
    // Room writes each database version's schema here, so migrations can be checked against it.
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(project(":core"))
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material:material-icons-core")
    // One rounded icon family for the whole app, category icons included (Apache 2.0).
    implementation("androidx.compose.material:material-icons-extended")
    // E1 (1.1.1): the preview library is for the editor only, so the installed app doesn't carry it.
    debugImplementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    // App lock: fingerprint or face, with the phone PIN as backup.
    implementation("androidx.biometric:biometric:1.1.0")
    // biometric 1.1.0 pulls in fragment 1.2, whose FragmentActivity rejects the request codes the
    // modern file picker uses ("Can only use lower 16 bits for requestCode"): that closed the app
    // when "Choose backup file" was tapped. Fragment 1.3+ removed that check.
    implementation("androidx.fragment:fragment-ktx:1.8.5")
    // Twice-daily budget check that can alert even when the app is closed.
    implementation("androidx.work:work-runtime-ktx:2.10.0")

    // Encrypted on-device database: Room on top of SQLCipher. The key is wrapped by the Android Keystore.
    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")
    implementation("net.zetetic:sqlcipher-android:4.22.0@aar")
    implementation("androidx.sqlite:sqlite:2.4.0")
    // 1.3.0 (I3): reads screenshot text on the phone. The bundled model ships inside the app, so it needs
    // no download and no internet; the manifest removes the network permission this library asks for.
    implementation("com.google.mlkit:text-recognition:16.0.1")
    // 1.4.0 (C2): card statement PDFs, opened with their password on the phone.
    // Bouncy Castle is only for certificate-locked PDFs; bank statements use a password, so it stays out
    // (and with it a TLS class the app never uses).
    implementation("com.tom-roush:pdfbox-android:2.0.27.0") { exclude(group = "org.bouncycastle") }

    debugImplementation("androidx.compose.ui:ui-tooling")

    testImplementation("junit:junit:4.13.2")
    // Screenshot tests: each screen drawn with synthetic data on the JVM.
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("io.github.takahirom.roborazzi:roborazzi:1.32.2")
    testImplementation("io.github.takahirom.roborazzi:roborazzi-compose:1.32.2")
    testImplementation(platform("androidx.compose:compose-bom:2024.12.01"))
    testImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("androidx.test:core:1.6.1")
    testImplementation("androidx.test.ext:junit:1.2.1")

    // On-emulator tests: database upgrades, the real encrypted database, app start-up.
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test:rules:1.6.1")
    androidTestImplementation("androidx.test.espresso:espresso-intents:3.6.1")
    androidTestUtil("androidx.test:orchestrator:1.5.1")
    androidTestUtil("androidx.test.services:test-services:1.5.0")
    androidTestImplementation("androidx.test.services:storage:1.5.0")
    androidTestImplementation("androidx.room:room-testing:2.6.1")
    androidTestImplementation("androidx.work:work-testing:2.10.0")
    androidTestImplementation(platform("androidx.compose:compose-bom:2024.12.01"))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
}
