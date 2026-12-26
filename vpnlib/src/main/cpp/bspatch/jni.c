#include <jni.h>
#include "bspatch.h"
JNIEXPORT jboolean JNICALL Java_xyz_liusui_maser_n2n_update_BsdiffPatcher_applyNative(
        JNIEnv *env, jobject self, jstring base, jstring delta, jstring out) {
    (void)self;
    const char *a = (*env)->GetStringUTFChars(env, base, NULL);
    const char *b = a ? (*env)->GetStringUTFChars(env, delta, NULL) : NULL;
    const char *c = b ? (*env)->GetStringUTFChars(env, out, NULL) : NULL;
    int ok = c && maser_bspatch(a, b, c) == 0;
    if (c) (*env)->ReleaseStringUTFChars(env, out, c);
    if (b) (*env)->ReleaseStringUTFChars(env, delta, b);
    if (a) (*env)->ReleaseStringUTFChars(env, base, a);
    return ok ? JNI_TRUE : JNI_FALSE;
}
