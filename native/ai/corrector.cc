#include "corrector.h"

#include <algorithm>
#include <cstring>
#include <utility>
#include <vector>

#include "llama.h"

namespace fudehakobi {
namespace {

using Clock = std::chrono::steady_clock;

// モデルが学習時に使った区切り（私用領域の文字）。
constexpr char kInput[] = "\uEE00";
constexpr char kOutput[] = "\uEE01";
constexpr char kLeftContext[] = "\uEE02";

constexpr int kContextSize = 512;

double MsSince(Clock::time_point t) {
  return std::chrono::duration<double, std::milli>(Clock::now() - t).count();
}

// 入力に区切り文字が紛れると、プロンプトの構造が壊れる。
bool HasReservedOrControl(const std::string& s) {
  for (size_t i = 0; i < s.size(); ++i) {
    const auto c = static_cast<unsigned char>(s[i]);
    if (c < 0x20) return true;
    // U+E000..U+F8FF は UTF-8 で EE 80 80 .. EF A3 BF。
    if (c == 0xEE) return true;
    if (c == 0xEF && i + 1 < s.size() &&
        static_cast<unsigned char>(s[i + 1]) <= 0xA3) {
      return true;
    }
  }
  return false;
}

}  // namespace

std::unique_ptr<Corrector> Corrector::Load(const std::string& model_path,
                                           const CorrectorOptions& options) {
  static const bool initialized = [] {
    llama_backend_init();
    return true;
  }();
  (void)initialized;

  // この系統の GGUF は、llama.cpp が知らない pre-tokenizer 名を持つことがある。
  // 文字単位の語彙なので分割規則は結果に影響しない。既知の名前に読み替える。
  llama_model_kv_override overrides[2] = {};
  overrides[0].tag = LLAMA_KV_OVERRIDE_TYPE_STR;
  std::strncpy(overrides[0].key, "tokenizer.ggml.pre",
               sizeof(overrides[0].key) - 1);
  std::strncpy(overrides[0].val_str, "gpt-2", sizeof(overrides[0].val_str) - 1);
  overrides[1].key[0] = '\0';

  llama_model_params mp = llama_model_default_params();
  mp.n_gpu_layers = 0;
  mp.kv_overrides = overrides;
  llama_model* model = llama_model_load_from_file(model_path.c_str(), mp);
  if (model == nullptr) return nullptr;

  llama_context_params cp = llama_context_default_params();
  cp.n_ctx = kContextSize;
  cp.n_batch = kContextSize;
  cp.n_ubatch = kContextSize;
  cp.n_threads = options.threads;
  cp.n_threads_batch = options.threads;
  llama_context* context = llama_init_from_model(model, cp);
  if (context == nullptr) {
    llama_model_free(model);
    return nullptr;
  }
  llama_batch_ext* batch = llama_batch_ext_init(context);
  if (batch == nullptr) {
    llama_free(context);
    llama_model_free(model);
    return nullptr;
  }
  return std::unique_ptr<Corrector>(
      new Corrector(model, context, batch, options));
}

Corrector::Corrector(llama_model* model, llama_context* context,
                     llama_batch_ext* batch, const CorrectorOptions& options)
    : model_(model), context_(context), batch_(batch), options_(options) {
  llama_set_abort_callback(context_, &Corrector::AbortCallback, this);
}

Corrector::~Corrector() {
  llama_batch_ext_free(batch_);
  llama_free(context_);
  llama_model_free(model_);
}

void Corrector::Cancel() { cancel_epoch_.fetch_add(1); }

bool Corrector::ShouldStop() const {
  return cancel_epoch_.load() != started_epoch_ || Clock::now() >= deadline_;
}

bool Corrector::AbortCallback(void* self) {
  return static_cast<const Corrector*>(self)->ShouldStop();
}

bool Corrector::Decode(const int32_t* tokens, int n, int first_pos) {
  llama_batch_ext_clear(batch_);
  for (int i = 0; i < n; ++i) {
    const int32_t index = llama_batch_ext_add_token(batch_, /*seq_id=*/0, tokens[i]);
    if (index < 0) return false;
    const llama_pos pos = first_pos + i;
    if (!llama_batch_ext_set_pos(batch_, index, &pos)) return false;
    if (i == n - 1 && !llama_batch_ext_set_output_logits(batch_, index, true)) {
      return false;
    }
  }
  return llama_process(context_, LLAMA_PROCESS_TYPE_DECODE, batch_) == 0;
}

std::optional<std::string> Corrector::Convert(
    const std::string& katakana_reading, const std::string& left_context,
    CorrectionStats* stats) {
  if (katakana_reading.empty() || HasReservedOrControl(katakana_reading)) {
    return std::nullopt;
  }
  started_epoch_ = cancel_epoch_.load();
  const auto start = Clock::now();
  deadline_ = start + options_.timeout;

  std::string prompt;
  if (!left_context.empty() && !HasReservedOrControl(left_context)) {
    prompt += kLeftContext + left_context;
  }
  prompt += kInput + katakana_reading + kOutput;

  const llama_vocab* vocab = llama_model_get_vocab(model_);
  std::vector<llama_token> tokens(prompt.size() + 8);
  const int n = llama_tokenize(vocab, prompt.data(),
                               static_cast<int32_t>(prompt.size()),
                               tokens.data(),
                               static_cast<int32_t>(tokens.size()),
                               /*add_special=*/false, /*parse_special=*/false);
  if (n <= 0 || n + options_.max_tokens > kContextSize) return std::nullopt;
  tokens.resize(n);

  // RWKV は状態の部分的な巻き戻しができないので、毎回はじめから読ませる。
  llama_memory_clear(llama_get_memory(context_), /*data=*/true);

  CorrectionStats local;
  local.prompt_tokens = n;
  const auto finish = [&](std::optional<std::string> r) {
    local.total_ms = MsSince(start);
    if (stats != nullptr) *stats = local;
    return r;
  };

  if (!Decode(tokens.data(), n, /*first_pos=*/0)) return finish(std::nullopt);
  local.prompt_ms = MsSince(start);

  const int vocab_size = llama_vocab_n_tokens(vocab);
  std::string out;
  for (int i = 0; i < options_.max_tokens; ++i) {
    if (ShouldStop()) return finish(std::nullopt);
    const float* logits = llama_get_logits_ith(context_, -1);
    if (logits == nullptr) return finish(std::nullopt);
    llama_token next = static_cast<llama_token>(
        std::max_element(logits, logits + vocab_size) - logits);
    if (llama_vocab_is_eog(vocab, next)) return finish(std::move(out));
    ++local.output_tokens;

    char piece[64];
    const int len = llama_token_to_piece(vocab, next, piece, sizeof(piece),
                                         /*lstrip=*/0, /*special=*/false);
    if (len < 0) return finish(std::nullopt);
    out.append(piece, len);
    if (!Decode(&next, 1, /*first_pos=*/n + i)) return finish(std::nullopt);
  }
  return finish(std::nullopt);
}

}  // namespace fudehakobi
