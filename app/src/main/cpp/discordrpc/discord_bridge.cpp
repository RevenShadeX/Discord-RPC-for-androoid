#include <jni.h>
#include <android/log.h>

#include <cstdint>
#include <memory>
#include <mutex>
#include <optional>
#include <string>
#include <utility>

#define DISCORDPP_IMPLEMENTATION
#include "discordpp.h"

namespace {
constexpr char kTag[] = "RVNXDiscord";
constexpr jint kUpdateOperation = 1;
constexpr jint kStatusOperation = 2;

JavaVM* gVm = nullptr;
jclass gCallbackClass = nullptr;
jmethodID gCallbackMethod = nullptr;
std::mutex gMutex;
std::unique_ptr<discordpp::Client> gClient;
uint64_t gApplicationId = 0;

void logError(const char* message) {
    __android_log_write(ANDROID_LOG_ERROR, kTag, message);
}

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

void postResult(jint operation, bool success, const std::string& message) {
    __android_log_print(success ? ANDROID_LOG_INFO : ANDROID_LOG_ERROR, kTag, "operation=%d success=%s result=%s", operation, success ? "true" : "false", message.c_str());
    if (!gVm || !gCallbackClass || !gCallbackMethod) return;
    JNIEnv* env = nullptr;
    bool attached = false;
    if (gVm->GetEnv(reinterpret_cast<void**>(&env), JNI_VERSION_1_6) != JNI_OK) {
        if (gVm->AttachCurrentThread(&env, nullptr) != JNI_OK) return;
        attached = true;
    }
    jstring text = env->NewStringUTF(message.c_str());
    env->CallStaticVoidMethod(gCallbackClass, gCallbackMethod,
                              operation, success ? JNI_TRUE : JNI_FALSE, text);
    if (env->ExceptionCheck()) env->ExceptionClear();
    if (text) env->DeleteLocalRef(text);
    if (attached) gVm->DetachCurrentThread();
}
} // namespace

extern "C" JNIEXPORT jint JNICALL JNI_OnLoad(JavaVM* vm, void*) {
    gVm = vm;
    JNIEnv* env = nullptr;
    if (vm->GetEnv(reinterpret_cast<void**>(&env), JNI_VERSION_1_6) != JNI_OK) return JNI_ERR;
    jclass local = env->FindClass("cc/revenshadex/rvnxrpc/DiscordNative");
    if (!local) return JNI_ERR;
    gCallbackClass = static_cast<jclass>(env->NewGlobalRef(local));
    env->DeleteLocalRef(local);
    gCallbackMethod = env->GetStaticMethodID(gCallbackClass, "onNativeResult", "(IZLjava/lang/String;)V");
    return gCallbackMethod ? JNI_VERSION_1_6 : JNI_ERR;
}

extern "C" JNIEXPORT jboolean JNICALL
Java_cc_revenshadex_rvnxrpc_DiscordNative_nativeInitialize(JNIEnv*, jobject, jlong applicationId) {
    if (applicationId <= 0) return JNI_FALSE;
    std::lock_guard<std::mutex> lock(gMutex);
    try {
        if (gClient) {
            gClient->ClearRichPresence();
            gClient.reset();
        }
        gClient = std::make_unique<discordpp::Client>();
        if (!*gClient) {
            gClient.reset();
            return JNI_FALSE;
        }
        gApplicationId = static_cast<uint64_t>(applicationId);
        gClient->SetApplicationId(gApplicationId);
        __android_log_print(ANDROID_LOG_INFO, kTag, "Initialized Discord client app_id=%llu", static_cast<unsigned long long>(gApplicationId));
        return JNI_TRUE;
    } catch (...) {
        gClient.reset();
        gApplicationId = 0;
        logError("Discord Social SDK initialization failed.");
        return JNI_FALSE;
    }
}

