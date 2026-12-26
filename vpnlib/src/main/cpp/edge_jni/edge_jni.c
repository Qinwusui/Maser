/* Plugin JNI bridge. One native edge owns the process-global uIP/N2N state. */
#include "n2n.h"
#include "edge_jni.h"
#include <stdatomic.h>
#include <stdlib.h>
#include <string.h>
#include <unistd.h>

extern atomic_int g_stop_initial;
extern int getIpAddrPrefixLength(char *mask);
static pthread_mutex_t lifecycle = PTHREAD_MUTEX_INITIALIZER;
static n2n_edge_status_t status = { .mutex = PTHREAD_MUTEX_INITIALIZER };
static int active;
static jmethodID status_method;

/* All callback threads are attached by the worker entrypoint. Never retain locals. */
static int clear_exception(JNIEnv *env) {
    if (!(*env)->ExceptionCheck(env)) return 0;
    (*env)->ExceptionClear(env);
    atomic_store(&g_stop_initial, 1);
    return 1;
}

void report_edge_status(void) {
    JNIEnv *env = NULL;
    if (!status.jvm || !status.jobj_service || !status_method) return;
    if ((*status.jvm)->GetEnv(status.jvm, (void **)&env, JNI_VERSION_1_6) != JNI_OK) return;
    pthread_mutex_lock(&status.mutex);
    int code = status.running_status;
    pthread_mutex_unlock(&status.mutex);
    (*env)->CallVoidMethod(env, status.jobj_service, status_method, code);
    clear_exception(env);
}

static void cleanup(JNIEnv *env) {
    if (status.jobj_service) (*env)->DeleteGlobalRef(env, status.jobj_service);
    free(status.cmd.enc_key);
    free(status.cmd.enc_key_file);
    free(status.cmd.devDesc);
    free(status.cmd.logpath);
    memset(&status.cmd, 0, sizeof(status.cmd));
    status.cmd.vpn_fd = -1;
    status.jobj_service = NULL;
    status.jvm = NULL;
    status_method = NULL;
    g_status = NULL;
}

static int string_field(JNIEnv *env, jobject obj, jclass cls, const char *name,
                        char *buffer, size_t capacity, char **allocated) {
    jfieldID id = (*env)->GetFieldID(env, cls, name, "Ljava/lang/String;");
    if (!id) return 0;
    jstring str = (*env)->GetObjectField(env, obj, id);
    if (!str) return 0;
    const char *s = (*env)->GetStringUTFChars(env, str, NULL);
    int ok = 0;
    if (s) {
        if (allocated) {
            *allocated = strdup(s);
            ok = *allocated != NULL;
        } else if (strlen(s) < capacity) {
            memcpy(buffer, s, strlen(s) + 1);
            ok = 1;
        }
        (*env)->ReleaseStringUTFChars(env, str, s);
    }
    (*env)->DeleteLocalRef(env, str);
    return ok;
}

static int get_command(JNIEnv *env, jobject obj) {
    if (!obj || (*env)->PushLocalFrame(env, 32) < 0) return 0;
    jclass cls = (*env)->GetObjectClass(env, obj);
    int ok = 0;
    n2n_edge_cmd_t *c = &status.cmd;
    if (!cls) goto out;
#define INT_FIELD(name, target) do { \
    jfieldID id = (*env)->GetFieldID(env, cls, name, "I"); \
    if (!id) goto out; target = (*env)->GetIntField(env, obj, id); \
} while (0)
    int type, mode, mtu;
    INT_FIELD("edgeType", type);
    INT_FIELD("ipMode", mode);
    INT_FIELD("mtu", mtu);
    if (type != EDGE_TYPE_V3 || (mode != 0 && mode != 1) || mtu < 576 || mtu > 1500) goto out;
    status.edge_type = type;
    c->ip_mode = mode;
    c->mtu = mtu;
    c->vpn_fd = -1; /* TUN is always obtained by the native worker, after IP assignment. */
    c->trace_vlevel = -1;
