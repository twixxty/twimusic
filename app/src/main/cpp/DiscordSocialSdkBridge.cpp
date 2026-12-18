#define DISCORDPP_IMPLEMENTATION

#include <discordpp.h>

#include <android/log.h>
#include <jni.h>

#include <memory>
#include <mutex>
#include <string>

namespace {
constexpr const char *kTag = "TwiMusicDiscordSDK";
std::mutex gMutex;
std::shared_ptr<discordpp::Client> gClient;

std::string toString(JNIEnv *env, jstring value) {
    if (value == nullptr) return {};
    const char *chars = env->GetStringUTFChars(value, nullptr);
    std::string out = chars ? chars : "";
    if (chars) env->ReleaseStringUTFChars(value, chars);
    return out;
}

std::shared_ptr<discordpp::Client> getClient(uint64_t applicationId) {
    if (!gClient) {
        gClient = std::make_shared<discordpp::Client>();
        gClient->AddLogCallback(
            [](std::string message, discordpp::LoggingSeverity severity) {
                const int priority =
                    severity >= discordpp::LoggingSeverity::Error
                        ? ANDROID_LOG_ERROR
                        : ANDROID_LOG_WARN;
                __android_log_print(priority, kTag, "SDK: %s", message.c_str());
            },
            discordpp::LoggingSeverity::Warning);
        gClient->SetApplicationId(applicationId);
    }
    return gClient;
}
} // namespace

#define TWIMUSIC_DISCORD_SDK(method) \
    Java_app_vitune_android_discord_DiscordSocialSdkBridge_##method

extern "C" JNIEXPORT void JNICALL
TWIMUSIC_DISCORD_SDK(nativeInitialize)(
    JNIEnv *, jclass, jlong applicationId) {
    std::lock_guard<std::mutex> lock(gMutex);
    getClient(static_cast<uint64_t>(applicationId));
}

extern "C" JNIEXPORT void JNICALL
TWIMUSIC_DISCORD_SDK(nativeSetActivity)(
    JNIEnv *env,
    jclass,
    jlong applicationId,
    jstring name,
    jint activityType,
    jstring details,
    jstring state,
    jstring largeImage,
    jstring largeText,
    jstring smallImage,
    jstring smallText,
    jstring button1Label,
    jstring button1Url,
    jstring button2Label,
    jstring button2Url,
    jlong startMs,
    jlong endMs) {
    std::lock_guard<std::mutex> lock(gMutex);
    auto client = getClient(static_cast<uint64_t>(applicationId));

    discordpp::Activity activity;

    switch (activityType) {
        case 0:
            activity.SetType(discordpp::ActivityTypes::Playing);
            break;
        case 1:
            activity.SetType(discordpp::ActivityTypes::Streaming);
            break;
        case 3:
            activity.SetType(discordpp::ActivityTypes::Watching);
            break;
        case 5:
            activity.SetType(discordpp::ActivityTypes::Competing);
            break;
        default:
            activity.SetType(discordpp::ActivityTypes::Listening);
            break;
    }

    const std::string detailsText = toString(env, details);
    if (!detailsText.empty()) activity.SetDetails(detailsText);

    const std::string stateText = toString(env, state);
    if (!stateText.empty()) activity.SetState(stateText);

    const std::string largeImageText = toString(env, largeImage);
    const std::string largeTextText = toString(env, largeText);
    const std::string smallImageText = toString(env, smallImage);
    const std::string smallTextText = toString(env, smallText);
    if (!largeImageText.empty() || !smallImageText.empty()) {
        discordpp::ActivityAssets assets;
        if (!largeImageText.empty()) assets.SetLargeImage(largeImageText);
        if (!largeTextText.empty()) assets.SetLargeText(largeTextText);
        if (!smallImageText.empty()) assets.SetSmallImage(smallImageText);
        if (!smallTextText.empty()) assets.SetSmallText(smallTextText);
        activity.SetAssets(assets);
    }

    const std::string button1LabelText = toString(env, button1Label);
    const std::string button1UrlText = toString(env, button1Url);
    if (!button1LabelText.empty() && !button1UrlText.empty()) {
        discordpp::ActivityButton button;
        button.SetLabel(button1LabelText);
        button.SetUrl(button1UrlText);
        activity.AddButton(std::move(button));
    }

    const std::string button2LabelText = toString(env, button2Label);
    const std::string button2UrlText = toString(env, button2Url);
    if (!button2LabelText.empty() && !button2UrlText.empty()) {
        discordpp::ActivityButton button;
        button.SetLabel(button2LabelText);
        button.SetUrl(button2UrlText);
        activity.AddButton(std::move(button));
    }

    if (startMs > 0 || endMs > 0) {
        discordpp::ActivityTimestamps timestamps;
        if (startMs > 0) {
            timestamps.SetStart(static_cast<uint64_t>(startMs / 1000));
        }
        if (endMs > 0) {
            timestamps.SetEnd(static_cast<uint64_t>(endMs / 1000));
        }
        activity.SetTimestamps(timestamps);
    }

    client->UpdateRichPresence(
        std::move(activity),
        [](const discordpp::ClientResult &result) {
            if (result.Successful()) {
                __android_log_print(
                    ANDROID_LOG_INFO, kTag, "Rich Presence updated");
            } else {
                __android_log_print(
                    ANDROID_LOG_WARN, kTag,
                    "Rich Presence failed: %s", result.Error().c_str());
            }
        });
}

extern "C" JNIEXPORT void JNICALL
TWIMUSIC_DISCORD_SDK(nativeConnect)(
    JNIEnv *env, jclass, jlong applicationId, jstring token) {
    std::lock_guard<std::mutex> lock(gMutex);
    auto client = getClient(static_cast<uint64_t>(applicationId));
    const std::string t = toString(env, token);
    client->SetStatusChangedCallback(
        [](discordpp::Client::Status status, discordpp::Client::Error error, int32_t detail) {
            __android_log_print(ANDROID_LOG_ERROR, kTag, "status=%d error=%d detail=%d",
                                static_cast<int>(status), static_cast<int>(error), detail);
        });
    client->UpdateToken(
        discordpp::AuthorizationTokenType::Bearer, t,
        [client](discordpp::ClientResult result) {
            if (result.Successful()) {
                __android_log_print(ANDROID_LOG_ERROR, kTag, "token accepted, connecting");
                client->Connect();
            } else {
                __android_log_print(ANDROID_LOG_ERROR, kTag, "token rejected: %s",
                                    result.Error().c_str());
            }
        });
}

extern "C" JNIEXPORT jint JNICALL
TWIMUSIC_DISCORD_SDK(nativeStatus)(JNIEnv *, jclass) {
    std::lock_guard<std::mutex> lock(gMutex);
    return gClient ? static_cast<jint>(gClient->GetStatus()) : -1;
}

extern "C" JNIEXPORT void JNICALL
TWIMUSIC_DISCORD_SDK(nativeClearActivity)(
    JNIEnv *, jclass) {
    std::lock_guard<std::mutex> lock(gMutex);
    if (gClient) gClient->ClearRichPresence();
}

extern "C" JNIEXPORT void JNICALL
TWIMUSIC_DISCORD_SDK(nativeRunCallbacks)(
    JNIEnv *, jclass) {
    std::lock_guard<std::mutex> lock(gMutex);
    discordpp::RunCallbacks();
}
