cmake_minimum_required(VERSION 3.22.1)
project(mlsp_uvc LANGUAGES C CXX)

# Optional integration directory for libusb + libuvc sources placed under third_party/
set(LIBUVC_DIR ${CMAKE_CURRENT_SOURCE_DIR}/third_party/libuvc)
set(LIBUSB_DIR ${CMAKE_CURRENT_SOURCE_DIR}/third_party/libusb)

add_library(mlsp_uvc SHARED
    uvc_bridge.cpp
)

find_library(log-lib log)
find_library(android-lib android)

if(EXISTS ${LIBUVC_DIR}/CMakeLists.txt AND EXISTS ${LIBUSB_DIR}/CMakeLists.txt)
    add_definitions(-DHAVE_LIBUVC=1)
    add_subdirectory(${LIBUSB_DIR} ${CMAKE_BINARY_DIR}/libusb)
    add_subdirectory(${LIBUVC_DIR} ${CMAKE_BINARY_DIR}/libuvc)
    target_include_directories(mlsp_uvc PRIVATE ${LIBUVC_DIR}/include ${LIBUSB_DIR}/libusb)
    target_link_libraries(mlsp_uvc uvc usb-1.0 ${android-lib} ${log-lib})
else()
    message(WARNING "libuvc/libusb not found in src/main/cpp/third_party/. Building stub JNI bridge only.")
    target_link_libraries(mlsp_uvc ${android-lib} ${log-lib})
endif()
