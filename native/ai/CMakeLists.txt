cmake_minimum_required(VERSION 3.22)
project(hitoiki_ai CXX C)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_POSITION_INDEPENDENT_CODE ON)
if(NOT CMAKE_BUILD_TYPE)
  set(CMAKE_BUILD_TYPE Release)
endif()

set(LLAMA_DIR "${CMAKE_CURRENT_SOURCE_DIR}/../../third_party/llama.cpp" CACHE PATH "llama.cpp のソース")
if(NOT EXISTS "${LLAMA_DIR}/CMakeLists.txt")
  message(FATAL_ERROR "llama.cpp がない。scripts/fetch_deps.sh を先に実行する: ${LLAMA_DIR}")
endif()

set(BUILD_SHARED_LIBS OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_COMMON OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_TESTS OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_TOOLS OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_EXAMPLES OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_SERVER OFF CACHE BOOL "" FORCE)
set(GGML_OPENMP OFF CACHE BOOL "" FORCE)
if(ANDROID)
  set(GGML_NATIVE OFF CACHE BOOL "" FORCE)
  set(GGML_LLAMAFILE OFF CACHE BOOL "" FORCE)
  if(ANDROID_ABI STREQUAL "arm64-v8a")
    # dotprod と i8mm は量子化モデルの速度に大きく効く。Pixel 9 は両方に対応する。
    # 対応しない古い端末では起動時に落ちる。公開するときは実行時に切り替える構成にする。
    set(GGML_CPU_ARM_ARCH "armv8.2-a+dotprod+i8mm" CACHE STRING "" FORCE)
  endif()
endif()
add_subdirectory("${LLAMA_DIR}" llama.cpp EXCLUDE_FROM_ALL)

# このディレクトリのコードにだけ警告を付ける。llama.cpp には付けない。CI では警告をエラーにする。
option(HITOIKI_WARNINGS_AS_ERRORS "警告をエラーにする" OFF)
add_library(hitoiki_warnings INTERFACE)
target_compile_options(hitoiki_warnings INTERFACE -Wall -Wextra)
if(HITOIKI_WARNINGS_AS_ERRORS)
  # 固定した版の llama.cpp は llama_decode を非推奨にしている。置き換えは別の変更で行う。
  target_compile_options(hitoiki_warnings INTERFACE -Werror -Wno-error=deprecated-declarations)
endif()

add_library(hitoiki_corrector STATIC corrector.cc)
target_include_directories(hitoiki_corrector PUBLIC "${CMAKE_CURRENT_SOURCE_DIR}")
target_link_libraries(hitoiki_corrector PUBLIC llama PRIVATE hitoiki_warnings)

if(ANDROID)
  add_library(hitoiki_ai SHARED jni.cc)
  target_link_libraries(hitoiki_ai PRIVATE hitoiki_corrector hitoiki_warnings)
  target_link_options(hitoiki_ai PRIVATE "-Wl,-z,max-page-size=16384" "-Wl,--gc-sections")
endif()

add_executable(ai_bench bench.cc)
target_link_libraries(ai_bench PRIVATE hitoiki_corrector hitoiki_warnings)

if(NOT ANDROID)
  add_executable(corrector_test corrector_test.cc)
  target_link_libraries(corrector_test PRIVATE hitoiki_corrector hitoiki_warnings)

  add_executable(corrector_cli corrector_cli.cc)
  target_link_libraries(corrector_cli PRIVATE hitoiki_corrector hitoiki_warnings)
endif()
