#include "bspatch.h"
int main(int argc, char **argv) {
    if (argc != 4) return 2;
    return maser_bspatch(argv[1], argv[2], argv[3]) == 0 ? 0 : 1;
}
