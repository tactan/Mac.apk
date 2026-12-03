#include <jni.h>
static jint ping(JNIEnv *env, jclass cls) { (void)env; (void)cls; return 42; }
JNIEXPORT jint JNICALL JNI_OnLoad(JavaVM *vm, void *unused) {
    (void)unused;
    JNIEnv *env = 0;
    if ((*vm)->GetEnv(vm, (void **)&env, JNI_VERSION_1_6) != JNI_OK) return JNI_ERR;
    jclass cls = (*env)->FindClass(env, "probe/Plugin");
    if (!cls) return JNI_ERR;
    JNINativeMethod methods[] = {{"ping", "()I", (void *)ping}};
    if ((*env)->RegisterNatives(env, cls, methods, 1) != 0) return JNI_ERR;
    return JNI_VERSION_1_6;
}
