cmake_minimum_required(VERSION 3.10.2)

project("ikev2native")

# Set C standard
set(CMAKE_C_STANDARD 11)
set(CMAKE_C_STANDARD_REQUIRED ON)

# Add include directories
include_directories(
    ${CMAKE_CURRENT_SOURCE_DIR}/include
)

# Create native library
add_library(
    ikev2native
    SHARED
    ikev2_native.c
)

# Find required libraries
find_library(log-lib log)
find_library(android-lib android)

# Link libraries
target_link_libraries(
    ikev2native
    ${log-lib}
    ${android-lib}
    dl
)

# Set compiler flags
target_compile_options(
    ikev2native
    PRIVATE
    -Wall
    -Wextra
    -O2
    -fvisibility=hidden
)

# Export JNI symbols
set_target_properties(
    ikev2native
    PROPERTIES
    LINK_FLAGS "-Wl,--exclude-libs,ALL"
)
