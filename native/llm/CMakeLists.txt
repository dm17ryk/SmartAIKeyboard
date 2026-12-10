# On-device language model for Typegrain: llama.cpp (Hexagon NPU, OpenCL GPU, CPU) and the JNI bridge.
# Built by build.sh inside Qualcomm's toolchain image; the app only packages the resulting libraries.
cmake_minimum_required(VERSION 3.22)
project(typegrain_llm C CXX)

set(LLAMA_DIR "" CACHE PATH "llama.cpp source tree (the commit in LLAMA_CPP_COMMIT)")
if(NOT EXISTS "${LLAMA_DIR}/CMakeLists.txt")
    message(FATAL_ERROR "Set LLAMA_DIR to a llama.cpp checkout")
endif()

# Only the libraries: no tools, server, tests or the common helpers.
set(LLAMA_BUILD_COMMON   OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_TESTS    OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_TOOLS    OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_EXAMPLES OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_SERVER   OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_APP      OFF CACHE BOOL "" FORCE)
set(LLAMA_OPENSSL        OFF CACHE BOOL "" FORCE)
add_subdirectory("${LLAMA_DIR}" llama.cpp)

add_library(tg_engine STATIC tg_engine.cpp)
target_link_libraries(tg_engine PUBLIC llama ggml)
target_compile_features(tg_engine PUBLIC cxx_std_17)
set_target_properties(tg_engine PROPERTIES POSITION_INDEPENDENT_CODE ON)

add_library(typegrain_llm SHARED tg_jni.cpp)
target_link_libraries(typegrain_llm PRIVATE tg_engine log)

add_executable(tg_cli tg_cli.cpp)
target_link_libraries(tg_cli PRIVATE tg_engine)

install(TARGETS typegrain_llm LIBRARY DESTINATION lib)
install(TARGETS tg_cli RUNTIME DESTINATION bin)
