#define _POSIX_C_SOURCE 200809L
#include "bspatch.h"
#include "bzlib.h"
#include <stdint.h>
#include <stdio.h>
#include <string.h>
#include <unistd.h>
#include <fcntl.h>
#include <sys/stat.h>
#include <errno.h>

#define MAX_APK (256LL * 1024 * 1024)
#define MAX_DELTA (MAX_APK + 16LL * 1024 * 1024)
#define BLOCK 16384

typedef struct {
    bz_stream bz;
    int fd, initialized, ended;
    int64_t offset, limit;
    char input[BLOCK];
} Stream;

static int read_at(int fd, void *buffer, size_t bytes, int64_t pos) {
    unsigned char *p = buffer;
    while (bytes) {
        ssize_t n = pread(fd, p, bytes, pos);
        if (n < 0 && errno == EINTR) continue;
        if (n <= 0) return -1;
        p += n; bytes -= (size_t)n; pos += n;
    }
    return 0;
}
static int init_stream(Stream *s, int fd, int64_t begin, int64_t end) {
    if (begin >= end) return -1;
    s->fd = fd; s->offset = begin; s->limit = end;
    s->initialized = BZ2_bzDecompressInit(&s->bz, 0, 0) == BZ_OK;
    return s->initialized ? 0 : -1;
}
static int pump(Stream *s, void *out, unsigned size) {
    s->bz.next_out = out; s->bz.avail_out = size;
    while (s->bz.avail_out && !s->ended) {
        if (!s->bz.avail_in && s->offset < s->limit) {
            unsigned count = (unsigned)((s->limit - s->offset) > BLOCK ? BLOCK : s->limit - s->offset);
            if (read_at(s->fd, s->input, count, s->offset)) return -1;
            s->offset += count; s->bz.next_in = s->input; s->bz.avail_in = count;
        }
        unsigned in = s->bz.avail_in, before = s->bz.avail_out;
        int rc = BZ2_bzDecompress(&s->bz);
        if (rc == BZ_STREAM_END) s->ended = 1;
        else if (rc != BZ_OK || (in == s->bz.avail_in && before == s->bz.avail_out)) return -1;
    }
    return (int)(size - s->bz.avail_out);
}
static int exact_eof(Stream *s) {
    char extra;
    return pump(s, &extra, 1) == 0 && s->ended && !s->bz.avail_in && s->offset == s->limit;
}
static int64_t offtin(const unsigned char *p) {
    uint64_t v = p[7] & 127u;
    for (int i = 6; i >= 0; --i) v = (v << 8) | p[i];
    return (p[7] & 128u) ? -(int64_t)v : (int64_t)v;
}
static int64_t file_size(int fd) {
    struct stat st;
    return fstat(fd, &st) == 0 && S_ISREG(st.st_mode) ? st.st_size : -1;
}
int maser_bspatch(const char *base, const char *patch, const char *output) {
    int rc = -1, old = open(base, O_RDONLY | O_CLOEXEC), delta = open(patch, O_RDONLY | O_CLOEXEC), created = 0;
    FILE *out = NULL;
    Stream c = {0}, d = {0}, e = {0};
    unsigned char h[32], triple[24], buffer[BLOCK], old_bytes[BLOCK];
    int64_t os = file_size(old), ds = file_size(delta);
    if (os < 0 || os > MAX_APK || ds <= 32 || ds > MAX_DELTA || read_at(delta, h, sizeof(h), 0) || memcmp(h, "BSDIFF40", 8)) goto done;
    int64_t cl = offtin(h+8), dl = offtin(h+16), ns = offtin(h+24);
    if (cl <= 0 || cl > ds - 32 || dl <= 0 || dl >= ds - 32 - cl || ns < 0 || ns > MAX_APK) goto done;
    if (init_stream(&c, delta, 32, 32+cl) || init_stream(&d, delta, 32+cl, 32+cl+dl) || init_stream(&e, delta, 32+cl+dl, ds)) goto done;
    int fd = open(output, O_WRONLY | O_CREAT | O_EXCL | O_CLOEXEC, 0600);
    if (fd < 0) goto done;
    created = 1; out = fdopen(fd, "wb");
    if (!out) { close(fd); goto done; }
    int64_t np = 0, op = 0;
    unsigned triples = 0;
    while (np < ns) {
        if (++triples > 1048576 || pump(&c, triple, sizeof(triple)) != sizeof(triple)) goto done;
        int64_t x = offtin(triple), y = offtin(triple+8), z = offtin(triple+16), next, target;
        if (x < 0 || y < 0 || x > ns-np || y > ns-np-x || (!x && !y && !z) ||
            __builtin_add_overflow(op, x, &next) || __builtin_add_overflow(next, z, &target)) goto done;
        np += x+y;
        for (int64_t i = 0; i < x;) {
            int n = (int)(x-i > BLOCK ? BLOCK : x-i);
            if (pump(&d, buffer, n) != n) goto done;
            int64_t start = op+i, end = start+n;
            int64_t lo = start < 0 ? 0 : start, hi = end > os ? os : end;
            if (hi > lo) {
                if (read_at(old, old_bytes, (size_t)(hi-lo), lo)) goto done;
                for (int64_t k = 0; k < hi-lo; ++k) buffer[lo-start+k] += old_bytes[k];
            }
            if (fwrite(buffer, 1, n, out) != (size_t)n) goto done;
            i += n;
        }
        for (; y > 0;) {
            int n = (int)(y > BLOCK ? BLOCK : y);
            if (pump(&e, buffer, n) != n || fwrite(buffer, 1, n, out) != (size_t)n) goto done;
            y -= n;
        }
        op = target;
    }
    if (!exact_eof(&c) || !exact_eof(&d) || !exact_eof(&e) || fflush(out) || fsync(fileno(out))) goto done;
    rc = 0;
done:
    if (out && fclose(out)) rc = -1;
    if (rc && created) unlink(output);
    if (old >= 0) close(old);
    if (delta >= 0) close(delta);
    if (c.initialized) BZ2_bzDecompressEnd(&c.bz);
    if (d.initialized) BZ2_bzDecompressEnd(&d.bz);
    if (e.initialized) BZ2_bzDecompressEnd(&e.bz);
    return rc;
}
#ifdef BZ_NO_STDIO
#include <stdlib.h>
void bz_internal_error(int error) { (void)error; abort(); }
#endif
