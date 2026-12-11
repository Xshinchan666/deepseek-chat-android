// JNI bridge between Kotlin (com.xshin.deepseekchat.LlamaBridge) and llama.cpp v1.1.1.
//
// Uses only the public C API from llama.h:
//   llama_backend_init, llama_model_load_from_file, llama_init_from_model,
//   llama_model_get_vocab, llama_model_chat_template, llama_chat_apply_template,
//   llama_tokenize, llama_token_to_piece, llama_vocab_is_eog,
//   llama_batch_ext_* + llama_process(LLAMA_PROCESS_TYPE_DECODE),
//   llama_sampler_chain_* and llama_memory_clear.
//
// The model is loaded with mmap and CPU only (n_gpu_layers = 0), so the app
// works on any arm64 Android phone with enough RAM. No GPU offload is used.

#include <jni.h>

#include <android/log.h>
#include <atomic>
#include <string>
#include <utility>
#include <vector>

#include "llama.h"

#define LOG_TAG "DeepSeekChat"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

namespace {

llama_model * g_model = nullptr;
llama_context * g_ctx = nullptr;
const llama_vocab * g_vocab = nullptr;
std::atomic<bool> g_stop{false};
bool g_backend_init = false;

std::string jstringToStdString(JNIEnv * env, jstring value) {
    if (value == nullptr) {
        return std::string();
    }
    const char * chars = env->GetStringUTFChars(value, nullptr);
    std::string result(chars == nullptr ? "" : chars);
    if (chars != nullptr) {
        env->ReleaseStringUTFChars(value, chars);
    }
    return result;
}

void callOnToken(JNIEnv * env, jobject callback, jmethodID method, const std::string & piece) {
    jstring text = env->NewStringUTF(piece.c_str());
    env->CallVoidMethod(callback, method, text);
    env->DeleteLocalRef(text);
}

void callOnError(JNIEnv * env, jobject callback, jmethodID method, const std::string & message) {
    jstring text = env->NewStringUTF(message.c_str());
    env->CallVoidMethod(callback, method, text);
    env->DeleteLocalRef(text);
}

void unloadModelLocked() {
    if (g_ctx != nullptr) {
        llama_free(g_ctx);
        g_ctx = nullptr;
    }
    if (g_model != nullptr) {
        llama_model_free(g_model);
        g_model = nullptr;
    }
    g_vocab = nullptr;
}

// Fallback prompt builder used only when the model has no chat template.
// Qwen chat format: <|im_start|>role\ncontent<|im_end|>\n ... <|im_start|>assistant\n
std::string buildFallbackPrompt(const std::vector<std::pair<std::string, std::string>> & messages) {
    std::string prompt;
    for (const auto & msg : messages) {
        prompt += "<|im_start|>";
        prompt += msg.first;
        prompt += "\n";
        prompt += msg.second;
        prompt += "<|im_end|>\n";
    }
    prompt += "<|im_start|>assistant\n";
    return prompt;
}

} // namespace

