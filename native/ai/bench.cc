// 端末での速度を測る。使い方: ai_bench <model.gguf> [threads] [繰り返し]
// 標準入力に「読み<TAB>左文脈」を 1 行ずつ渡すと、それを使う。
// 変換できなかった回が 1 つでもあれば、終了コード 1 を返す。
#include <algorithm>
#include <chrono>
#include <cstdio>
#include <cstdlib>
#include <iostream>
#include <string>
#include <utility>
#include <vector>

#include <unistd.h>

#include "corrector.h"

int main(int argc, char** argv) {
  if (argc < 2) {
    std::fprintf(stderr, "usage: %s model.gguf [threads] [repeat]\n", argv[0]);
    return 2;
  }
  hitoiki::CorrectorOptions options;
  options.threads = argc > 2 ? std::atoi(argv[2]) : 4;
  options.timeout = std::chrono::milliseconds(10000);
  const int repeat = argc > 3 ? std::atoi(argv[3]) : 10;

  std::vector<std::pair<std::string, std::string>> cases;
  if (!isatty(STDIN_FILENO)) {
    for (std::string line; std::getline(std::cin, line);) {
      if (line.empty()) continue;
      const size_t tab = line.find('\t');
      cases.emplace_back(line.substr(0, tab),
                         tab == std::string::npos ? "" : line.substr(tab + 1));
    }
  }
  if (cases.empty()) {
    cases = {{"セイドガタカイ", ""},
             {"ニノリマス", "駅前からバス"},
             {"ニノリマス", "この記事は来月の雑誌"},
             {"キョウハイイテンキデス", ""},
             {"ジドウデヘンカンスルノデウチツヅケラレマス", "キーボードから手を離さずに、"}};
  }

  const auto t0 = std::chrono::steady_clock::now();
  auto corrector = hitoiki::Corrector::Load(argv[1], options);
  if (corrector == nullptr) {
    std::fprintf(stderr, "モデルを読み込めない: %s\n", argv[1]);
    return 1;
  }
  const double load_ms = std::chrono::duration<double, std::milli>(
                             std::chrono::steady_clock::now() - t0).count();
  std::printf("load %.0f ms, threads %d\n", load_ms, options.threads);

  corrector->Convert("アタタメ", "");  // 1 回目は遅いので数えない。
  std::vector<double> all;
  bool failed = false;
  for (const auto& [reading, context] : cases) {
    std::vector<double> times;
    std::string text = "(失敗)";
    hitoiki::CorrectionStats s;
    for (int i = 0; i < repeat; ++i) {
      const auto r = corrector->Convert(reading, context, &s);
      if (r.has_value()) {
        text = *r;
      } else {
        failed = true;
      }
      times.push_back(s.total_ms);
      all.push_back(s.total_ms);
    }
    std::sort(times.begin(), times.end());
    std::printf("p50 %6.1f ms  入力 %3d 出力 %3d  [%s] %s -> %s\n",
                times[times.size() / 2], s.prompt_tokens, s.output_tokens,
                context.c_str(), reading.c_str(), text.c_str());
  }
  std::sort(all.begin(), all.end());
  std::printf("全体 p50 %.1f ms / p95 %.1f ms\n", all[all.size() / 2],
              all[static_cast<size_t>(static_cast<double>(all.size() - 1) * 0.95)]);
  // 1 回でも変換できなかったら失敗にする。時間切れに気づけるようにするため。
  return failed ? 1 : 0;
}
