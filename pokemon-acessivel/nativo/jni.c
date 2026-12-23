#include "ponte.h"
#include <android/bitmap.h>
#include <jni.h>
#include <string.h>

#define F(tipo, nome) JNIEXPORT tipo JNICALL Java_br_pokemonacessivel_Nucleo_##nome

/* NewStringUTF derruba o app se o texto não for UTF-8 válido: devolve bytes e o Java converte */
static jbyteArray bytes(JNIEnv* e, const char* s) {
	jsize n = strlen(s);
	jbyteArray a = (*e)->NewByteArray(e, n);
	(*e)->SetByteArrayRegion(e, a, 0, n, (const jbyte*) s);
	return a;
}

F(jboolean, abrir)(JNIEnv* e, jclass c, jstring rom, jstring save, jstring dir, jstring shim, jstring dados) {
	jstring s[5] = { rom, save, dir, shim, dados };
	const char* p[5];
	for (int i = 0; i < 5; ++i) p[i] = (*e)->GetStringUTFChars(e, s[i], NULL);
	bool ok = ponte_abrir(p[0], p[1], p[2], p[3], p[4]);
	for (int i = 0; i < 5; ++i) (*e)->ReleaseStringUTFChars(e, s[i], p[i]);
	return ok;
}
F(void, fechar)(JNIEnv* e, jclass c) { ponte_fechar(); }
F(void, quadro)(JNIEnv* e, jclass c, jint teclas) { ponte_quadro(teclas); }
F(void, comando)(JNIEnv* e, jclass c, jstring s) {
	const char* p = (*e)->GetStringUTFChars(e, s, NULL);
	ponte_comando(p);
	(*e)->ReleaseStringUTFChars(e, s, p);
}
F(jbyteArray, falas)(JNIEnv* e, jclass c) { return bytes(e, ponte_falas()); }
F(jbyteArray, sons)(JNIEnv* e, jclass c) { return bytes(e, ponte_sons()); }
F(jbyteArray, erro)(JNIEnv* e, jclass c) { return bytes(e, ponte_erro()); }
F(jint, audio)(JNIEnv* e, jclass c, jshortArray destino, jint taxa) {
	jshort* p = (*e)->GetShortArrayElements(e, destino, NULL);
	int n = ponte_audio(p, (*e)->GetArrayLength(e, destino) / 2, taxa);
	(*e)->ReleaseShortArrayElements(e, destino, p, 0);
	return n;
}
/* copia a tela para um bitmap de 240x160 (GBA) ou 160x144 (GB) */
F(void, tela)(JNIEnv* e, jclass c, jobject bitmap) {
	unsigned w = 0, h = 0, passo;
	const uint32_t* t = ponte_tela(&w, &h, &passo);
	AndroidBitmapInfo i;
	void* px;
	if (AndroidBitmap_getInfo(e, bitmap, &i) || AndroidBitmap_lockPixels(e, bitmap, &px)) return;
	for (unsigned y = 0; y < h && y < i.height; ++y) {
		uint32_t* d = (uint32_t*) ((char*) px + y * i.stride);
		for (unsigned x = 0; x < w && x < i.width; ++x) d[x] = t[y * passo + x] | 0xFF000000u;
	}
	AndroidBitmap_unlockPixels(e, bitmap);
}
F(jboolean, estado)(JNIEnv* e, jclass c, jstring caminho, jboolean gravar) {
	const char* p = (*e)->GetStringUTFChars(e, caminho, NULL);
	bool ok = ponte_estado(p, gravar);
	(*e)->ReleaseStringUTFChars(e, caminho, p);
	return ok;
}
