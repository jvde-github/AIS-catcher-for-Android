
cmake_minimum_required(VERSION 3.12)

project("AIScatcherNDK")

add_link_options("-Wl,--build-id=none" "-Wl,--strip-debug" "-Wl,--hash-style=gnu" "-Wl,--gc-sections")
add_compile_options(-O3 -ffast-math -g0 -fvisibility=hidden -Wno-builtin-macro-redefined)

set(BUILD_DATE "NA")
find_package(Git QUIET)
if(GIT_FOUND)
    execute_process(
        COMMAND ${GIT_EXECUTABLE} log -1 --format=%cd "--date=format:%b %e %Y"
        WORKING_DIRECTORY ${CMAKE_CURRENT_SOURCE_DIR}
        OUTPUT_VARIABLE GIT_BUILD_DATE
        OUTPUT_STRIP_TRAILING_WHITESPACE
        ERROR_QUIET)
    if(GIT_BUILD_DATE)
        set(BUILD_DATE "${GIT_BUILD_DATE}")
    endif()
    execute_process(
        COMMAND ${GIT_EXECUTABLE} rev-parse --short=8 HEAD
        WORKING_DIRECTORY ${CMAKE_CURRENT_SOURCE_DIR}/AIS-catcher
        OUTPUT_VARIABLE AIS_COMMIT
        OUTPUT_STRIP_TRAILING_WHITESPACE
        ERROR_QUIET)
    # configure again when the library moves to another commit, or the version keeps the old one
    execute_process(
        COMMAND ${GIT_EXECUTABLE} rev-parse --absolute-git-dir
        WORKING_DIRECTORY ${CMAKE_CURRENT_SOURCE_DIR}/AIS-catcher
        OUTPUT_VARIABLE AIS_GIT_DIR
        OUTPUT_STRIP_TRAILING_WHITESPACE
        ERROR_QUIET)
    if(AIS_GIT_DIR)
        set_property(DIRECTORY APPEND PROPERTY CMAKE_CONFIGURE_DEPENDS "${AIS_GIT_DIR}/HEAD")
    endif()
endif()
add_compile_definitions(__DATE__="${BUILD_DATE}")

file(STRINGS AIS-catcher/Source/Library/AIS-catcher.h VERSION_LINE REGEX "^#define VERSION[ \t]+\"")
string(REGEX REPLACE ".*\"(.*)\".*" "\\1" AIS_VERSION "${VERSION_LINE}")
add_compile_definitions(VERSION_DESCRIBE="${AIS_VERSION}-g${AIS_COMMIT}")

file(GLOB_RECURSE AIS_SOURCES CONFIGURE_DEPENDS AIS-catcher/Source/*.cpp)
list(FILTER AIS_SOURCES EXCLUDE REGEX "/(Main|CommandLine|Usage)\\.cpp$|/(Control|Delivery)/")
# isFinite() lives there: with the rest's -ffast-math the compiler takes every number for finite
set_source_files_properties(AIS-catcher/Source/Utilities/Helper.cpp PROPERTIES COMPILE_OPTIONS "-fno-finite-math-only")

add_library(
        AIScatcherNDK

        SHARED

        ./libusb/libusb/core.c
        ./libusb/libusb/descriptor.c
        ./libusb/libusb/hotplug.c
        ./libusb/libusb/io.c
        ./libusb/libusb/sync.c
        ./libusb/libusb/strerror.c
        ./libusb/libusb/os/linux_usbfs.c
        ./libusb/libusb/os/events_posix.c
        ./libusb/libusb/os/threads_posix.c
        ./libusb/libusb/os/linux_netlink.c

        ./rtl-sdr/src/librtlsdr.c
        ./rtl-sdr/src/tuner_e4k.c ./rtl-sdr/src/tuner_fc0012.c ./rtl-sdr/src/tuner_fc0013.c ./rtl-sdr/src/tuner_fc2580.c ./rtl-sdr/src/tuner_r82xx.c

        ./airspyone_host/libairspy/src/airspy.c ./airspyone_host/libairspy/src/iqconverter_float.c
        ./airspyone_host/libairspy/src/iqconverter_int16.c

        ./airspyhf/libairspyhf/src/airspyhf.c
        ./airspyhf/libairspyhf/src/iqbalancer.c

        ${AIS_SOURCES}

        JNI/AIScatcherNDK.cpp)

include_directories(
        # Order matters: Filters.h, airspy.h, airspyhf.h and config.h collide case-insensitively
        ./AIS-catcher/Source/DSP
        ./libusb/android ./libusb/libusb ./libusb/libusb/os
        ./rtl-sdr/include
        ./airspyone_host/libairspy/src
        ./airspyhf/libairspyhf/src
        ./AIS-catcher/Source ./AIS-catcher/Source/Application ./AIS-catcher/Source/Web ./AIS-catcher/Source/IO ./AIS-catcher/Source/Library ./AIS-catcher/Source/Tracking ./AIS-catcher/Source/JSON
        ./AIS-catcher/Source/DBMS ./AIS-catcher/Source/Utilities ./AIS-catcher/Source/Aviation ./AIS-catcher/Source/Marine
        ./AIS-catcher/Source/Site ./AIS-catcher/Source/Config ./AIS-catcher/Source/Services)

# the viewer is a server of the site, reading its tracker
add_definitions(-DHASAPI -DHASWEBVIEWER)
add_definitions(-DHASRTLSDR -DHASRTLSDR_BIASTEE -DHASRTL_ANDROID -DHASAIRSPY -DHASAIRSPY_ANDROID -DHASAIRSPYHF -DHASAIRSPYHF_ANDROID -DHASRTLSDR_TUNERBW)

find_package(openssl REQUIRED CONFIG)
add_definitions(-DHASOPENSSL)

find_library(
        log-lib

        log)

target_link_libraries(
        AIScatcherNDK

        ${log-lib}

        openssl::ssl
        openssl::crypto)
