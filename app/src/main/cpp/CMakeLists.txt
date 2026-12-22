cmake_minimum_required(VERSION 3.22.1)
project(ostina_audio LANGUAGES C CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

add_library(ostina_audio SHARED
    ostina_audio_engine.cpp
    jni_bridge.cpp
)

target_include_directories(ostina_audio PRIVATE
    ${CMAKE_CURRENT_SOURCE_DIR}
    ${CMAKE_CURRENT_SOURCE_DIR}/third_party
)

# -O3 without -ffast-math to guarantee strict IEEE-754 audio DSP stability
target_compile_options(ostina_audio PRIVATE
    -O3
    -fvisibility=hidden
    -Wall
    -Wextra
    -Wno-unused-parameter
    -Wno-missing-field-initializers
)

# Google Play 16 KB Page Size alignment (ADR-015)
target_link_options(ostina_audio PRIVATE
    -Wl,-z,max-page-size=16384
)

find_library(log-lib log)
find_library(aaudio-lib aaudio)

target_link_libraries(ostina_audio
    ${aaudio-lib}
    ${log-lib}
)
