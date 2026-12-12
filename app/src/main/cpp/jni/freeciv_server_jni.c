#include <jni.h>
#include <android/log.h>
#include <pthread.h>
#include <setjmp.h>
#include <signal.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <unistd.h>
#include <errno.h>

#define LOG_TAG "FreecivServerJNI"
#define ALOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define ALOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

extern int freeciv_server_main(int argc, char *argv[]);
extern void __real_exit(int status) __attribute__((noreturn));

static JavaVM *g_jvm = NULL;
static jclass g_bridge_cls = NULL;
static jmethodID g_on_native_log = NULL;
static jmethodID g_on_native_exited = NULL;

static pthread_t g_server_thread;
static int g_server_thread_active = 0;
static pthread_t g_log_thread;
static pthread_key_t g_srv_tls_key;
static pthread_once_t g_tls_once = PTHREAD_ONCE_INIT;

static sigjmp_buf g_server_jmp;
static volatile int g_server_running = 0;
static volatile int g_log_running = 0;

static int g_stdin_pipe[2] = { -1, -1 };
static int g_log_pipe[2] = { -1, -1 };
static pthread_mutex_t g_srv_mutex = PTHREAD_MUTEX_INITIALIZER;
static pthread_cond_t g_srv_exit_cond = PTHREAD_COND_INITIALIZER;

typedef struct {
    char *data_path;
    char *saves_path;
    int port;
    char *ruleset;
    char *load_save_path;
    char *init_script_path;
} server_start_args_t;

static void init_tls_key(void) {
    pthread_key_create(&g_srv_tls_key, NULL);
}

JNIEXPORT jint JNICALL JNI_OnLoad(JavaVM *vm, void *reserved) {
    (void)reserved;
    g_jvm = vm;
    return JNI_VERSION_1_6;
}

void __wrap_exit(int status) {
    if (pthread_getspecific(g_srv_tls_key) != NULL) {
        siglongjmp(g_server_jmp, status == 0 ? 1000 : status);
    }
    __real_exit(status);
}

static void emit_log_line(JNIEnv *env, const char *line) {
    if (!env || !g_bridge_cls || !g_on_native_log || !line || !line[0]) return;
    jstring jline = (*env)->NewStringUTF(env, line);
    if (jline) {
        (*env)->CallStaticVoidMethod(env, g_bridge_cls, g_on_native_log, jline);
        if ((*env)->ExceptionCheck(env)) {
            (*env)->ExceptionClear(env);
        }
        (*env)->DeleteLocalRef(env, jline);
    }
}

static void *log_reader_fn(void *arg) {
    (void)arg;
    pthread_setname_np(pthread_self(), "FreecivLog");
    JNIEnv *env = NULL;
    int attached = 0;
    if (g_jvm && (*g_jvm)->AttachCurrentThread(g_jvm, &env, NULL) == JNI_OK) {
        attached = 1;
    }

    char buf[1024];
    char line[2048];
    size_t line_len = 0;

    while (g_log_running && g_log_pipe[0] >= 0) {
        ssize_t n = read(g_log_pipe[0], buf, sizeof(buf));
        if (n <= 0) {
            if (n < 0 && errno == EINTR) continue;
            break;
        }
        for (ssize_t i = 0; i < n; i++) {
            char c = buf[i];
            if (c == '\r') continue;
            if (c == '\n') {
                line[line_len] = '\0';
                if (line_len > 0) {
                    ALOGI("%s", line);
                    emit_log_line(env, line);
                }
                line_len = 0;
            } else if (line_len < sizeof(line) - 1) {
                line[line_len++] = c;
            }
        }
    }
    if (line_len > 0) {
        line[line_len] = '\0';
        ALOGI("%s", line);
        emit_log_line(env, line);
    }

    if (attached && g_jvm) {
        (*g_jvm)->DetachCurrentThread(g_jvm);
    }
    return NULL;
}

