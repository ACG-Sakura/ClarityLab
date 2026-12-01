#include <jni.h>
#include <algorithm>
#include <atomic>
#include <climits>
#include <cstdint>
#include <cstdlib>
#include <mutex>
#include <new>

#include "net.h"
#include "gpu.h"

namespace {
struct NativeSession {
    ncnn::Net net;
};

std::once_flag g_gpu_once;
int g_gpu_init_result = -1;
std::atomic<bool> g_gpu_init_attempted{false};

int ensure_gpu_instance() {
    std::call_once(g_gpu_once, []() {
        g_gpu_init_result = ncnn::create_gpu_instance();
        g_gpu_init_attempted.store(true);
    });
    return g_gpu_init_result;
}

NativeSession* session_from_handle(jlong handle) {
    return reinterpret_cast<NativeSession*>(static_cast<intptr_t>(handle));
}

} // namespace

extern "C" JNIEXPORT jint JNICALL
Java_com_claritylab_app_engine_NcnnNative_nativeGetGpuCount(JNIEnv*, jobject) {
#if NCNN_VULKAN
    if (ensure_gpu_instance() != 0) return -1;
    return ncnn::get_gpu_count();
#else
    return 0;
#endif
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_claritylab_app_engine_NcnnNative_nativeGetGpuName(JNIEnv* env, jobject, jint gpu_id) {
#if NCNN_VULKAN
    if (ensure_gpu_instance() != 0 || gpu_id < 0 || gpu_id >= ncnn::get_gpu_count()) {
        return nullptr;
    }
    const char* name = ncnn::get_gpu_info(gpu_id).device_name();
    if (name == nullptr || name[0] == '\0') return nullptr;
    return env->NewStringUTF(name);
#else
    (void)env;
    (void)gpu_id;
    return nullptr;
#endif
}

extern "C" JNIEXPORT jint JNICALL
Java_com_claritylab_app_engine_NcnnNative_nativeGetGpuType(JNIEnv*, jobject, jint gpu_id) {
#if NCNN_VULKAN
    if (ensure_gpu_instance() != 0 || gpu_id < 0 || gpu_id >= ncnn::get_gpu_count()) {
        return -1;
    }
    return ncnn::get_gpu_info(gpu_id).type();
#else
    (void)gpu_id;
    return -1;
#endif
}

extern "C" JNIEXPORT jlong JNICALL
Java_com_claritylab_app_engine_NcnnNative_nativeCreateSession(
        JNIEnv*, jobject, jboolean use_vulkan, jint gpu_id, jint cpu_threads) {
    auto* session = new (std::nothrow) NativeSession();
    if (session == nullptr) return 0;

    session->net.opt.num_threads = std::max(1, std::min(cpu_threads, 4));
    session->net.opt.use_fp16_packed = false;
    session->net.opt.use_fp16_storage = false;
    session->net.opt.use_fp16_arithmetic = false;
    session->net.opt.use_int8_storage = false;
    session->net.opt.use_int8_arithmetic = false;

#if NCNN_VULKAN
    if (use_vulkan == JNI_TRUE) {
        if (ensure_gpu_instance() != 0 || gpu_id < 0 || gpu_id >= ncnn::get_gpu_count()) {
            delete session;
            return 0;
        }
        session->net.opt.use_vulkan_compute = true;
        session->net.set_vulkan_device(gpu_id);
    } else {
        session->net.opt.use_vulkan_compute = false;
    }
#else
    if (use_vulkan == JNI_TRUE) {
        delete session;
        return 0;
    }
    session->net.opt.use_vulkan_compute = false;
#endif

    return static_cast<jlong>(reinterpret_cast<intptr_t>(session));
}

extern "C" JNIEXPORT jint JNICALL
Java_com_claritylab_app_engine_NcnnNative_nativeLoadModel(
        JNIEnv* env, jobject, jlong handle, jstring param_path, jstring model_path) {
    NativeSession* session = session_from_handle(handle);
    if (session == nullptr) return -100;
    if (param_path == nullptr || model_path == nullptr) return -101;

    // NCNN's Android package is compiled with exceptions disabled. Keep this
    // JNI boundary exception-free and use NCNN's explicit status return codes.
    const char* param = env->GetStringUTFChars(param_path, nullptr);
    if (param == nullptr || env->ExceptionCheck()) return -101;

    const char* model = env->GetStringUTFChars(model_path, nullptr);
    if (model == nullptr || env->ExceptionCheck()) {
        env->ReleaseStringUTFChars(param_path, param);
        return -101;
    }

    const int param_result = session->net.load_param(param);
    const int model_result = param_result == 0 ? session->net.load_model(model) : param_result;

    env->ReleaseStringUTFChars(model_path, model);
    env->ReleaseStringUTFChars(param_path, param);

    return model_result;
}

extern "C" JNIEXPORT jbyteArray JNICALL
Java_com_claritylab_app_engine_NcnnNative_nativeProcessTile(
        JNIEnv* env, jobject, jlong handle, jbyteArray rgb_pixels, jint width, jint height) {
    NativeSession* session = session_from_handle(handle);
    if (session == nullptr || rgb_pixels == nullptr || width <= 0 || height <= 0) return nullptr;

    if (width > INT_MAX / 4 || height > INT_MAX / 4) return nullptr;
    const int64_t pixel_count = static_cast<int64_t>(width) * static_cast<int64_t>(height);
    const int64_t input_bytes = pixel_count * 3;
    if (input_bytes <= 0 || input_bytes > INT_MAX ||
        env->GetArrayLength(rgb_pixels) != static_cast<jsize>(input_bytes)) {
        return nullptr;
    }

    auto* rgb = static_cast<uint8_t*>(std::malloc(static_cast<size_t>(input_bytes)));
    if (rgb == nullptr) return nullptr;
    env->GetByteArrayRegion(
        rgb_pixels, 0, static_cast<jsize>(input_bytes), reinterpret_cast<jbyte*>(rgb));
    if (env->ExceptionCheck()) {
        std::free(rgb);
        return nullptr;
    }

    ncnn::Mat input(width, height, 3);
    if (input.empty()) {
        std::free(rgb);
        return nullptr;
    }

    ncnn::Mat channel_r = input.channel(0);
    ncnn::Mat channel_g = input.channel(1);
    ncnn::Mat channel_b = input.channel(2);
    if (channel_r.empty() || channel_g.empty() || channel_b.empty()) {
        std::free(rgb);
        return nullptr;
    }

    float* r = reinterpret_cast<float*>(channel_r.data);
    float* g = reinterpret_cast<float*>(channel_g.data);
    float* b = reinterpret_cast<float*>(channel_b.data);

    for (int64_t i = 0; i < pixel_count; ++i) {
        const size_t source = static_cast<size_t>(i) * 3;
        r[i] = static_cast<float>(rgb[source]) / 255.f;
        g[i] = static_cast<float>(rgb[source + 1]) / 255.f;
        b[i] = static_cast<float>(rgb[source + 2]) / 255.f;
    }
    std::free(rgb);

    ncnn::Extractor extractor = session->net.create_extractor();
    if (extractor.input("data", input) != 0) return nullptr;

    ncnn::Mat output;
    if (extractor.extract("output", output) != 0 ||
        output.empty() || output.dims != 3 || output.c < 3) {
        return nullptr;
    }

    // This adapter is intentionally pinned to the x4 anime model. Reject an
    // unexpected model graph/output shape instead of silently corrupting pixels.
    if (output.w != width * 4 || output.h != height * 4) return nullptr;

    const int64_t out_pixels = static_cast<int64_t>(output.w) * static_cast<int64_t>(output.h);
    const int64_t out_bytes = out_pixels * 3;
    if (out_pixels <= 0 || out_bytes <= 0 || out_bytes > INT_MAX) return nullptr;

    ncnn::Mat output_r = output.channel(0);
    ncnn::Mat output_g = output.channel(1);
    ncnn::Mat output_b = output.channel(2);
    if (output_r.empty() || output_g.empty() || output_b.empty()) return nullptr;

    const float* out_r = reinterpret_cast<const float*>(output_r.data);
    const float* out_g = reinterpret_cast<const float*>(output_g.data);
    const float* out_b = reinterpret_cast<const float*>(output_b.data);

    auto* packed = static_cast<jbyte*>(std::malloc(static_cast<size_t>(out_bytes)));
    if (packed == nullptr) return nullptr;

    const auto to_byte = [](float value) -> uint8_t {
        const float scaled = std::max(0.f, std::min(255.f, value * 255.f + 0.5f));
        return static_cast<uint8_t>(scaled);
    };
    for (int64_t i = 0; i < out_pixels; ++i) {
        const size_t target = static_cast<size_t>(i) * 3;
        packed[target] = static_cast<jbyte>(to_byte(out_r[i]));
        packed[target + 1] = static_cast<jbyte>(to_byte(out_g[i]));
        packed[target + 2] = static_cast<jbyte>(to_byte(out_b[i]));
    }

    jbyteArray result = env->NewByteArray(static_cast<jsize>(out_bytes));
    if (result == nullptr || env->ExceptionCheck()) {
        std::free(packed);
        return nullptr;
    }
    env->SetByteArrayRegion(result, 0, static_cast<jsize>(out_bytes), packed);
    std::free(packed);
    if (env->ExceptionCheck()) return nullptr;

    return result;
}

extern "C" JNIEXPORT void JNICALL
Java_com_claritylab_app_engine_NcnnNative_nativeDestroySession(JNIEnv*, jobject, jlong handle) {
    NativeSession* session = session_from_handle(handle);
    delete session;
}

extern "C" JNIEXPORT void JNICALL JNI_OnUnload(JavaVM*, void*) {
#if NCNN_VULKAN
    if (g_gpu_init_attempted.load() && g_gpu_init_result == 0) {
        ncnn::destroy_gpu_instance();
    }
#endif
}
