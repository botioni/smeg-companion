cmake_minimum_required(VERSION 3.16)

include($ENV{IDF_PATH}/tools/cmake/project.cmake)
project(smeg_modem)
# workaround IDF NimBLE ble_store_nvs.c: false-positive array-bounds with MAX_BONDS=1 (array[1] i+1) -Werror
idf_build_set_property(C_COMPILE_OPTIONS "-Wno-error=array-bounds" APPEND)
