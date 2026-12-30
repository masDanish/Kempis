package android.graphics.pdf

import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.Rect
import android.os.ParcelFileDescriptor
import com.kempis.app.Program
import com.sun.jna.Library
import com.sun.jna.Memory
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.Structure
import java.awt.image.DataBufferInt
import java.io.Closeable
import java.io.File
import java.io.IOException

/** Penggambar PDF yang sama dengan Android, PDFium, diambil dari LibreOffice yang ikut dibawa. */
interface Pdfium : Library {
    fun FPDF_InitLibrary()
    fun FPDF_LoadDocument(jalur: ByteArray, sandi: String?): Pointer?
    fun FPDF_CloseDocument(d: Pointer)
    fun FPDF_GetPageCount(d: Pointer): Int
    fun FPDF_LoadPage(d: Pointer, i: Int): Pointer?
    fun FPDF_ClosePage(p: Pointer)
    fun FPDF_GetPageWidthF(p: Pointer): Float
    fun FPDF_GetPageHeightF(p: Pointer): Float
    fun FPDFBitmap_CreateEx(w: Int, h: Int, f: Int, d: Pointer, langkah: Int): Pointer?
    fun FPDFBitmap_Destroy(b: Pointer)
    fun FPDF_RenderPageBitmapWithMatrix(b: Pointer, p: Pointer, m: Matriks, potong: Persegi, tanda: Int)

    @Structure.FieldOrder("a", "b", "c", "d", "e", "f")
    class Matriks : Structure() {
        @JvmField var a = 0f; @JvmField var b = 0f; @JvmField var c = 0f; @JvmField var d = 0f; @JvmField var e = 0f; @JvmField var f = 0f
    }

    @Structure.FieldOrder("kiri", "atas", "kanan", "bawah")
    class Persegi : Structure() {
        @JvmField var kiri = 0f; @JvmField var atas = 0f; @JvmField var kanan = 0f; @JvmField var bawah = 0f
    }

    companion object {
        /** PDFium tidak aman dipakai beberapa thread sekaligus. */
        val kunci = Any()
        val p: Pdfium by lazy {
            // Pustaka pendampingnya dicari Windows di folder yang sama.
            Native.load(File(Program.kantor, "program/pdfiumlo.dll").path, Pdfium::class.java, mapOf(Library.OPTION_OPEN_FLAGS to 8)).also { it.FPDF_InitLibrary() }
        }
    }
}

class PdfRenderer(fd: ParcelFileDescriptor) : Closeable {
    private val d: Pointer

    init {
        val f = fd.berkas
        fd.close()
        d = try {
            synchronized(Pdfium.kunci) { Pdfium.p.FPDF_LoadDocument(f.path.toByteArray() + 0, null) }
        } catch (e: UnsatisfiedLinkError) {
            throw IOException("PDFium tidak ada", e)
        } ?: throw IOException("PDFium menolak file ini")
    }

    val pageCount get() = synchronized(Pdfium.kunci) { Pdfium.p.FPDF_GetPageCount(d) }
    fun openPage(i: Int) = Page(synchronized(Pdfium.kunci) { Pdfium.p.FPDF_LoadPage(d, i) } ?: throw IllegalStateException("Halaman $i"))
    override fun close() = synchronized(Pdfium.kunci) { Pdfium.p.FPDF_CloseDocument(d) }

    class Page internal constructor(private val p: Pointer) : Closeable {
        val width = synchronized(Pdfium.kunci) { Pdfium.p.FPDF_GetPageWidthF(p) }.toInt()
        val height = synchronized(Pdfium.kunci) { Pdfium.p.FPDF_GetPageHeightF(p) }.toInt()

        fun render(b: Bitmap, potong: Rect?, m: Matrix, mode: Int) = synchronized(Pdfium.kunci) {
            val data = (b.raster.dataBuffer as DataBufferInt).data
            Memory(4L * data.size).use { mem ->
                mem.write(0, data, 0, data.size)
                val x = Pdfium.p.FPDFBitmap_CreateEx(b.width, b.height, 4, mem, b.width * 4) ?: throw IllegalStateException("Memori habis")
                try {
                    val r = potong ?: Rect(0, 0, b.width, b.height)
                    Pdfium.p.FPDF_RenderPageBitmapWithMatrix(
                        x, p,
                        Pdfium.Matriks().apply { a = m.t.scaleX.toFloat(); this.b = m.t.shearY.toFloat(); c = m.t.shearX.toFloat(); d = m.t.scaleY.toFloat(); e = m.t.translateX.toFloat(); f = m.t.translateY.toFloat() },
                        Pdfium.Persegi().apply { kiri = r.left.toFloat(); atas = r.top.toFloat(); kanan = r.right.toFloat(); bawah = r.bottom.toFloat() },
                        if (mode == RENDER_MODE_FOR_PRINT) 0x801 else 1,
                    )
                } finally {
                    Pdfium.p.FPDFBitmap_Destroy(x)
                }
                mem.read(0, data, 0, data.size)
                // Catatan di PDF kadang membuat titiknya tembus pandang, padahal halamannya selalu putih penuh.
                for (i in data.indices) data[i] = data[i] or (255 shl 24)
            }
        }

        override fun close() = synchronized(Pdfium.kunci) { Pdfium.p.FPDF_ClosePage(p) }

        companion object { const val RENDER_MODE_FOR_PRINT = 2 }
    }
}
