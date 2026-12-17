cmake_minimum_required(VERSION 3.22)

project(twimusic_discord_sdk LANGUAGES CXX)

set(DISCORD_SDK_DIR "${CMAKE_CURRENT_LIST_DIR}/../vendor/discord_social_sdk")
set(DISCORD_SDK_AAR "${DISCORD_SDK_DIR}/lib/release/discord_partner_sdk.aar")

if(NOT EXISTS "${DISCORD_SDK_AAR}")
    message(FATAL_ERROR "Discord Social SDK AAR not found: ${DISCORD_SDK_AAR}")
endif()

set(DISCORD_SDK_AAR_DIR "${CMAKE_BINARY_DIR}/discord_partner_sdk")
file(ARCHIVE_EXTRACT
    INPUT "${DISCORD_SDK_AAR}"
    DESTINATION "${DISCORD_SDK_AAR_DIR}")

set(DISCORD_SDK_NATIVE_DIR
    "${DISCORD_SDK_AAR_DIR}/jni/${ANDROID_ABI}")
set(DISCORD_SDK_SO
    "${DISCORD_SDK_NATIVE_DIR}/libdiscord_partner_sdk.so")

if(NOT EXISTS "${DISCORD_SDK_SO}")
    message(FATAL_ERROR "Discord Social SDK native library missing for ${ANDROID_ABI}")
endif()

add_library(discord_partner_sdk SHARED IMPORTED)
set_target_properties(discord_partner_sdk PROPERTIES
    IMPORTED_LOCATION "${DISCORD_SDK_SO}")

add_library(twimusic_discord_sdk SHARED
    DiscordSocialSdkBridge.cpp)

target_include_directories(twimusic_discord_sdk PRIVATE
    "${DISCORD_SDK_DIR}/include")

target_link_libraries(twimusic_discord_sdk
    discord_partner_sdk
    android
    log)
