add_library(maser_bspatch SHARED jni.c bspatch.c
    bzip2/bzlib.c bzip2/blocksort.c bzip2/compress.c bzip2/crctable.c
    bzip2/decompress.c bzip2/huffman.c bzip2/randtable.c)
target_include_directories(maser_bspatch PRIVATE bzip2)
target_compile_definitions(maser_bspatch PRIVATE BZ_NO_STDIO)
