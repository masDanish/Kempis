package android.util

import org.kxml2.io.KXmlParser
import org.xmlpull.v1.XmlPullParser

typealias JsonReader = com.google.gson.stream.JsonReader
typealias JsonToken = com.google.gson.stream.JsonToken

/** Catatan masalah ditulis ke stderr, karena stdout dipakai berbicara dengan tampilan. */
object Log {
    private fun tulis(t: Char, p: String?, e: Throwable?): Int {
        System.err.println("$t $p" + (e?.let { "\n" + it.stackTraceToString() } ?: ""))
        return 0
    }

    @JvmStatic fun d(t: String?, p: String?) = 0
    @JvmStatic fun d(t: String?, p: String?, e: Throwable?) = 0
    @JvmStatic fun i(t: String?, p: String?) = tulis('I', p, null)
    @JvmStatic fun w(t: String?, p: String?) = tulis('W', p, null)
    @JvmStatic fun w(t: String?, p: String?, e: Throwable?) = tulis('W', p, e)
    @JvmStatic fun e(t: String?, p: String?) = tulis('E', p, null)
    @JvmStatic fun e(t: String?, p: String?, e: Throwable?) = tulis('E', p, e)
    @JvmStatic fun isLoggable(t: String?, n: Int) = false
}

object Xml {
    fun newPullParser(): XmlPullParser = KXmlParser()
}

object Base64 {
    const val NO_WRAP = 2
    fun encodeToString(d: ByteArray, @Suppress("UNUSED_PARAMETER") tanda: Int): String = java.util.Base64.getEncoder().encodeToString(d)
}

class Pair<A, B>(@JvmField val first: A, @JvmField val second: B) {
    companion object { @JvmStatic fun <A, B> create(a: A, b: B) = Pair(a, b) }
}
