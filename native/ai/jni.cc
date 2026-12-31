// dev.hirano00o.fudehakobi.ai.NativeCorrector の実装。
// Java の文字列は UTF-16 と「修正 UTF-8」で扱われるため、変換は Kotlin 側に任せ、
// ここでは標準の UTF-8 のバイト列だけを受け渡す。
#include <jni.h>

#include <chrono>
#include <string>

#include "corrector.h"

namespace {

std::string ToString(JNIEnv* env, jbyteArray a) {
  const jsize n = env->GetArrayLength(a);
  std::string s(static_cast<size_t>(n), '\0');
  if (n > 0) env->GetByteArrayRegion(a, 0, n, reinterpret_cast<jbyte*>(s.data()));
  return s;
}

fudehakobi::Corrector* From(jlong handle) {
  return reinterpret_cast<fudehakobi::Corrector*>(handle);
}

}  // namespace

extern "C" {

JNIEXPORT jlong JNICALL
Java_dev_hirano00o_fudehakobi_ai_NativeCorrector_nativeLoad(
    JNIEnv* env, jclass, jbyteArray path, jint threads, jint timeout_ms) {
  fudehakobi::CorrectorOptions options;
  options.threads = threads;
  options.timeout = std::chrono::milliseconds(timeout_ms);
  return reinterpret_cast<jlong>(
      fudehakobi::Corrector::Load(ToString(env, path), options).release());
}

JNIEXPORT jbyteArray JNICALL
Java_dev_hirano00o_fudehakobi_ai_NativeCorrector_nativeConvert(
    JNIEnv* env, jclass, jlong handle, jbyteArray reading, jbyteArray context) {
  const auto r = From(handle)->Convert(ToString(env, reading), ToString(env, context));
  if (!r.has_value()) return nullptr;
  const auto n = static_cast<jsize>(r->size());
  jbyteArray out = env->NewByteArray(n);
  if (out != nullptr) {
    env->SetByteArrayRegion(out, 0, n, reinterpret_cast<const jbyte*>(r->data()));
  }
  return out;
}

JNIEXPORT void JNICALL
Java_dev_hirano00o_fudehakobi_ai_NativeCorrector_nativeCancel(JNIEnv*, jclass, jlong handle) {
  From(handle)->Cancel();
}

JNIEXPORT void JNICALL
Java_dev_hirano00o_fudehakobi_ai_NativeCorrector_nativeFree(JNIEnv*, jclass, jlong handle) {
  delete From(handle);
}

}  // extern "C"
