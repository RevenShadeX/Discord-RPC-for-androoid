cmake_minimum_required(VERSION 3.22.1)
project(rvnxdiscord LANGUAGES CXX)

add_library(rvnxdiscord SHARED discord_bridge.cpp)

# The Discord AAR exposes its C++ SDK through Prefab.
find_package(discord_partner_sdk REQUIRED CONFIG)

target_link_libraries(rvnxdiscord
    PRIVATE
    discord_partner_sdk::discord_partner_sdk
    android
    log
)

target_compile_features(rvnxdiscord PRIVATE cxx_std_17)
target_compile_options(rvnxdiscord PRIVATE -Wall -Wextra -Werror=return-type)
