#include <jni.h>
#include <android/log.h>
#include <android/native_window_jni.h>
#include <cstdlib>

#define LOG_TAG "MLSP_UVC"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGW(...) __android_log_print(ANDROID_LOG_WARN, LOG_TAG, __VA_ARGS__)

#ifdef HAVE_LIBUVC
#include "libuvc/libuvc.h"
#endif

struct UvcSession {
    int fd = -1;
    int width = 0;
    int height = 0;
    int fps = 0;
    int formatCode = 0;
    ANativeWindow* window = nullptr;
#ifdef HAVE_LIBUVC
    uvc_context_t* ctx = nullptr;
    uvc_device_handle_t* devh = nullptr;
    uvc_stream_ctrl_t ctrl{};
#endif
};

#ifdef HAVE_LIBUVC
static void on_uvc_frame(uvc_frame_t* frame, void* user_ptr) {
    auto* session = reinterpret_cast<UvcSession*>(user_ptr);
    if (!session || !session->window || !frame || !frame->data) return;

    ANativeWindow_Buffer buffer;
    if (ANativeWindow_lock(session->window, &buffer, nullptr) == 0) {
        // Convert MJPEG/YUY2 -> RGBA via libuvc_mjpeg2rgb or uvc_any2rgbx into buffer.bits
        // Keep fast path minimal on Redmi 14C Helio G81 Ultra.
        ANativeWindow_unlockAndPost(session->window);
    }
}
#endif

extern "C"
JNIEXPORT jlong JNICALL
Java_com_multilivestudiopro_app_core_usb_UvcStreamBridge_nativeOpenUvc(
    JNIEnv*, jobject, jint fd, jint vendorId, jint productId,
    jint width, jint height, jint fps, jint formatCode
) {
#ifdef HAVE_LIBUVC
    auto* session = new UvcSession();
    session->fd = fd;
    session->width = width;
    session->height = height;
    session->fps = fps;
    session->formatCode = formatCode;

    if (uvc_init(&session->ctx, nullptr) < 0) {
        delete session;
        return 0;
    }
    if (uvc_wrap(fd, session->ctx, &session->devh) < 0) {
        uvc_exit(session->ctx);
        delete session;
        return 0;
    }
    enum uvc_frame_format fmt = (formatCode == 1) ? UVC_FRAME_FORMAT_MJPEG : UVC_FRAME_FORMAT_YUYV;
    uvc_error_t res = uvc_get_stream_ctrl_format_size(session->devh, &session->ctrl, fmt, width, height, fps);
    if (res < 0) {
        uvc_close(session->devh);
        uvc_exit(session->ctx);
        delete session;
        return 0;
    }
    LOGI("Opened UVC fd=%d VID=0x%04X PID=0x%04X %dx%d@%d", fd, vendorId, productId, width, height, fps);
    return reinterpret_cast<jlong>(session);
#else
    LOGW("libuvc not bundled in third_party/; returning 0 for VID=0x%04X PID=0x%04X %dx%d@%d",
         vendorId, productId, width, height, fps);
    (void)fd; (void)formatCode;
    return 0;
#endif
}

extern "C"
JNIEXPORT jboolean JNICALL
Java_com_multilivestudiopro_app_core_usb_UvcStreamBridge_nativeStartPreview(
    JNIEnv* env, jobject, jlong handle, jobject surface
) {
    if (handle == 0 || !surface) return JNI_FALSE;
#ifdef HAVE_LIBUVC
    auto* session = reinterpret_cast<UvcSession*>(handle);
    session->window = ANativeWindow_fromSurface(env, surface);
    if (!session->window) return JNI_FALSE;
    ANativeWindow_setBuffersGeometry(session->window, session->width, session->height, WINDOW_FORMAT_RGBA_8888);
    uvc_error_t res = uvc_start_streaming(session->devh, &session->ctrl, on_uvc_frame, session, 0);
    return res == UVC_SUCCESS ? JNI_TRUE : JNI_FALSE;
#else
    (void)env;
    return JNI_FALSE;
#endif
}

extern "C"
JNIEXPORT void JNICALL
Java_com_multilivestudiopro_app_core_usb_UvcStreamBridge_nativeStopPreview(
    JNIEnv*, jobject, jlong handle
) {
    if (handle == 0) return;
#ifdef HAVE_LIBUVC
    auto* session = reinterpret_cast<UvcSession*>(handle);
    if (session->devh) uvc_stop_streaming(session->devh);
    if (session->window) {
        ANativeWindow_release(session->window);
        session->window = nullptr;
    }
#endif
}

extern "C"
JNIEXPORT void JNICALL
Java_com_multilivestudiopro_app_core_usb_UvcStreamBridge_nativeCloseUvc(
    JNIEnv*, jobject, jlong handle
) {
    if (handle == 0) return;
    auto* session = reinterpret_cast<UvcSession*>(handle);
#ifdef HAVE_LIBUVC
    if (session->devh) uvc_close(session->devh);
    if (session->ctx) uvc_exit(session->ctx);
#endif
    delete session;
}
