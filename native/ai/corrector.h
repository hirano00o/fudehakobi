// nagamochi / zenz 系の GGUF を llama.cpp で動かす、かな漢字変換の補正器。
// Android にも JNI にも依存しない。1 インスタンスを同時に複数スレッドから呼ばないこと
// （Cancel だけは別スレッドから呼べる）。
#pragma once

#include <atomic>
#include <chrono>
#include <cstdint>
#include <memory>
#include <optional>
#include <string>

struct llama_model;
struct llama_context;
struct llama_batch_ext;

namespace fudehakobi {

struct CorrectorOptions {
  int threads = 4;
  int max_tokens = 96;
  std::chrono::milliseconds timeout{250};
};

struct CorrectionStats {
  int prompt_tokens = 0;
  int output_tokens = 0;
  double prompt_ms = 0;
  double total_ms = 0;
};

class Corrector {
 public:
  // 読み込めなければ nullptr。
  static std::unique_ptr<Corrector> Load(const std::string& model_path,
                                         const CorrectorOptions& options);
  ~Corrector();
  Corrector(const Corrector&) = delete;
  Corrector& operator=(const Corrector&) = delete;

  // katakana_reading を変換する。時間切れ・取り消し・長さの上限・失敗のときは nullopt。
  // 途中までの文字列は返さない。
  std::optional<std::string> Convert(const std::string& katakana_reading,
                                     const std::string& left_context,
                                     CorrectionStats* stats = nullptr);

  // 実行中の Convert を止める。次の Convert には影響しない。
  void Cancel();

 private:
  Corrector(llama_model* model, llama_context* context, llama_batch_ext* batch,
            const CorrectorOptions& options);
  static bool AbortCallback(void* self);
  bool ShouldStop() const;
  // tokens を first_pos からの連続した位置に置いて読ませ、最後のトークンの次の予測を求める。
  bool Decode(const int32_t* tokens, int n, int first_pos);

  llama_model* model_;
  llama_context* context_;
  llama_batch_ext* batch_;
  CorrectorOptions options_;
  std::atomic<unsigned> cancel_epoch_{0};
  unsigned started_epoch_ = 0;
  std::chrono::steady_clock::time_point deadline_;
};

}  // namespace fudehakobi
