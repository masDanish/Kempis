plugins {
    id("com.android.application")
    // The Flutter Gradle Plugin must be applied after the Android and Kotlin Gradle plugins.
    id("dev.flutter.flutter-gradle-plugin")
}

android {
    namespace = "com.kempis.app"
    compileSdk = flutter.compileSdkVersion
    ndkVersion = flutter.ndkVersion

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    defaultConfig {
        applicationId = "com.kempis.app"
        minSdk = 29
        targetSdk = flutter.targetSdkVersion
        // Uses the version code from pubspec.yaml. When using split APKs, 1000 * ABI_VERSION
        // is added automatically by Flutter. (https://developer.android.com/studio/build/configure-apk-splits#configure-APK-versions)
        // You can force using the value of versionCode by specifying the `-P force-version-code-ignoring-abi=true`
        // flag during build.
        versionCode = flutter.versionCode
        versionName = flutter.versionName
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }

    packaging {
        // Python, FFmpeg, dan LibreOffice dijalankan dari folder pustaka, jadi harus dibongkar saat dipasang.
        jniLibs.useLegacyPackaging = true
        // Kode Java dimampatkan di dalam APK supaya unduhannya lebih kecil.
        dex.useLegacyPackaging = true
        // Mesin-mesin itu besar, jadi tiap APK hanya memuat prosesor yang diminta lewat --target-platform.
        val abi = mapOf("android-arm64" to "arm64-v8a", "android-arm" to "armeabi-v7a", "android-x64" to "x86_64", "android-x86" to "x86")
        val sasaran = (project.findProperty("target-platform") as String? ?: "android-arm64").split(",")
        jniLibs.excludes += abi.filterKeys { it !in sasaran }.values.map { "lib/$it/**" }
        resources.excludes += setOf(
            "META-INF/LICENSE*", "META-INF/NOTICE*", "META-INF/DEPENDENCIES",
            // Tabel sandi pascakuantum BouncyCastle, tidak dipakai membuka PDF.
            "org/bouncycastle/pqc/**",
        )
    }

    buildTypes {
        release {
            // Ditandatangani dengan kunci debug: cukup untuk dipasang langsung, belum untuk Play Store.
            signingConfig = signingConfigs.getByName("debug")
            // Penyusut kode dimatikan: beberapa pustaka memanggil kelasnya lewat refleksi, dan kelas yang terbuang
            // baru ketahuan saat fiturnya dipakai. Yang besar di APK ini mesin C++, jadi penghematannya kecil.
            isMinifyEnabled = false
            isShrinkResources = false
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget = org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17
    }
}

flutter {
    source = "../.."
}

dependencies {
    implementation("androidx.media3:media3-transformer:1.11.2")
    implementation("androidx.media3:media3-effect:1.11.2")
    implementation("androidx.media3:media3-common:1.11.2")
    implementation("androidx.exifinterface:exifinterface:1.4.2")
    implementation("com.tom-roush:pdfbox-android:2.0.27.0")
    implementation("io.github.junkfood02.youtubedl-android:library:0.18.1")
    implementation("io.github.junkfood02.youtubedl-android:ffmpeg:0.18.1")
    implementation("me.zhanghai.android.libarchive:library:1.1.6")
}
