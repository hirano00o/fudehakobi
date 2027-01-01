cmake_minimum_required(VERSION 3.22)
project(fudehakobi_ai CXX C)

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
    # どの命令を使うかはコンパイルのときに決まるので、対応しない端末でこのライブラリを動かすと落ちる。
    # アプリは、読み込む前に CPU を調べ、対応しなければ読み込まない（app の ai/CpuFeatures.kt）。
    # ここの指定を変えたら、CpuFeatures.REQUIRED も合わせる。
    set(GGML_CPU_ARM_ARCH "armv8.2-a+dotprod+i8mm" CACHE STRING "" FORCE)
  endif()
endif()
add_subdirectory("${LLAMA_DIR}" llama.cpp EXCLUDE_FROM_ALL)

# このディレクトリのコードにだけ警告を付ける。llama.cpp には付けない。CI では警告をエラーにする。
option(FUDEHAKOBI_WARNINGS_AS_ERRORS "警告をエラーにする" OFF)
add_library(fudehakobi_warnings INTERFACE)
target_compile_options(fudehakobi_warnings INTERFACE -Wall -Wextra)
if(FUDEHAKOBI_WARNINGS_AS_ERRORS)
  target_compile_options(fudehakobi_warnings INTERFACE -Werror)
endif()

add_library(fudehakobi_corrector STATIC corrector.cc)
target_include_directories(fudehakobi_corrector PUBLIC "${CMAKE_CURRENT_SOURCE_DIR}")
target_link_libraries(fudehakobi_corrector PUBLIC llama PRIVATE fudehakobi_warnings)

if(ANDROID)
  add_library(fudehakobi_ai SHARED jni.cc)
  target_link_libraries(fudehakobi_ai PRIVATE fudehakobi_corrector fudehakobi_warnings)
  target_link_options(fudehakobi_ai PRIVATE "-Wl,-z,max-page-size=16384" "-Wl,--gc-sections")
endif()

add_executable(ai_bench bench.cc)
target_link_libraries(ai_bench PRIVATE fudehakobi_corrector fudehakobi_warnings)

if(NOT ANDROID)
  add_executable(corrector_test corrector_test.cc)
  target_link_libraries(corrector_test PRIVATE fudehakobi_corrector fudehakobi_warnings)

  add_executable(corrector_cli corrector_cli.cc)
  target_link_libraries(corrector_cli PRIVATE fudehakobi_corrector fudehakobi_warnings)
endif()
