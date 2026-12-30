package android.net

import java.io.File

/** Tautan untuk unduhan, atau alamat file di komputer ini. */
data class Uri(private val s: String) {
    val path get() = s
    override fun toString() = s

    companion object {
        fun parse(s: String) = Uri(s)
        fun fromFile(f: File) = Uri(f.path)
    }
}