extern "C" JNIEXPORT void JNICALL
Java_cc_revenshadex_rvnxrpc_DiscordNative_nativeUpdatePresence(
    JNIEnv* env, jobject, jstring name, jstring details, jstring state,
    jlong startTimestampMs, jstring largeImage, jstring largeText,
    jstring smallImage, jstring smallText, jstring detailsUrl, jstring stateUrl,
    jstring largeUrl, jstring smallUrl, jstring button1Label, jstring button1Url,
    jstring button2Label, jstring button2Url) {
    const auto activityName = toString(env, name);
    const auto activityDetails = toOptionalString(env, details);
    const auto activityState = toOptionalString(env, state);
    const auto largeImageValue = toOptionalString(env, largeImage);
    const auto largeTextValue = toOptionalString(env, largeText);
    const auto smallImageValue = toOptionalString(env, smallImage);
    const auto smallTextValue = toOptionalString(env, smallText);
    const auto detailsUrlValue = toOptionalString(env, detailsUrl);
    const auto stateUrlValue = toOptionalString(env, stateUrl);
    const auto largeUrlValue = toOptionalString(env, largeUrl);
    const auto smallUrlValue = toOptionalString(env, smallUrl);
    const auto button1LabelValue = toOptionalString(env, button1Label);
    const auto button1UrlValue = toOptionalString(env, button1Url);
    const auto button2LabelValue = toOptionalString(env, button2Label);
    const auto button2UrlValue = toOptionalString(env, button2Url);

    std::lock_guard<std::mutex> lock(gMutex);
    if (!gClient) {
        postResult(kUpdateOperation, false, "Discord RPC client is not initialized.");
        return;
    }
    const std::string largeImageKey = largeImageValue.value_or("<none>");
    const std::string smallImageKey = smallImageValue.value_or("<none>");
    __android_log_print(ANDROID_LOG_INFO, kTag, "Submitting activity app_id=%llu name=%s large_image=%s small_image=%s", static_cast<unsigned long long>(gApplicationId), activityName.c_str(), largeImageKey.c_str(), smallImageKey.c_str());
    try {
        discordpp::Activity activity;
        activity.SetType(discordpp::ActivityTypes::Playing);
        // The application ID belongs to the Client. The Activity applicationId is server-owned.
        activity.SetName(activityName);
        if (activityDetails) activity.SetDetails(*activityDetails);
        if (activityState) activity.SetState(*activityState);
        if (detailsUrlValue) activity.SetDetailsUrl(*detailsUrlValue);
        if (stateUrlValue) activity.SetStateUrl(*stateUrlValue);

        if (startTimestampMs > 0) {
            discordpp::ActivityTimestamps timestamps;
            timestamps.SetStart(static_cast<uint64_t>(startTimestampMs));
            activity.SetTimestamps(timestamps);
        }

        if (largeImageValue || largeTextValue || largeUrlValue || smallImageValue || smallTextValue || smallUrlValue) {
            discordpp::ActivityAssets assets;
            if (largeImageValue) assets.SetLargeImage(*largeImageValue);
            if (largeTextValue) assets.SetLargeText(*largeTextValue);
            if (largeUrlValue) assets.SetLargeUrl(*largeUrlValue);
            if (smallImageValue) assets.SetSmallImage(*smallImageValue);
            if (smallTextValue) assets.SetSmallText(*smallTextValue);
            if (smallUrlValue) assets.SetSmallUrl(*smallUrlValue);
            activity.SetAssets(std::move(assets));
        }

        if (button1LabelValue && button1UrlValue) {
            discordpp::ActivityButton button;
            button.SetLabel(*button1LabelValue);
            button.SetUrl(*button1UrlValue);
            activity.AddButton(button);
        }
        if (button2LabelValue && button2UrlValue) {
            discordpp::ActivityButton button;
            button.SetLabel(*button2LabelValue);
            button.SetUrl(*button2UrlValue);
            activity.AddButton(button);
        }

        const auto appIdForResult = gApplicationId;
        gClient->UpdateRichPresence(std::move(activity), [appIdForResult, largeImageKey, smallImageKey](const discordpp::ClientResult& result) {
            const std::string message = std::string(result.Successful() ? "Presence update accepted" : "Presence update rejected") + " | app_id=" + std::to_string(appIdForResult) + " | large_image=" + largeImageKey + " | small_image=" + smallImageKey + (result.Successful() ? "" : " | sdk_error=" + result.Error());
            postResult(kUpdateOperation, result.Successful(), message);
        });
    } catch (...) {
        postResult(kUpdateOperation, false, "Discord activity submission threw an exception | app_id=" + std::to_string(gApplicationId) + " | large_image=" + largeImageKey);
    }
}

extern "C" JNIEXPORT void JNICALL
Java_cc_revenshadex_rvnxrpc_DiscordNative_nativeSetOnlineStatus(
    JNIEnv*, jobject, jint status) {
    std::lock_guard<std::mutex> lock(gMutex);
    if (!gClient) {
        postResult(kStatusOperation, false, "Discord RPC client is not initialized.");
        return;
    }
    discordpp::StatusType requested;
    switch (status) {
        case 0: requested = discordpp::StatusType::Online; break;
        case 1: requested = discordpp::StatusType::Idle; break;
        case 2: requested = discordpp::StatusType::Dnd; break;
        case 3: requested = discordpp::StatusType::Invisible; break;
        default:
            postResult(kStatusOperation, false, "Unknown Discord status selection.");
            return;
    }
    try {
        gClient->SetOnlineStatus(requested, [](const discordpp::ClientResult& result) {
            postResult(kStatusOperation, result.Successful(),
                       result.Successful() ? "Discord status updated." : result.Error());
        });
    } catch (...) {
        postResult(kStatusOperation, false, "Discord status update failed.");
    }
}

extern "C" JNIEXPORT void JNICALL
Java_cc_revenshadex_rvnxrpc_DiscordNative_nativeRunCallbacks(JNIEnv*, jobject) {
    std::lock_guard<std::mutex> lock(gMutex);
    try {
        discordpp::RunCallbacks();
    } catch (...) {
        logError("Discord callback processing failed.");
    }
}

extern "C" JNIEXPORT void JNICALL
Java_cc_revenshadex_rvnxrpc_DiscordNative_nativeClearPresence(JNIEnv*, jobject) {
    std::lock_guard<std::mutex> lock(gMutex);
    if (!gClient) return;
    try {
        gClient->ClearRichPresence();
    } catch (...) {
        logError("Discord presence clear failed.");
    }
}

extern "C" JNIEXPORT void JNICALL
Java_cc_revenshadex_rvnxrpc_DiscordNative_nativeShutdown(JNIEnv*, jobject) {
    std::lock_guard<std::mutex> lock(gMutex);
    if (!gClient) return;
    try {
        gClient->ClearRichPresence();
        discordpp::RunCallbacks();
    } catch (...) {
        logError("Discord shutdown cleanup failed.");
    }
    gClient.reset();
    gApplicationId = 0;
}
