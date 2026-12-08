cmake_minimum_required(VERSION 3.22.1)
project("tmtimbres")

find_package(oboe REQUIRED CONFIG)

add_library(
    tmtimbres
    SHARED
    TmTimbresEngine.cpp
    jni_bridge.cpp
)

target_include_directories(
    tmtimbres
    PRIVATE
    ${CMAKE_CURRENT_SOURCE_DIR}
)

target_link_libraries(
    tmtimbres
    oboe::oboe
    log
)
