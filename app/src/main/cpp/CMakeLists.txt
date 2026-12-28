cmake_minimum_required(VERSION 3.18.1)
project(nh_notag C)

add_library(nh_notag SHARED nh_notag.c)
target_link_libraries(nh_notag dl)
