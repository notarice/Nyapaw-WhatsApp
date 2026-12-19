import org.gradle.api.tasks.Exec

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.notarice.nyapawwhatsapp"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.notarice.nyapawwhatsapp"
        minSdk = 26
        targetSdk = 34
        versionCode = 1
        versionName = "1.0.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = true
        }
        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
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
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
        jniLibs {
            // Keep native libraries uncompressed so AGP can align them for
            // 16 KB page-size devices and load them without extraction.
            useLegacyPackaging = false
        }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.10.01")
    implementation(composeBom)
    androidTestImplementation(composeBom)

    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.navigation:navigation-compose:2.8.3")

    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("io.coil-kt:coil-video:2.7.0")

    implementation("androidx.media3:media3-exoplayer:1.4.1")
    implementation("androidx.media3:media3-ui:1.4.1")

    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")

    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.6.1")
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
}

// ---------------------------------------------------------------------------
// Rust core
// ---------------------------------------------------------------------------

val rustDirectory = rootProject.layout.projectDirectory.dir("rust")
val jniLibsDirectory = layout.projectDirectory.dir("src/main/jniLibs")
val rustAbis = listOf("arm64-v8a", "armeabi-v7a", "x86_64")

val buildRustCore by tasks.registering(Exec::class) {
    group = "build"
    description = "Builds the Rust core for supported Android ABIs with cargo-ndk."

    workingDir = rustDirectory.asFile
    commandLine(
        buildList {
            add("cargo")
            add("ndk")
            rustAbis.forEach { abi ->
                add("-t")
                add(abi)
            }
            add("-P")
            add("26")
            add("-o")
            add(jniLibsDirectory.asFile.absolutePath)
            add("build")
            add("--release")
        },
    )

    val ndkDirectory = android.ndkDirectory
    environment("ANDROID_NDK_HOME", ndkDirectory.absolutePath)
    environment("ANDROID_HOME", android.sdkDirectory.absolutePath)

    // Optional local overrides. They are useful on machines where the default
    // Rust host toolchain is not available or the target directory should live
    // outside the source tree.
    (project.findProperty("rustToolchain") as String?)?.let { toolchain ->
        environment("RUSTUP_TOOLCHAIN", toolchain)
    }
    (project.findProperty("rustTargetDir") as String?)?.let { targetDirectory ->
        environment("CARGO_TARGET_DIR", file(targetDirectory).absolutePath)
    }

    inputs.files(
        rustDirectory.file("Cargo.toml"),
        rustDirectory.file("Cargo.lock"),
        rustDirectory.dir("src"),
        rootProject.file(".cargo/config.toml"),
    )
    outputs.dir(jniLibsDirectory)
    onlyIf { !project.hasProperty("skipRustBuild") }
}

tasks.named("preBuild") {
    dependsOn(buildRustCore)
}