static void *server_thread_fn(void *raw) {
    pthread_setname_np(pthread_self(), "FreecivServer");
    server_start_args_t *args = (server_start_args_t *)raw;
    pthread_once(&g_tls_once, init_tls_key);
    pthread_setspecific(g_srv_tls_key, (void *)(uintptr_t)1);

    setenv("FREECIV_DATA_PATH", args->data_path, 1);
    setenv("FREECIV_SAVE_PATH", args->saves_path, 1);
    setenv("HOME", args->saves_path, 1);

    char port_str[16];
    snprintf(port_str, sizeof(port_str), "%d", args->port);

    const char *argv[20];
    int argc = 0;
    argv[argc++] = "freeciv-server";
    argv[argc++] = "--port";
    argv[argc++] = port_str;
    argv[argc++] = "--bind";
    argv[argc++] = "127.0.0.1";
    argv[argc++] = "--saves";
    argv[argc++] = args->saves_path;
    argv[argc++] = "--scenarios";
    argv[argc++] = args->saves_path;
    argv[argc++] = "--Announce";
    argv[argc++] = "none";

    if (args->load_save_path && args->load_save_path[0] != '\0') {
        argv[argc++] = "--file";
        argv[argc++] = args->load_save_path;
    } else {
        if (args->ruleset && args->ruleset[0] != '\0') {
            argv[argc++] = "--ruleset";
            argv[argc++] = args->ruleset;
        }
        if (args->init_script_path && args->init_script_path[0] != '\0') {
            argv[argc++] = "--read";
            argv[argc++] = args->init_script_path;
        }
    }
    argv[argc] = NULL;

    int exit_code = 0;
    int jmp_val = sigsetjmp(g_server_jmp, 1);
    if (jmp_val == 0) {
        exit_code = freeciv_server_main(argc, (char **)argv);
    } else {
        exit_code = (jmp_val == 1000) ? 0 : jmp_val;
    }

    pthread_setspecific(g_srv_tls_key, NULL);

    free(args->data_path);
    free(args->saves_path);
    free(args->ruleset);
    free(args->load_save_path);
    free(args->init_script_path);
    free(args);

    pthread_mutex_lock(&g_srv_mutex);
    g_server_running = 0;
    if (g_stdin_pipe[1] >= 0) {
        close(g_stdin_pipe[1]);
        g_stdin_pipe[1] = -1;
    }
    if (g_stdin_pipe[0] >= 0) {
        close(g_stdin_pipe[0]);
        g_stdin_pipe[0] = -1;
    }
    pthread_cond_broadcast(&g_srv_exit_cond);
    pthread_mutex_unlock(&g_srv_mutex);

    if (g_jvm && g_bridge_cls && g_on_native_exited) {
        JNIEnv *env = NULL;
        int attached = 0;
        if ((*g_jvm)->AttachCurrentThread(g_jvm, &env, NULL) == JNI_OK) {
            attached = 1;
        }
        if (env) {
            (*env)->CallStaticVoidMethod(env, g_bridge_cls, g_on_native_exited, (jint)exit_code);
            if ((*env)->ExceptionCheck(env)) {
                (*env)->ExceptionClear(env);
            }
        }
        if (attached) {
            (*g_jvm)->DetachCurrentThread(g_jvm);
        }
    }

    return NULL;
}

