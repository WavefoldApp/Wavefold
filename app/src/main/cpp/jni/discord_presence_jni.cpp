// Wavefold-only bridge to the documented Discord Social SDK.
// Built only with an authorized, developer-provided SDK AAR. No gateway/token.
#define DISCORDPP_IMPLEMENTATION
#include <discordpp.h>
#include <jni.h>
#include <memory>
#include <string>
#include <atomic>

namespace {
constexpr uint64_t applicationId = 1586547468240425088ULL;
std::unique_ptr<discordpp::Client> client;
std::atomic<int> result{0};
std::atomic<uint64_t> generation{0};
std::string text(JNIEnv* env, jbyteArray bytes) {
    if (!bytes) return {};
    const auto size = env->GetArrayLength(bytes);
    std::string out(static_cast<size_t>(size), '\0');
    if (size > 0) env->GetByteArrayRegion(bytes, 0, size, reinterpret_cast<jbyte*>(out.data()));
    return out;
}
}

extern "C" JNIEXPORT jboolean JNICALL
Java_app_wavefold_player_data_discord_WavefoldDiscordNative_start(JNIEnv*, jobject) {
    if (client) return JNI_TRUE;
    try {
        client = std::make_unique<discordpp::Client>();
        client->SetApplicationId(applicationId);
        result = 0;
        return JNI_TRUE;
    } catch (...) {
        client.reset();
        result = -1;
        return JNI_FALSE;
    }
}

extern "C" JNIEXPORT void JNICALL
Java_app_wavefold_player_data_discord_WavefoldDiscordNative_publish(
    JNIEnv* env, jobject, jbyteArray title, jbyteArray artist, jbyteArray quality,
    jlong start, jlong end, jboolean leadDetails, jboolean projectLink) {
    if (!client) return;
    try {
        const auto request = ++generation;
        discordpp::Activity activity;
        activity.SetType(discordpp::ActivityTypes::Listening);
        activity.SetName("Wavefold");
        activity.SetDetails(text(env, title));
        activity.SetState(text(env, artist));
        activity.SetStatusDisplayType(leadDetails ? discordpp::StatusDisplayTypes::Details : discordpp::StatusDisplayTypes::State);
        if (start > 0 && end > start) {
            discordpp::ActivityTimestamps stamps;
            stamps.SetStart(static_cast<uint64_t>(start));
            stamps.SetEnd(static_cast<uint64_t>(end));
            activity.SetTimestamps(std::move(stamps));
        }
        auto qualityText = text(env, quality);
        if (!qualityText.empty()) {
            discordpp::ActivityAssets assets;
            assets.SetLargeText(std::move(qualityText));
            activity.SetAssets(std::move(assets));
        }
        if (projectLink) {
            discordpp::ActivityButton button;
            button.SetLabel("Visit Wavefold");
            button.SetUrl("https://github.com/WavefoldApp/Wavefold");
            activity.AddButton(std::move(button));
        }
        result = 0;
        client->UpdateRichPresence(std::move(activity), [request](discordpp::ClientResult status) {
            if (generation.load() == request) result = status.Successful() ? 1 : -1;
        });
    } catch (...) {
        result = -1;
    }
}

extern "C" JNIEXPORT void JNICALL
Java_app_wavefold_player_data_discord_WavefoldDiscordNative_clear(JNIEnv*, jobject) {
    ++generation;
    if (client) client->ClearRichPresence();
    result = 0;
}

extern "C" JNIEXPORT jint JNICALL
Java_app_wavefold_player_data_discord_WavefoldDiscordNative_pump(JNIEnv*, jobject) {
    if (client) discordpp::RunCallbacks();
    return result.load();
}

extern "C" JNIEXPORT void JNICALL
Java_app_wavefold_player_data_discord_WavefoldDiscordNative_stop(JNIEnv*, jobject) {
    ++generation;
    client.reset();
    result = 0;
}
