cmake_minimum_required(VERSION 3.22.1)
project(claritylab_ncnn LANGUAGES CXX)

if(NOT DEFINED NCNN_ROOT OR NCNN_ROOT STREQUAL "")
    message(FATAL_ERROR "NCNN_ROOT must point to the extracted ncnn Android Vulkan package.")
endif()
if(NOT DEFINED ANDROID_ABI)
    message(FATAL_ERROR "ANDROID_ABI was not supplied by the Android Gradle Plugin.")
endif()

set(ncnn_DIR "${NCNN_ROOT}/${ANDROID_ABI}/lib/cmake/ncnn")
find_package(ncnn CONFIG REQUIRED)

add_library(claritylab_ncnn SHARED claritylab_ncnn.cpp)
target_compile_features(claritylab_ncnn PRIVATE cxx_std_17)
# NCNN's Android Vulkan package is built with exceptions and RTTI disabled.
# Keep this small JNI adapter ABI-compatible; it uses status codes and checked
# allocations rather than C++ try/catch or RTTI.
target_compile_options(claritylab_ncnn PRIVATE -O2 -Wall -Wextra -Wno-unused-parameter -fno-exceptions -fno-rtti)
target_link_libraries(claritylab_ncnn PRIVATE ncnn android log)
