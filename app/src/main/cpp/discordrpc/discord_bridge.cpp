#include <jni.h>
#include <android/log.h>

#include <atomic>
#include <chrono>
#include <cstdint>
#include <exception>
#include <memory>
#include <mutex>
#include <optional>
#include <string>
#include <thread>

#if __has_include(<discord_partner_sdk/discordpp.h>)
#include <discord_partner_sdk/discordpp.h>
#else
#include <discordpp.h>
#endif

namespace {
constexpr char kTag[] = "RVNXDiscord";
constexpr jint kUpdateOperation = 1;
constexpr int kCallbackIntervalMs = 250;

JavaVM* gVm = nullptr;
jclass gCallbackClass = nullptr;
jmethodID gCallbackMethod = nullptr;
std::mutex gMutex;
std::shared_ptr<discordpp::Client> gClient;
std::atomic<bool> gPumpEnabled{false};
std::thread gPumpThread;

void logError(const char* message) {
    __android_log_write(ANDROID_LOG_ERROR, kTag, message);
}

struct AttachedEnv {
    JNIEnv* env = nullptr;
    bool attached = false;

    AttachedEnv() {
        if (!gVm) return;
        if (gVm->GetEnv(reinterpret_cast<void**>(&env), JNI_VERSION_1_6) == JNI_OK) return;
        if (gVm->AttachCurrentThread(&env, nullptr) == JNI_OK) attached = true;
        else env = nullptr;
    }

    ~AttachedEnv() {
        if (attached && gVm) gVm->DetachCurrentThread();
    }
};

std::string toString(JNIEnv* env, jstring value) {
    if (!value) return {};
    const char* chars = env->GetStringUTFChars(value, nullptr);
    if (!chars) return {};
    std::string result(chars);
    env->ReleaseStringUTFChars(value, chars);
    return result;
}

std::optional<std::string> toOptionalString(JNIEnv* env, jstring value) {
    auto result = toString(env, value);
    if (result.empty()) return std::nullopt;
    return result;
}

void postResult(bool success, const std::string& message) {
    AttachedEnv attached;
    if (!attached.env || !gCallbackClass || !gCallbackMethod) return;

    jstring text = attached.env->NewStringUTF(message.c_str());
    attached.env->CallStaticVoidMethod(
        gCallbackClass, gCallbackMethod, kUpdateOperation,
        success ? JNI_TRUE : JNI_FALSE, text
    );
    if (attached.env->ExceptionCheck()) attached.env->ExceptionClear();
    if (text) attached.env->DeleteLocalRef(text);
}

void callbackPump() {
    while (gPumpEnabled.load(std::memory_order_acquire)) {
        discordpp::RunCallbacks();
        std::this_thread::sleep_for(std::chrono::milliseconds(kCallbackIntervalMs));
    }
}

void stopPump() {
    gPumpEnabled.store(false, std::memory_order_release);
    if (gPumpThread.joinable()) gPumpThread.join();
}
} // namespace

extern "C" JNIEXPORT jint JNICALL JNI_OnLoad(JavaVM* vm, void*) {
    gVm = vm;
    JNIEnv* env = nullptr;
    if (vm->GetEnv(reinterpret_cast<void**>(&env), JNI_VERSION_1_6) != JNI_OK) {
        return JNI_ERR;
    }

    jclass local = env->FindClass("cc/revenshadex/rvnxrpc/DiscordNative");
    if (!local) return JNI_ERR;

    gCallbackClass = static_cast<jclass>(env->NewGlobalRef(local));
    env->DeleteLocalRef(local);
    gCallbackMethod = env->GetStaticMethodID(
        gCallbackClass, "onNativeResult", "(IZLjava/lang/String;)V"
    );
    return gCallbackMethod ? JNI_VERSION_1_6 : JNI_ERR;
}

extern "C" JNIEXPORT jboolean JNICALL
Java_cc_revenshadex_rvnxrpc_DiscordNative_nativeInitialize(
    JNIEnv*, jobject, jlong applicationId
) {
    if (applicationId <= 0) return JNI_FALSE;

    std::lock_guard<std::mutex> lock(gMutex);
    if (gClient) return JNI_TRUE;

    try {
        gClient = std::make_shared<discordpp::Client>();
        gClient->SetApplicationId(static_cast<uint64_t>(applicationId));
        gPumpEnabled.store(true, std::memory_order_release);
        gPumpThread = std::thread(callbackPump);
        return JNI_TRUE;
    } catch (const std::exception& error) {
        logError(error.what());
        gPumpEnabled.store(false, std::memory_order_release);
        gClient.reset();
        return JNI_FALSE;
    }
}

extern "C" JNIEXPORT void JNICALL
Java_cc_revenshadex_rvnxrpc_DiscordNative_nativeUpdatePresence(
    JNIEnv* env, jobject, jstring name, jstring details, jstring state,
    jlong startTimestampMs, jstring largeImage, jstring largeText,
    jstring smallImage, jstring smallText
) {
    const std::string activityName = toString(env, name);
    const auto activityDetails = toOptionalString(env, details);
    const auto activityState = toOptionalString(env, state);
    const auto largeImageValue = toOptionalString(env, largeImage);
    const auto largeTextValue = toOptionalString(env, largeText);
    const auto smallImageValue = toOptionalString(env, smallImage);
    const auto smallTextValue = toOptionalString(env, smallText);

    bool sent = false;
    {
        std::lock_guard<std::mutex> lock(gMutex);
        if (gClient) {
            try {
                discordpp::Activity activity;
                activity.SetType(discordpp::ActivityTypes::Playing);
                activity.SetName(activityName);
                activity.SetDetails(activityDetails);
                activity.SetState(activityState);

                if (startTimestampMs > 0) {
                    discordpp::ActivityTimestamps timestamps;
                    timestamps.SetStart(static_cast<uint64_t>(startTimestampMs));
                    activity.SetTimestamps(timestamps);
                }

                if (largeImageValue || largeTextValue || smallImageValue || smallTextValue) {
                    discordpp::ActivityAssets assets;
                    if (largeImageValue) assets.SetLargeImage(largeImageValue);
                    if (largeTextValue) assets.SetLargeText(largeTextValue);
                    if (smallImageValue) assets.SetSmallImage(smallImageValue);
                    if (smallTextValue) assets.SetSmallText(smallTextValue);
                    activity.SetAssets(assets);
                }

                gClient->UpdateRichPresence(activity, [](discordpp::ClientResult result) {
                    postResult(result.Successful(), result.ToString());
                });
                sent = true;
            } catch (const std::exception& error) {
                logError(error.what());
            }
        }
    }

    if (!sent) postResult(false, "Discord RPC client is not initialized.");
}

extern "C" JNIEXPORT void JNICALL
Java_cc_revenshadex_rvnxrpc_DiscordNative_nativeClearPresence(JNIEnv*, jobject) {
    std::lock_guard<std::mutex> lock(gMutex);
    if (!gClient) return;
    try {
        gClient->ClearRichPresence();
    } catch (const std::exception& error) {
        logError(error.what());
    }
}

extern "C" JNIEXPORT void JNICALL
Java_cc_revenshadex_rvnxrpc_DiscordNative_nativeShutdown(JNIEnv*, jobject) {
    std::lock_guard<std::mutex> lock(gMutex);
    if (!gClient) return;

    stopPump();
    try {
        gClient->ClearRichPresence();
        for (int i = 0; i < 5; ++i) {
            discordpp::RunCallbacks();
            std::this_thread::sleep_for(std::chrono::milliseconds(50));
        }
    } catch (const std::exception& error) {
        logError(error.what());
    }
    gClient.reset();
}
