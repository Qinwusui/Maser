cmake_minimum_required(VERSION 3.22)
project(maser_n2n_plugin C)
get_filename_component(NATIVE_ROOT "${CMAKE_CURRENT_LIST_DIR}/../../vpnlib/src/main/cpp" ABSOLUTE)
include_directories(${NATIVE_ROOT} ${NATIVE_ROOT}/edge_jni ${NATIVE_ROOT}/slog ${NATIVE_ROOT}/tun2tap ${NATIVE_ROOT}/uip)
add_compile_definitions(NDEBUG GIT_RELEASE="" PACKAGE_OSNAME="Android" PACKAGE_VERSION="3.0" N2N_OSNAME="Android" N2N_VERSION="3.0" N2N_MODIFY_AUTHOR="Hin2n" N2N_MODIFY_VERSION="Maser" UIP_CONF_BYTE_ORDER=UIP_LITTLE_ENDIAN)
add_library(maser_n2n SHARED
        ${NATIVE_ROOT}/n2n_v3/src/n2n.c
        ${NATIVE_ROOT}/n2n_v3/src/edge_management.c
        ${NATIVE_ROOT}/n2n_v3/src/curve25519.c
        ${NATIVE_ROOT}/n2n_v3/src/auth.c
        ${NATIVE_ROOT}/n2n_v3/src/edge_utils.c
        ${NATIVE_ROOT}/n2n_v3/src/wire.c
        ${NATIVE_ROOT}/n2n_v3/src/minilzo.c
        ${NATIVE_ROOT}/n2n_v3/src/speck.c
        ${NATIVE_ROOT}/n2n_v3/src/pearson.c
        ${NATIVE_ROOT}/n2n_v3/src/tf.c
        ${NATIVE_ROOT}/n2n_v3/src/header_encryption.c
        ${NATIVE_ROOT}/n2n_v3/src/transform_null.c
        ${NATIVE_ROOT}/n2n_v3/src/transform_tf.c
        ${NATIVE_ROOT}/n2n_v3/src/transform_aes.c
        ${NATIVE_ROOT}/n2n_v3/src/transform_speck.c
        ${NATIVE_ROOT}/n2n_v3/src/transform_cc20.c
        ${NATIVE_ROOT}/n2n_v3/src/cc20.c
        ${NATIVE_ROOT}/n2n_v3/src/aes.c
        ${NATIVE_ROOT}/n2n_v3/src/network_traffic_filter.c
        ${NATIVE_ROOT}/n2n_v3/src/sn_selection.c
        ${NATIVE_ROOT}/n2n_v3/src/random_numbers.c
        ${NATIVE_ROOT}/edge_jni/tuntap_android_v2.c
        ${NATIVE_ROOT}/edge_jni/edge_android_v2.c
        ${NATIVE_ROOT}/edge_jni/edge_jni.c
        ${NATIVE_ROOT}/uip/uip/uip.c
        ${NATIVE_ROOT}/uip/uip/uip_arp.c
        ${NATIVE_ROOT}/tun2tap/tun2tap.c
        ${NATIVE_ROOT}/slog/slog.c
        )
target_compile_definitions(maser_n2n PRIVATE N2N_HAVE_AES N2N_V3 CMAKE_BUILD MASER_NO_NATIVE_TRACE MASER_EMBEDDED)
target_include_directories(maser_n2n PRIVATE ${NATIVE_ROOT}/n2n_v3/include)

target_link_libraries(maser_n2n PRIVATE log)
target_link_options(maser_n2n PRIVATE "-Wl,--no-undefined" "-Wl,-z,max-page-size=16384" "-Wl,--exclude-libs,ALL")

option(N2N_BUILD_TESTS "Build local integration-test supernode" OFF)
if(N2N_BUILD_TESTS)
    add_executable(n2n_test_supernode
        ${NATIVE_ROOT}/n2n_v3/src/supernode.c
        ${NATIVE_ROOT}/n2n_v3/src/sn_utils.c
        ${NATIVE_ROOT}/n2n_v3/src/sn_management.c
        ${NATIVE_ROOT}/n2n_v3/src/n2n_regex.c)
    target_include_directories(n2n_test_supernode PRIVATE ${NATIVE_ROOT}/n2n_v3/include)
    target_compile_definitions(n2n_test_supernode PRIVATE N2N_HAVE_AES N2N_V3 CMAKE_BUILD MASER_NO_NATIVE_TRACE)
    target_link_libraries(n2n_test_supernode PRIVATE maser_n2n log)
    target_link_options(n2n_test_supernode PRIVATE "-Wl,-z,max-page-size=16384" "-Wl,-z,common-page-size=16384")
endif()
