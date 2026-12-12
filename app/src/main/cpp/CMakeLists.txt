cmake_minimum_required(VERSION 3.22.1)
project(freeciv_android C)

set(FC_ROOT "${CMAKE_CURRENT_SOURCE_DIR}/freeciv")
set(GEN_DIR "${CMAKE_CURRENT_SOURCE_DIR}/generated")
set(SHIM_DIR "${CMAKE_CURRENT_SOURCE_DIR}/shims")

add_compile_definitions(HAVE_CONFIG_H)

set(COMMON_INCLUDES
    "${GEN_DIR}"
    "${SHIM_DIR}"
    "${FC_ROOT}/dependencies/lua-5.4/src"
    "${FC_ROOT}/dependencies/tolua-5.2/include"
    "${FC_ROOT}/dependencies/cvercmp"
    "${FC_ROOT}/utility"
    "${FC_ROOT}/common"
    "${FC_ROOT}/common/networking"
    "${FC_ROOT}/common/scriptcore"
    "${FC_ROOT}/common/aicore"
)

file(GLOB LUA_SOURCES "${FC_ROOT}/dependencies/lua-5.4/src/*.c")
list(FILTER LUA_SOURCES EXCLUDE REGEX ".*/(lua|luac)\\.c$")

file(GLOB TOLUA_LIB_SOURCES "${FC_ROOT}/dependencies/tolua-5.2/src/lib/*.c")
file(GLOB UTILITY_SOURCES "${FC_ROOT}/utility/*.c")
file(GLOB COMMON_SOURCES
    "${FC_ROOT}/common/*.c"
    "${FC_ROOT}/common/aicore/*.c"
    "${FC_ROOT}/common/networking/*.c"
    "${FC_ROOT}/common/scriptcore/*.c"
)

add_library(fc_common STATIC
    "${FC_ROOT}/dependencies/cvercmp/cvercmp.c"
    ${LUA_SOURCES}
    ${TOLUA_LIB_SOURCES}
    ${UTILITY_SOURCES}
    ${COMMON_SOURCES}
    "${GEN_DIR}/packets_gen.c"
    "${GEN_DIR}/tolua_common_a_gen.c"
    "${GEN_DIR}/tolua_common_z_gen.c"
    "${GEN_DIR}/tolua_game_gen.c"
    "${GEN_DIR}/tolua_signal_gen.c"
    "${SHIM_DIR}/icu_shim.c"
    "${SHIM_DIR}/curl_shim.c"
    "${SHIM_DIR}/iconv_shim.c"
)

target_include_directories(fc_common PUBLIC ${COMMON_INCLUDES})
target_compile_options(fc_common PRIVATE -O2 -Wno-unused-parameter -Wno-sign-compare -Wno-deprecated-declarations)

# --- Shared Library 1: Standard Freeciv 3.2.7 TCP Client Networking Codec ---
add_library(freeciv_client_net SHARED
    "${CMAKE_CURRENT_SOURCE_DIR}/jni/freeciv_client_jni.c"
)
target_include_directories(freeciv_client_net PRIVATE ${COMMON_INCLUDES})
target_compile_options(freeciv_client_net PRIVATE -O2 -Wno-unused-parameter)
target_link_libraries(freeciv_client_net fc_common z m log)

# --- Shared Library 2: Official Upstream Freeciv 3.2.7 Embedded Server ---
file(GLOB SERVER_SOURCES
    "${FC_ROOT}/server/*.c"
    "${FC_ROOT}/server/advisors/*.c"
    "${FC_ROOT}/server/generator/*.c"
    "${FC_ROOT}/server/savegame/*.c"
    "${FC_ROOT}/server/scripting/*.c"
)
file(GLOB AI_SOURCES
    "${FC_ROOT}/ai/aitraits.c"
    "${FC_ROOT}/ai/difficulty.c"
    "${FC_ROOT}/ai/handicaps.c"
    "${FC_ROOT}/ai/classic/*.c"
    "${FC_ROOT}/ai/tex/*.c"
    "${FC_ROOT}/ai/default/*.c"
)

set_source_files_properties("${FC_ROOT}/server/civserver.c"
    PROPERTIES COMPILE_DEFINITIONS "main=freeciv_server_main"
)

add_library(freeciv_server SHARED
    "${CMAKE_CURRENT_SOURCE_DIR}/jni/freeciv_server_jni.c"
    ${SERVER_SOURCES}
    ${AI_SOURCES}
    "${GEN_DIR}/hand_gen.c"
    "${GEN_DIR}/tolua_fcdb_gen.c"
    "${GEN_DIR}/tolua_server_gen.c"
)

target_include_directories(freeciv_server PRIVATE
    ${COMMON_INCLUDES}
    "${FC_ROOT}/server"
    "${FC_ROOT}/server/advisors"
    "${FC_ROOT}/server/scripting"
    "${FC_ROOT}/server/generator"
    "${FC_ROOT}/server/savegame"
    "${FC_ROOT}/ai"
    "${FC_ROOT}/ai/classic"
    "${FC_ROOT}/ai/default"
)
target_compile_options(freeciv_server PRIVATE -O2 -Wno-unused-parameter -Wno-sign-compare -Wno-deprecated-declarations)
target_link_options(freeciv_server PRIVATE "-Wl,--wrap=exit")
target_link_libraries(freeciv_server fc_common z m log)
