// ai_bench と corrector_cli が標準入力から読む「読み<TAB>左文脈」の 1 行。
#pragma once

#include <string>
#include <utility>

namespace fudehakobi {

// タブがなければ、左文脈は空。
inline std::pair<std::string, std::string> ParseCaseLine(const std::string& line) {
  const size_t tab = line.find('\t');
  return {line.substr(0, tab),
          tab == std::string::npos ? "" : line.substr(tab + 1)};
}

}  // namespace fudehakobi
