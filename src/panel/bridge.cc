#include "panel/bridge.h"

#include "core/objects.h"
#include "engine/actor.h"
#include "panel/host.h"
#include "panel/script_access.h"

#include <SDL3/SDL.h>

#include <algorithm>
#include <cstdio>
#include <cstdlib>
#include <fstream>
#include <map>
#include <vector>

#ifdef __ANDROID__
#include <android/log.h>
#include <jni.h>
#endif

namespace panel {
    namespace {
        double seconds()
        {
            return static_cast<double>(SDL_GetTicks()) / 1000.0;
        }

        std::map<std::string, std::string>& lastSections()
        {
            static std::map<std::string, std::string> sections;
            return sections;
        }

        std::string& saveFolder()
        {
            static std::string folder;
            return folder;
        }

#ifdef __ANDROID__
        jclass bridgeClass = nullptr;
        jmethodID sectionMethod = nullptr;
        jmethodID textureMethod = nullptr;
        jmethodID fontMethod = nullptr;

        jbyteArray byteArray(JNIEnv* env, std::string_view bytes)
        {
            jsize size = static_cast<jsize>(bytes.size());
            jbyteArray array = env->NewByteArray(size);
            if (array) {
                env->SetByteArrayRegion(array, 0, size, static_cast<const jbyte*>(static_cast<const void*>(bytes.data())));
            }
            return array;
        }

        void sendToJava(std::string_view section, const std::string& json)
        {
            JNIEnv* env = static_cast<JNIEnv*>(SDL_GetAndroidJNIEnv());
            if (!env || !bridgeClass) {
                return;
            }
            // Bytes, because NewStringUTF wants modified UTF-8.
            jstring name = env->NewStringUTF(std::string(section).c_str());
            jbyteArray payload = byteArray(env, json);
            if (name && payload) {
                env->CallStaticVoidMethod(bridgeClass, sectionMethod, name, payload);
            }
            if (env->ExceptionCheck()) {
                env->ExceptionClear();
            }
            env->DeleteLocalRef(payload);
            env->DeleteLocalRef(name);
        }

        void sendTextureToJava(const std::string& path, uint32_t width, uint32_t height, const std::vector<uint8_t>& rgba)
        {
            JNIEnv* env = static_cast<JNIEnv*>(SDL_GetAndroidJNIEnv());
            if (!env || !bridgeClass) {
                return;
            }
            jbyteArray name = byteArray(env, path);
            jbyteArray pixels = byteArray(env, { static_cast<const char*>(static_cast<const void*>(rgba.data())), rgba.size() });
            if (name && pixels) {
                env->CallStaticVoidMethod(bridgeClass, textureMethod, name, static_cast<jint>(width), static_cast<jint>(height), pixels);
            }
            if (env->ExceptionCheck()) {
                env->ExceptionClear();
            }
            env->DeleteLocalRef(pixels);
            env->DeleteLocalRef(name);
        }

        void sendFontToJava(const std::string& path, const std::vector<uint8_t>& file)
        {
            JNIEnv* env = static_cast<JNIEnv*>(SDL_GetAndroidJNIEnv());
            if (!env || !bridgeClass) {
                return;
            }
            jbyteArray name = byteArray(env, path);
            jbyteArray bytes = byteArray(env, { static_cast<const char*>(static_cast<const void*>(file.data())), file.size() });
            if (name && bytes) {
                env->CallStaticVoidMethod(bridgeClass, fontMethod, name, bytes);
            }
            if (env->ExceptionCheck()) {
                env->ExceptionClear();
            }
            env->DeleteLocalRef(bytes);
            env->DeleteLocalRef(name);
        }
#endif
    }

    void connectBridge()
    {
#ifdef __ANDROID__
        JNIEnv* env = static_cast<JNIEnv*>(SDL_GetAndroidJNIEnv());
        if (!env || bridgeClass) {
            return;
        }
        jclass local = env->FindClass("com/opende/deusex/panel/PanelBridge");
        if (local) {
            sectionMethod = env->GetStaticMethodID(local, "onSection", "(Ljava/lang/String;[B)V");
            textureMethod = sectionMethod ? env->GetStaticMethodID(local, "onTexture", "([BII[B)V") : nullptr;
            fontMethod = textureMethod ? env->GetStaticMethodID(local, "onFont", "([B[B)V") : nullptr;
            if (fontMethod) {
                bridgeClass = static_cast<jclass>(env->NewGlobalRef(local));
            }
            env->DeleteLocalRef(local);
        }
        if (env->ExceptionCheck()) {
            env->ExceptionClear();
        }
        if (!bridgeClass) {
            SDL_LogError(SDL_LOG_CATEGORY_APPLICATION, "OpenDE_Panel: PanelBridge not found, the second screen stays empty");
            return;
        }
        host().setSink(sendToJava);
        host().setTextureSink(sendTextureToJava);
        host().setFontSink(sendFontToJava);
#endif
    }

    bool debugGive(dx::UObject* player, const std::string& className)
    {
        dx::UClass* itemClass = dx::objects::findClass(className);
        if (!script::alive(player) || !itemClass) {
            return false;
        }
        dx::vm::Call spawn(player, "Spawn");
        spawn.obj(itemClass).skip().skip().v(dx::actor::Location(player));
        dx::UObject* item = script::alive(script::result<dx::UObject*>(spawn));
        if (!item) {
            return false;
        }
        *const_cast<dx::UObject**>(script::find<dx::UObject*>(player, "FrobTarget")) = item;
        dx::vm::Call pickup(player, "HandleItemPickup");
        pickup.obj(item).b(false);
        return script::result<uint32_t>(pickup) != 0;
    }

