#include <jni.h>

// Both the ordinary game and its isolated practice service use this movement rule.
JNIEXPORT jint JNICALL Java_dev_modkit_polar_Route_advance(
        JNIEnv *env, jclass type, jint position, jboolean turbo) {
    (void)env;
    (void)type;
    if (position < 0 || position > 20) return -1;
    const jint next = position + (turbo ? 4 : 2);
    return next < 20 ? next : 20;
}
