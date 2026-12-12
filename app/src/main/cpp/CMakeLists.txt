cmake_minimum_required(VERSION 3.22.1)
project("tmtimbres")

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_CXX_EXTENSIONS OFF)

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

if(MSVC)
    target_compile_options(tmtimbres PRIVATE /W4)
else()
    target_compile_options(tmtimbres PRIVATE -Wall -Wextra -Wno-unused-parameter)
endif()

target_link_libraries(
    tmtimbres
    oboe::oboe
    log
)
