cmake_minimum_required(VERSION 3.16)
project(dhms_triage_engine LANGUAGES CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_CXX_EXTENSIONS OFF)

add_executable(triage_engine src/triage_engine.cpp)
target_include_directories(triage_engine PRIVATE include)

enable_testing()
add_executable(triage_engine_test tests/triage_engine_test.cpp src/triage_engine.cpp)
target_include_directories(triage_engine_test PRIVATE include)
target_compile_definitions(triage_engine_test PRIVATE DHMS_TESTING)
add_test(NAME TriageEngineTests COMMAND triage_engine_test)