#define STR(name, target) if (!string_field(env, obj, cls, name, target, sizeof(target), NULL)) goto out
    STR("ipAddr", c->ip_addr);
    STR("ipNetmask", c->ip_netmask);
    STR("community", c->community);
    STR("macAddr", c->mac_addr);
    STR("encryptionMode", c->encryption_mode);
    if (!c->community[0] || getIpAddrPrefixLength(c->ip_netmask) < 0) goto out;
    if (!string_field(env, obj, cls, "encKey", NULL, 0, &c->enc_key)
        || !string_field(env, obj, cls, "devDesc", NULL, 0, &c->devDesc)) goto out;
    jfieldID header = (*env)->GetFieldID(env, cls, "headerEnc", "Z");
    if (!header) goto out;
    c->header_encryption = (*env)->GetBooleanField(env, obj, header) ? 2 : 0;
    jfieldID nodes_id = (*env)->GetFieldID(env, cls, "supernodes", "[Ljava/lang/String;");
    if (!nodes_id) goto out;
    jobjectArray nodes = (*env)->GetObjectField(env, obj, nodes_id);
    if (!nodes) goto out;
    int count = (*env)->GetArrayLength(env, nodes);
    if (count < 1 || count > EDGE_CMD_SUPERNODES_NUM) goto out;
    for (int i = 0; i < count; ++i) {
        jstring node = (*env)->GetObjectArrayElement(env, nodes, i);
        if (!node) goto out;
        const char *s = (*env)->GetStringUTFChars(env, node, NULL);
        if (!s) goto out;
        size_t len = strlen(s);
        int valid = len > 0 && len < sizeof(c->supernodes[i]);
        if (valid) memcpy(c->supernodes[i], s, len + 1);
        (*env)->ReleaseStringUTFChars(env, node, s);
        (*env)->DeleteLocalRef(env, node);
        if (!valid) goto out;
    }
    ok = !(*env)->ExceptionCheck(env);
out:
    (*env)->PopLocalFrame(env, NULL);
    return ok;
}

static void *worker(void *ignored) {
    JNIEnv *env = NULL;
    if ((*status.jvm)->AttachCurrentThread(status.jvm, &env, NULL) != JNI_OK) return NULL;
    int result = start_edge_v3(&status);
    pthread_mutex_lock(&status.mutex);
    status.running_status = result ? EDGE_STAT_FAILED : EDGE_STAT_DISCONNECT;
    pthread_mutex_unlock(&status.mutex);
    report_edge_status();
    (*status.jvm)->DetachCurrentThread(status.jvm);
    return NULL;
}

JNIEXPORT jboolean JNICALL Java_xyz_liusui_maser_plugins_n2n_N2nEngine_nativeStart(
        JNIEnv *env, jobject self, jobject cmd) {
    pthread_mutex_lock(&lifecycle);
    if (active) { pthread_mutex_unlock(&lifecycle); return JNI_FALSE; }
    atomic_store(&g_stop_initial, 0);
    int ok = get_command(env, cmd);
    if (ok) ok = (*env)->GetJavaVM(env, &status.jvm) == JNI_OK;
    if (ok) {
        status.jobj_service = (*env)->NewGlobalRef(env, self);
        jclass cls = (*env)->GetObjectClass(env, self);
        if (cls) {
            status_method = (*env)->GetMethodID(env, cls, "reportEdgeStatus", "(I)V");
            (*env)->DeleteLocalRef(env, cls);
        }
        ok = status.jobj_service && status_method && !(*env)->ExceptionCheck(env);
    }
    if (ok) {
        status.report_edge_status = report_edge_status;
        status.running_status = EDGE_STAT_CONNECTING;
        ok = pthread_create(&status.tid, NULL, worker, NULL) == 0;
    }
    if (ok) active = 1;
    else cleanup(env);
    pthread_mutex_unlock(&lifecycle);
    return ok ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL Java_xyz_liusui_maser_plugins_n2n_N2nEngine_nativeStop(
        JNIEnv *env, jobject self) {
    pthread_mutex_lock(&lifecycle);
    if (active && (*env)->IsSameObject(env, self, status.jobj_service)) {
        atomic_store(&g_stop_initial, 1);
        pthread_join(status.tid, NULL);
        cleanup(env);
        active = 0;
    }
    pthread_mutex_unlock(&lifecycle);
}

JNIEXPORT jstring JNICALL Java_xyz_liusui_maser_plugins_n2n_N2nEngine_nativeSelfTest(
        JNIEnv *env, jobject self) {
    /* Actual engine payload transform through JNI, without sockets or a TUN. */
    n2n_edge_conf_t conf = {0};
    n2n_trans_op_t op;
    const uint8_t input[] = {0x45, 0, 0, 4, 0x6e, 0x32, 0x6e};
    uint8_t encoded[32], decoded[32];
    n2n_mac_t peer = {2, 0, 0, 0, 0, 1};
    if (n2n_transop_null_init(&conf, &op)) return NULL;
    int size = op.fwd(&op, encoded, sizeof(encoded), input, sizeof(input), peer);
    int output = size > 0 ? op.rev(&op, decoded, sizeof(decoded), encoded, size, peer) : -1;
    op.deinit(&op);
    if (output != sizeof(input) || memcmp(input, decoded, sizeof(input))) return NULL;
    return (*env)->NewStringUTF(env, "n2n");
}