JNIEXPORT jboolean JNICALL
Java_com_example_freeciv_net_NativeServerBridge_nativeStartServer(
    JNIEnv *env, jobject thiz,
    jstring jDataPath, jstring jSavesPath, jint port, jstring jRuleset,
    jstring jLoadSavePath, jstring jInitScriptPath
) {
    (void)thiz;
    pthread_mutex_lock(&g_srv_mutex);
    if (g_server_running) {
        pthread_mutex_unlock(&g_srv_mutex);
        return JNI_TRUE;
    }
    if (g_server_thread_active) {
        pthread_t old_thread = g_server_thread;
        g_server_thread_active = 0;
        pthread_mutex_unlock(&g_srv_mutex);
        pthread_join(old_thread, NULL);
        pthread_mutex_lock(&g_srv_mutex);
        if (g_server_running) {
            pthread_mutex_unlock(&g_srv_mutex);
            return JNI_TRUE;
        }
    }

    if (g_bridge_cls == NULL) {
        jclass cls = (*env)->FindClass(env, "com/example/freeciv/net/NativeServerBridge");
        if (cls) {
            g_bridge_cls = (jclass)(*env)->NewGlobalRef(env, cls);
            g_on_native_log = (*env)->GetStaticMethodID(env, g_bridge_cls, "onNativeLog", "(Ljava/lang/String;)V");
            g_on_native_exited = (*env)->GetStaticMethodID(env, g_bridge_cls, "onNativeServerExited", "(I)V");
            (*env)->DeleteLocalRef(env, cls);
        }
    }

    if (pipe(g_stdin_pipe) != 0) {
        ALOGE("Failed creating stdin pipe");
        pthread_mutex_unlock(&g_srv_mutex);
        return JNI_FALSE;
    }
    dup2(g_stdin_pipe[0], STDIN_FILENO);
    clearerr(stdin);
    setvbuf(stdin, NULL, _IONBF, 0);

    if (!g_log_running) {
        if (pipe(g_log_pipe) == 0) {
            dup2(g_log_pipe[1], STDOUT_FILENO);
            dup2(g_log_pipe[1], STDERR_FILENO);
            setvbuf(stdout, NULL, _IOLBF, 0);
            setvbuf(stderr, NULL, _IONBF, 0);
            g_log_running = 1;
            pthread_create(&g_log_thread, NULL, log_reader_fn, NULL);
            pthread_detach(g_log_thread);
        }
    }

    const char *data_c = (*env)->GetStringUTFChars(env, jDataPath, NULL);
    const char *saves_c = (*env)->GetStringUTFChars(env, jSavesPath, NULL);
    const char *ruleset_c = (*env)->GetStringUTFChars(env, jRuleset, NULL);
    const char *save_c = (*env)->GetStringUTFChars(env, jLoadSavePath, NULL);
    const char *script_c = jInitScriptPath ? (*env)->GetStringUTFChars(env, jInitScriptPath, NULL) : NULL;

    server_start_args_t *args = (server_start_args_t *)calloc(1, sizeof(server_start_args_t));
    args->data_path = strdup(data_c ? data_c : ".");
    args->saves_path = strdup(saves_c ? saves_c : ".");
    args->port = (int)port;
    args->ruleset = strdup(ruleset_c ? ruleset_c : "civ2civ3");
    args->load_save_path = strdup(save_c ? save_c : "");
    args->init_script_path = strdup(script_c ? script_c : "");

    (*env)->ReleaseStringUTFChars(env, jDataPath, data_c);
    (*env)->ReleaseStringUTFChars(env, jSavesPath, saves_c);
    (*env)->ReleaseStringUTFChars(env, jRuleset, ruleset_c);
    (*env)->ReleaseStringUTFChars(env, jLoadSavePath, save_c);
    if (script_c) (*env)->ReleaseStringUTFChars(env, jInitScriptPath, script_c);

    signal(SIGPIPE, SIG_IGN);
    g_server_running = 1;
    if (pthread_create(&g_server_thread, NULL, server_thread_fn, args) != 0) {
        g_server_running = 0;
        if (g_stdin_pipe[1] >= 0) { close(g_stdin_pipe[1]); g_stdin_pipe[1] = -1; }
        if (g_stdin_pipe[0] >= 0) { close(g_stdin_pipe[0]); g_stdin_pipe[0] = -1; }
        free(args->data_path);
        free(args->saves_path);
        free(args->ruleset);
        free(args->load_save_path);
        free(args->init_script_path);
        free(args);
        pthread_mutex_unlock(&g_srv_mutex);
        return JNI_FALSE;
    }
    g_server_thread_active = 1;
    pthread_mutex_unlock(&g_srv_mutex);
    return JNI_TRUE;
}

JNIEXPORT void JNICALL
Java_com_example_freeciv_net_NativeServerBridge_nativeSendCommand(
    JNIEnv *env, jobject thiz, jstring jCmd
) {
    (void)thiz;
    const char *cmd = (*env)->GetStringUTFChars(env, jCmd, NULL);
    if (!cmd) return;

    pthread_mutex_lock(&g_srv_mutex);
    if (g_server_running && g_stdin_pipe[1] >= 0) {
        size_t len = strlen(cmd);
        char *buf = (char *)malloc(len + 2);
        if (buf) {
            memcpy(buf, cmd, len);
            buf[len] = '\n';
            buf[len + 1] = '\0';
            ssize_t ignored = write(g_stdin_pipe[1], buf, len + 1);
            (void)ignored;
            free(buf);
        }
    }
    pthread_mutex_unlock(&g_srv_mutex);
    (*env)->ReleaseStringUTFChars(env, jCmd, cmd);
}

JNIEXPORT void JNICALL
Java_com_example_freeciv_net_NativeServerBridge_nativeStopServer(JNIEnv *env, jobject thiz) {
    (void)env;
    (void)thiz;
    pthread_mutex_lock(&g_srv_mutex);
    if (g_server_running && g_stdin_pipe[1] >= 0) {
        const char *quit_cmd = "/quit\n";
        ssize_t ignored = write(g_stdin_pipe[1], quit_cmd, strlen(quit_cmd));
        (void)ignored;
        struct timespec ts;
        clock_gettime(CLOCK_REALTIME, &ts);
        ts.tv_sec += 5;
        while (g_server_running) {
            if (pthread_cond_timedwait(&g_srv_exit_cond, &g_srv_mutex, &ts) == ETIMEDOUT) {
                break;
            }
        }
    }
    if (!g_server_running && g_server_thread_active) {
        pthread_t srv_thread = g_server_thread;
        g_server_thread_active = 0;
        pthread_mutex_unlock(&g_srv_mutex);
        pthread_join(srv_thread, NULL);
        return;
    }
    pthread_mutex_unlock(&g_srv_mutex);
}