extern "C" {

JNIEXPORT void JNICALL
Java_com_xshin_deepseekchat_LlamaBridge_nativeInit(JNIEnv * /* env */, jobject /* thiz */) {
    if (!g_backend_init) {
        llama_backend_init();
        g_backend_init = true;
    }
}

JNIEXPORT jboolean JNICALL
Java_com_xshin_deepseekchat_LlamaBridge_nativeLoadModel(
        JNIEnv * env, jobject /* thiz */, jstring jPath, jint nCtx, jint nThreads) {
    if (!g_backend_init) {
        llama_backend_init();
        g_backend_init = true;
    }
    unloadModelLocked();

    std::string path = jstringToStdString(env, jPath);
    if (path.empty()) {
        LOGE("loadModel: empty path");
        return JNI_FALSE;
    }

    llama_model_params mparams = llama_model_default_params();
    mparams.n_gpu_layers = 0; // CPU only, no GPU offload on Android in this build
    mparams.load_mode = LLAMA_LOAD_MODE_MMAP; // stream weights from disk, do not copy all to RAM
    g_model = llama_model_load_from_file(path.c_str(), mparams);
    if (g_model == nullptr) {
        LOGE("loadModel: llama_model_load_from_file failed for %s", path.c_str());
        return JNI_FALSE;
    }

    llama_context_params cparams = llama_context_default_params();
    cparams.n_ctx = (uint32_t) nCtx;
    cparams.n_batch = 512;
    cparams.n_ubatch = 512;
    cparams.n_threads = nThreads;
    cparams.n_threads_batch = nThreads;
    g_ctx = llama_init_from_model(g_model, cparams);
    if (g_ctx == nullptr) {
        LOGE("loadModel: llama_init_from_model failed");
        llama_model_free(g_model);
        g_model = nullptr;
        return JNI_FALSE;
    }

    g_vocab = llama_model_get_vocab(g_model);
    LOGI("loadModel: loaded %s (n_ctx=%d)", path.c_str(), (int) nCtx);
    return JNI_TRUE;
}

JNIEXPORT void JNICALL
Java_com_xshin_deepseekchat_LlamaBridge_nativeUnload(JNIEnv * /* env */, jobject /* thiz */) {
    unloadModelLocked();
}

JNIEXPORT jboolean JNICALL
Java_com_xshin_deepseekchat_LlamaBridge_nativeIsLoaded(JNIEnv * /* env */, jobject /* thiz */) {
    return (g_model != nullptr && g_ctx != nullptr) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jstring JNICALL
Java_com_xshin_deepseekchat_LlamaBridge_nativeModelInfo(JNIEnv * env, jobject /* thiz */) {
    if (g_model == nullptr) {
        return env->NewStringUTF("Belum ada model yang dimuat");
    }
    char desc[512];
    llama_model_desc(g_model, desc, sizeof(desc));
    uint64_t params = llama_model_n_params(g_model);
    uint64_t size = llama_model_size(g_model);
    const char * ftype = llama_ftype_name(llama_model_ftype(g_model));
    char out[1024];
    snprintf(out, sizeof(out), "%s | parameter: %llu | ukuran: %llu MB | kuantisasi: %s",
             desc,
             (unsigned long long) params,
             (unsigned long long) (size / (1024 * 1024)),
             ftype);
    return env->NewStringUTF(out);
}

JNIEXPORT void JNICALL
Java_com_xshin_deepseekchat_LlamaBridge_nativeStop(JNIEnv * /* env */, jobject /* thiz */) {
    g_stop.store(true);
}

JNIEXPORT jint JNICALL
Java_com_xshin_deepseekchat_LlamaBridge_nativeGenerate(
        JNIEnv * env, jobject /* thiz */,
        jobjectArray jRoles, jobjectArray jContents,
        jint maxTokens, jfloat temperature, jfloat topP, jint topK,
        jobject callback) {
    jclass cbClass = env->GetObjectClass(callback);
    jmethodID onToken = env->GetMethodID(cbClass, "onToken", "(Ljava/lang/String;)V");
    jmethodID onDone = env->GetMethodID(cbClass, "onDone", "()V");
    jmethodID onError = env->GetMethodID(cbClass, "onError", "(Ljava/lang/String;)V");
    if (onToken == nullptr || onDone == nullptr || onError == nullptr) {
        LOGE("generate: callback methods not found");
        return -1;
    }
    if (g_model == nullptr || g_ctx == nullptr || g_vocab == nullptr) {
        callOnError(env, callback, onError, "Model belum dimuat");
        return -1;
    }

    g_stop.store(false);

    // 1. Read the chat history from Kotlin (roles + contents).
    jsize nMsg = env->GetArrayLength(jRoles);
    std::vector<std::string> roles;
    std::vector<std::string> contents;
    roles.reserve((size_t) nMsg);
    contents.reserve((size_t) nMsg);
    for (jsize i = 0; i < nMsg; i++) {
        jstring r = (jstring) env->GetObjectArrayElement(jRoles, i);
        jstring c = (jstring) env->GetObjectArrayElement(jContents, i);
        roles.push_back(jstringToStdString(env, r));
        contents.push_back(jstringToStdString(env, c));
        env->DeleteLocalRef(r);
        env->DeleteLocalRef(c);
    }
    std::vector<llama_chat_message> messages;
    messages.reserve((size_t) nMsg);
    for (jsize i = 0; i < nMsg; i++) {
        llama_chat_message msg;
        msg.role = roles[(size_t) i].c_str();
        msg.content = contents[(size_t) i].c_str();
        messages.push_back(msg);
    }

    // 2. Format the prompt with the model's own chat template.
    std::string prompt;
    const char * tmpl = llama_model_chat_template(g_model, nullptr);
    if (tmpl != nullptr) {
        size_t totalChars = 0;
        for (const auto & c : contents) {
            totalChars += c.size();
        }
        std::vector<char> buf(totalChars * 2 + 2048);
        int32_t written = llama_chat_apply_template(
                tmpl, messages.data(), messages.size(), true,
                buf.data(), (int32_t) buf.size());
        if (written > (int32_t) buf.size()) {
            buf.resize((size_t) written + 1);
            written = llama_chat_apply_template(
                    tmpl, messages.data(), messages.size(), true,
                    buf.data(), (int32_t) buf.size());
        }
        if (written > 0) {
            prompt.assign(buf.data(), (size_t) written);
        }
    }
    if (prompt.empty()) {
        std::vector<std::pair<std::string, std::string>> fallbackMessages;
        fallbackMessages.reserve((size_t) nMsg);
        for (jsize i = 0; i < nMsg; i++) {
            fallbackMessages.emplace_back(roles[(size_t) i], contents[(size_t) i]);
        }
        prompt = buildFallbackPrompt(fallbackMessages);
    }

    // 3. Tokenize the prompt.
    std::vector<llama_token> tokens(prompt.size() + 16);
    int32_t nPrompt = llama_tokenize(
            g_vocab, prompt.c_str(), (int32_t) prompt.size(),
            tokens.data(), (int32_t) tokens.size(), true, true);
    if (nPrompt < 0) {
        tokens.resize((size_t) (-nPrompt) + 16);
        nPrompt = llama_tokenize(
                g_vocab, prompt.c_str(), (int32_t) prompt.size(),
                tokens.data(), (int32_t) tokens.size(), true, true);
    }
    if (nPrompt <= 0) {
        callOnError(env, callback, onError, "Gagal mengubah prompt menjadi token");
        return -1;
    }
    tokens.resize((size_t) nPrompt);

    uint32_t nCtx = llama_n_ctx(g_ctx);
    if ((uint32_t) nPrompt >= nCtx) {
        callOnError(env, callback, onError, "Prompt terlalu panjang untuk konteks model");
        return -1;
    }
    int32_t maxNew = maxTokens;
    if ((uint32_t) (nPrompt + maxNew) > nCtx) {
        maxNew = (int32_t) nCtx - nPrompt;
    }
    if (maxNew <= 0) {
        callOnError(env, callback, onError, "Tidak ada ruang konteks tersisa untuk jawaban");
        return -1;
    }

    // 4. Build the sampler chain: top_k -> top_p -> min_p -> temp -> dist
    //    (or greedy when temperature is 0).
    llama_sampler_chain_params sparams = llama_sampler_chain_default_params();
    llama_sampler * smpl = llama_sampler_chain_init(sparams);
    if (smpl == nullptr) {
        callOnError(env, callback, onError, "Gagal membuat sampler");
        return -1;
    }
    llama_sampler_chain_add(smpl, llama_sampler_init_top_k(topK > 0 ? topK : 40));
    llama_sampler_chain_add(smpl, llama_sampler_init_top_p(topP > 0.0f ? topP : 0.9f, 1));
    llama_sampler_chain_add(smpl, llama_sampler_init_min_p(0.05f, 1));
    if (temperature > 0.0f) {
        llama_sampler_chain_add(smpl, llama_sampler_init_temp(temperature));
        llama_sampler_chain_add(smpl, llama_sampler_init_dist(LLAMA_DEFAULT_SEED));
    } else {
        llama_sampler_chain_add(smpl, llama_sampler_init_greedy());
    }

    // 5. Decode the prompt in chunks of 512 tokens.
    llama_batch_ext * batch = llama_batch_ext_init(g_ctx);
    if (batch == nullptr) {
        llama_sampler_free(smpl);
        callOnError(env, callback, onError, "Gagal membuat batch");
        return -1;
    }
    llama_memory_clear(llama_get_memory(g_ctx), true);
    const int32_t chunkSize = 512;
    bool failed = false;
    std::string failReason;
    for (int32_t start = 0; start < nPrompt && !failed; start += chunkSize) {
        llama_batch_ext_clear(batch);
        int32_t end = start + chunkSize < nPrompt ? start + chunkSize : nPrompt;
        for (int32_t i = start; i < end; i++) {
            int32_t idx = llama_batch_ext_add_token(batch, 0, tokens[(size_t) i]);
            if (idx < 0) {
                failed = true;
                failReason = "Gagal menambahkan token ke batch";
                break;
            }
            llama_pos pos = (llama_pos) i;
            llama_batch_ext_set_pos(batch, idx, &pos);
            if (i == nPrompt - 1) {
                llama_batch_ext_set_output_logits(batch, idx, true);
            }
        }
        if (failed) {
            break;
        }
        if (g_stop.load()) {
            failed = true;
            failReason = "Dibatalkan";
            break;
        }
        int32_t rc = llama_process(g_ctx, LLAMA_PROCESS_TYPE_DECODE, batch);
        if (rc != 0) {
            failed = true;
            failReason = "Gagal memproses prompt (kode " + std::to_string(rc) + ")";
            break;
        }
    }
    if (failed) {
        llama_batch_ext_free(batch);
        llama_sampler_free(smpl);
        callOnError(env, callback, onError, failReason);
        return -1;
    }

    // 6. Generate tokens one by one, streaming each piece to Kotlin.
    int32_t nGenerated = 0;
    for (int32_t i = 0; i < maxNew; i++) {
        if (g_stop.load()) {
            break;
        }
        llama_token token = llama_sampler_sample(smpl, g_ctx, -1);
        if (llama_vocab_is_eog(g_vocab, token)) {
            break;
        }
        char piece[128];
        int32_t pieceLen = llama_token_to_piece(g_vocab, token, piece, sizeof(piece), 0, false);
        if (pieceLen > 0) {
            callOnToken(env, callback, onToken, std::string(piece, (size_t) pieceLen));
        }
        llama_batch_ext_clear(batch);
        int32_t idx = llama_batch_ext_add_token(batch, 0, token);
        if (idx < 0) {
            break;
        }
        llama_pos pos = (llama_pos) (nPrompt + i);
        llama_batch_ext_set_pos(batch, idx, &pos);
        llama_batch_ext_set_output_logits(batch, idx, true);
        int32_t rc = llama_process(g_ctx, LLAMA_PROCESS_TYPE_DECODE, batch);
        if (rc != 0) {
            break;
        }
        nGenerated++;
    }

    llama_batch_ext_free(batch);
    llama_sampler_free(smpl);
    env->CallVoidMethod(callback, onDone);
    return nGenerated;
}

} // extern "C"
