// 標準入力の 1 行ごとに変換し、結果を 1 行で返す。通しのテスト（NagamochiIntegrationTest）用。
// 使い方: corrector_cli <model.gguf> [threads]
// 入力は「カタカナの読み<TAB>左文脈」。変換できなければ空行を返す。
#include <chrono>
#include <cstdio>
#include <cstdlib>
#include <iostream>
#include <string>

#include "case_line.h"
#include "corrector.h"

int main(int argc, char** argv) {
  if (argc < 2) {
    std::fprintf(stderr, "usage: %s model.gguf [threads]\n", argv[0]);
    return 2;
  }
  fudehakobi::CorrectorOptions options;
  options.threads = argc > 2 ? std::atoi(argv[2]) : 2;
  if (options.threads < 1) return 2;
  // 速度は ai_bench で測る。ここでは遅い環境でも結果が出るようにする。
  options.timeout = std::chrono::seconds(30);

  auto corrector = fudehakobi::Corrector::Load(argv[1], options);
  if (corrector == nullptr) {
    std::fprintf(stderr, "モデルを読み込めない: %s\n", argv[1]);
    return 1;
  }
  for (std::string line; std::getline(std::cin, line);) {
    const auto [reading, context] = fudehakobi::ParseCaseLine(line);
    std::cout << corrector->Convert(reading, context).value_or("") << std::endl;
  }
  return 0;
}
