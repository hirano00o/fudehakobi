// 使い方: corrector_test <model.gguf> [threads]
#include <chrono>
#include <cstdio>
#include <cstdlib>
#include <thread>

#include "corrector.h"

#define CHECK(c) \
  do { if (!(c)) { std::fprintf(stderr, "%s:%d 失敗: %s\n", __FILE__, __LINE__, #c); std::exit(1); } } while (0)

int main(int argc, char** argv) {
  if (argc < 2) return 2;
  fudehakobi::CorrectorOptions options;
  options.threads = argc > 2 ? std::atoi(argv[2]) : 2;
  if (options.threads < 1) return 2;
  options.timeout = std::chrono::seconds(30);

  CHECK(fudehakobi::Corrector::Load("/nonexistent.gguf", options) == nullptr);

  auto c = fudehakobi::Corrector::Load(argv[1], options);
  CHECK(c != nullptr);
  const auto first = c->Convert("セイドガタカイ", "");
  CHECK(first.has_value());
  CHECK(*first == "精度が高い");

  // 前の入力が次の結果に影響しない。
  CHECK(c->Convert("キョウハイイテンキデス", "").has_value());
  CHECK(c->Convert("セイドガタカイ", "") == first);

  // 空・区切り文字入りの読みは受け付けない。区切り文字入りの文脈は無視する。
  CHECK(!c->Convert("", "").has_value());
  CHECK(!c->Convert("カンジ\uEE01", "").has_value());
  CHECK(c->Convert("セイドガタカイ", "\uEE00ア") == first);

  // 別スレッドから止められ、次の呼び出しは普通に動く。
  std::optional<std::string> cancelled;
  std::thread t([&] {
    cancelled = c->Convert("ジドウデヘンカンスルノデウチツヅケラレマスジドウデヘンカンスルノデウチツヅケラレマス", "");
  });
  std::this_thread::sleep_for(std::chrono::milliseconds(20));
  c->Cancel();
  t.join();
  CHECK(!cancelled.has_value());
  CHECK(c->Convert("セイドガタカイ", "") == first);

  // 時間切れでは途中の文字列を返さない。
  options.timeout = std::chrono::milliseconds(1);
  auto hurried = fudehakobi::Corrector::Load(argv[1], options);
  CHECK(!hurried->Convert("キョウハイイテンキデス", "").has_value());

  std::puts("OK");
  return 0;
}