    void debugCommand(dx::UObject* player, const std::string& line)
    {
        std::string verb = line.substr(0, line.find(' '));
        if (verb == "show") {
#ifndef __ANDROID__
            host().setSink([](std::string_view section, const std::string& json) {
                lastSections()[std::string(section)] = json;
                if (!saveFolder().empty()) {
                    std::ofstream(saveFolder() + "/" + std::string(section) + ".txt", std::ios::binary) << json;
                }
            });
            host().setTextureSink([](const std::string& path, uint32_t width, uint32_t height, const std::vector<uint8_t>& rgba) {
                std::printf("panel texture %s %ux%u %zu bytes\n", path.c_str(), width, height, rgba.size());
                if (!saveFolder().empty()) {
                    std::string name = saveFolder() + "/" + path + "." + std::to_string(width) + "x" + std::to_string(height) + ".rgba";
                    std::ofstream(name, std::ios::binary).write(static_cast<const char*>(static_cast<const void*>(rgba.data())), static_cast<std::streamsize>(rgba.size()));
                }
            });
            host().setFontSink([](const std::string& path, const std::vector<uint8_t>& file) {
                std::printf("panel font %s %zu bytes\n", path.c_str(), file.size());
                if (!saveFolder().empty()) {
                    std::ofstream(saveFolder() + "/" + path + ".ttf", std::ios::binary).write(static_cast<const char*>(static_cast<const void*>(file.data())), static_cast<std::streamsize>(file.size()));
                }
            });
#endif
            host().showTab(static_cast<Tab>(std::atoi(line.substr(verb.size()).c_str())));
        } else if (verb == "give") {
            std::string className = line.substr(std::min(line.size(), verb.size() + 1));
            std::printf("panel give %s: %s\n", className.c_str(), debugGive(player, className) ? "ok" : "failed");
        } else if (verb == "open") {
            // Puts a keypad or a computer in the level and uses it.
            dx::UClass* thing = dx::objects::findClass(line.substr(std::min(line.size(), verb.size() + 1)));
            if (thing && script::alive(player)) {
                dx::vm::Call spawn(player, "Spawn");
                spawn.obj(thing).skip().skip().v(dx::actor::Location(player));
                if (dx::UObject* made = script::alive(script::result<dx::UObject*>(spawn))) {
                    dx::vm::Call(made, "Frob").obj(player).obj(nullptr).run();
                }
            }
        } else if (verb == "save") {
            saveFolder() = line.substr(std::min(line.size(), verb.size() + 1));
        } else if (verb == "hide") {
            host().showTab(Tab::Hidden);
        } else if (verb == "hidehud") {
            host().hideHud(static_cast<uint32_t>(std::atoi(line.substr(verb.size()).c_str())));
        } else if (verb == "movemenus") {
            host().moveMenus(static_cast<uint32_t>(std::atoi(line.substr(verb.size()).c_str())));
        } else if (verb == "cost") {
            Host::Cost cost = host().takeCost();
            double average = cost.frames > 0 ? cost.totalMs / cost.frames : 0;
            char text[128] = {};
            std::snprintf(text, sizeof text, "OpenDE_Panel: cost frames=%d average=%.3f ms worst=%.3f ms", cost.frames, average, cost.worstMs);
            std::printf("%s\n", text);
#ifdef __ANDROID__
            __android_log_write(ANDROID_LOG_INFO, "OpenDE_Panel", text);
#endif
        } else if (verb == "dump") {
            for (const auto& [section, json] : lastSections()) {
                std::printf("panel %s %s\n", section.c_str(), json.c_str());
            }
            std::fflush(stdout);
        } else {
            host().send(std::to_string(host().epoch()) + " " + line, seconds());
        }
    }
}

#ifdef __ANDROID__
extern "C" JNIEXPORT void JNICALL
Java_com_opende_deusex_panel_PanelBridge_nativeShowTab(JNIEnv*, jclass, jint tab)
{
    panel::host().showTab(static_cast<panel::Tab>(tab));
}

extern "C" JNIEXPORT void JNICALL
Java_com_opende_deusex_panel_PanelBridge_nativeHideHud(JNIEnv*, jclass, jint parts)
{
    panel::host().hideHud(static_cast<uint32_t>(parts));
}

extern "C" JNIEXPORT void JNICALL
Java_com_opende_deusex_panel_PanelBridge_nativeMoveMenus(JNIEnv*, jclass, jint menus)
{
    panel::host().moveMenus(static_cast<uint32_t>(menus));
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_opende_deusex_panel_PanelBridge_nativeCommand(JNIEnv* env, jclass, jbyteArray line)
{
    jsize size = line ? env->GetArrayLength(line) : 0;
    std::string text(static_cast<size_t>(size), '\0');
    if (size > 0) {
        env->GetByteArrayRegion(line, 0, size, static_cast<jbyte*>(static_cast<void*>(text.data())));
    }
    return panel::host().send(text, panel::seconds()) ? JNI_TRUE : JNI_FALSE;
}
#endif
