import java.util.zip.ZipFile

plugins {
    id("org.jetbrains.kotlin.jvm") version "2.4.20"
    application
}

// OneDrive mengunci file yang baru ditulis, jadi hasil rakitan boleh dialihkan ke folder lain.
providers.gradleProperty("rakit").orNull?.let { layout.buildDirectory = file(it) }

repositories {
    google()
    mavenCentral()
}

dependencies {
    implementation("org.apache.pdfbox:pdfbox:2.0.35")
    implementation("org.apache.pdfbox:jbig2-imageio:3.0.4")
    implementation("org.json:json:20250517")
    implementation("com.google.code.gson:gson:2.13.2")
    implementation("net.sf.kxml:kxml2:2.3.0")
    implementation("net.java.dev.jna:jna-platform:5.18.1")
    compileOnly("org.jspecify:jspecify:1.0.0")
    implementation(files(layout.buildDirectory.file("exif.jar")).builtBy("ambilExif"))
}

val aar: Configuration by configurations.creating { isTransitive = false }
dependencies { aar("androidx.exifinterface:exifinterface:1.4.2@aar") }

val ambilExif by tasks.registering {
    val asal = aar.incoming.files
    val tujuan = layout.buildDirectory.file("exif.jar")
    inputs.files(asal)
    outputs.file(tujuan)
    doLast {
        ZipFile(asal.singleFile).use { z -> tujuan.get().asFile.outputStream().use { o -> z.getInputStream(z.getEntry("classes.jar")).copyTo(o) } }
    }
}

/**
 * Kode kompres, unduh, dan ubah format diambil langsung dari aplikasi Android, jadi perbaikan di sana ikut berlaku di sini.
 * Yang diganti hanya nama paket PDFBox dan beberapa baris yang memang khusus Android.
 */
val salinInti by tasks.registering {
    val asal = file("../android/app/src/main/kotlin/com/kempis/app")
    val tujuan = layout.buildDirectory.dir("inti").get().asFile
    val lewati = setOf("MainActivity.kt", "LayananKerja.kt", "Pemberitahuan.kt", "Media.kt", "Kantor.kt", "MesinKantor.kt", "Alat.kt", "Jembatan.kt", "Pilihan.kt")
    inputs.dir(asal)
    inputs.file("build.gradle.kts")
    outputs.dir(tujuan)
    doLast {
        val ganti = mapOf(
            "Model.kt" to listOf("Ruang penyimpanan HP" to "Ruang di drive ini"),
            "Dokumen.kt" to listOf(".opaqueImage" to ".gambarPenuh"),
            "Ffmpeg.kt" to listOf(
                Regex("    @Synchronized\\s+fun siapkan.*?(?=    fun periksa)", RegexOption.DOT_MATCHES_ALL) to
                    "    private fun proses(ctx: Context, program: String, arg: List<String>, gabung: Boolean) = Program.mulai(program, arg, gabung)\n\n",
                "import com.yausername.ffmpeg.FFmpeg\n" to "",
                "import com.yausername.youtubedl_android.YoutubeDL\n" to "",
                "    private var siap = false\n" to "",
            ),
            "Unduh.kt" to listOf(
                Regex("/\\*\\* Mengurus program yt-dlp.*?(?=/\\*\\* Kemajuan dalam persen)", RegexOption.DOT_MATCHES_ALL) to "",
                "(Linux; Android 14)" to "(Windows NT 10.0; Win64; x64)", " Mobile Safari" to " Safari",
                "Ruang penyimpanan HP" to "Ruang di drive ini",
                "suaraTiktok(k, it) else it }" to "suaraTiktok(k, it) else if (audio) it else Media.bisaDiputar(k, it) }",
            ),
        )
        tujuan.deleteRecursively()
        for (f in asal.walk().filter { it.extension == "kt" && it.name !in lewati }) {
            var t = f.readText().replace("\r\n", "\n").replace("com.tom_roush.pdfbox.rendering.PDFRenderer", "com.kempis.app.PDFRenderer").replace("com.tom_roush.pdfbox", "org.apache.pdfbox")
            for ((dari, ke) in ganti[f.name].orEmpty()) {
                val baru = if (dari is Regex) dari.replace(t, Regex.escapeReplacement(ke)) else t.replace(dari as String, ke)
                check(baru != t) { "${f.name}: \"$dari\" tidak ada lagi, sesuaikan build.gradle.kts" }
                t = baru
            }
            File(tujuan, f.relativeTo(asal).path).apply { parentFile.mkdirs() }.writeText(t)
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget = org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_21
        suppressWarnings = true
    }
    sourceSets.main { kotlin.srcDir(salinInti) }
}

java { sourceCompatibility = JavaVersion.VERSION_21; targetCompatibility = JavaVersion.VERSION_21 }

application { mainClass = "com.kempis.app.UtamaKt" }

/** Semua JAR dalam satu folder, siap dibungkus bersama aplikasinya. */
tasks.register<Sync>("kumpulkan") {
    from(tasks.jar, configurations.runtimeClasspath)
    into(layout.buildDirectory.dir("jar"))
}
