cmake_minimum_required(VERSION 3.22.1)
project(kantor CXX)
add_library(kantor SHARED kantor.cpp)
target_include_directories(kantor PRIVATE ${CMAKE_CURRENT_SOURCE_DIR})
