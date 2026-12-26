#ifndef MASER_BSPATCH_H
#define MASER_BSPATCH_H
/* Returns zero only on a complete, exact BSDIFF40 decode. Output must not exist. */
int maser_bspatch(const char *base, const char *patch, const char *output);
#endif
