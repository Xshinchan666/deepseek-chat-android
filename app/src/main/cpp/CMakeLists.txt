cmake_minimum_required(VERSION 3.22.1)

project(deepseekchat)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

include(FetchContent)

# llama.cpp: build only the core library, no tools, examples, tests or server.
# When included as a subproject, LLAMA_STANDALONE is OFF, so these already
# default to OFF; they are set explicitly here so the intent is clear.
set(LLAMA_BUILD_TESTS OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_EXAMPLES OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_TOOLS OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_SERVER OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_APP OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_COMMON OFF CACHE BOOL "" FORCE)
set(LLAMA_OPENSSL OFF CACHE BOOL "" FORCE)
set(GGML_BUILD_TESTS OFF CACHE BOOL "" FORCE)
set(GGML_BUILD_EXAMPLES OFF CACHE BOOL "" FORCE)

# Never use -march=native when cross-compiling for Android.
set(GGML_NATIVE OFF CACHE BOOL "" FORCE)

FetchContent_Declare(
    llama
    GIT_REPOSITORY https://github.com/ggml-org/llama.cpp.git
    GIT_TAG v1.1.1
    GIT_SHALLOW TRUE
    GIT_PROGRESS TRUE
    GIT_SUBMODULES_RECURSIVE TRUE
)
FetchContent_MakeAvailable(llama)

add_library(deepseekchat SHARED llama_jni.cpp)

# The "llama" target is the public C API library from llama.cpp.
target_link_libraries(deepseekchat llama)

find_library(log-lib log)
target_link_libraries(deepseekchat ${log-lib})
