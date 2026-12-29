// Penghubung kecil ke LibreOfficeKit. Pustaka Java resminya tidak menerima opsi
// filter saat membuka file dan tidak melaporkan berhasil tidaknya penyimpanan.
#define LOK_USE_UNSTABLE_API
#include <jni.h>
#include <LibreOfficeKit/LibreOfficeKit.h>
#include <string>

static std::string teks(JNIEnv* e, jstring s) {
    if (!s) return {};
    const char* c = e->GetStringUTFChars(s, nullptr);
    std::string r(c ? c : "");
    if (c) e->ReleaseStringUTFChars(s, c);
    return r;
}

static LibreOfficeKit* kit(JNIEnv* e, jobject b) {
    return static_cast<LibreOfficeKit*>(e->GetDirectBufferAddress(b));
}

static LibreOfficeKitDocument* dok(jlong d) { return reinterpret_cast<LibreOfficeKitDocument*>(d); }

extern "C" {

JNIEXPORT jlong JNICALL Java_com_kempis_app_MesinKantor_muat(JNIEnv* e, jclass, jobject k, jstring url, jstring opsi) {
    LibreOfficeKit* o = kit(e, k);
    return reinterpret_cast<jlong>(o->pClass->documentLoadWithOptions(o, teks(e, url).c_str(), teks(e, opsi).c_str()));
}

JNIEXPORT jboolean JNICALL Java_com_kempis_app_MesinKantor_simpan(
    JNIEnv* e, jclass, jlong d, jstring url, jstring format, jstring opsi) {
    return dok(d)->pClass->saveAs(dok(d), teks(e, url).c_str(), teks(e, format).c_str(), teks(e, opsi).c_str()) != 0;
}

JNIEXPORT jint JNICALL Java_com_kempis_app_MesinKantor_jenis(JNIEnv*, jclass, jlong d) {
    return dok(d)->pClass->getDocumentType(dok(d));
}

JNIEXPORT void JNICALL Java_com_kempis_app_MesinKantor_tutup(JNIEnv*, jclass, jlong d) {
    dok(d)->pClass->destroy(dok(d));
}

JNIEXPORT jstring JNICALL Java_com_kempis_app_MesinKantor_galat(JNIEnv* e, jclass, jobject k) {
    LibreOfficeKit* o = kit(e, k);
    char* c = o->pClass->getError(o);
    jstring r = e->NewStringUTF(c ? c : "");
    if (c) o->pClass->freeError(c);
    return r;
}

}
