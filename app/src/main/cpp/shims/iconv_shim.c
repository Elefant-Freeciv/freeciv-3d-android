#include "iconv.h"
#include <errno.h>
#include <stdint.h>
#include <stdlib.h>
#include <string.h>
#include <strings.h>

typedef struct {
    int to_ucs4;
} fc_iconv_ctx;

iconv_t fc_android_iconv_open(const char *tocode, const char *fromcode) {
    (void)fromcode;
    fc_iconv_ctx *ctx = (fc_iconv_ctx *)calloc(1, sizeof(fc_iconv_ctx));
    if (!ctx) return (iconv_t)-1;
    if (tocode && strncasecmp(tocode, "UCS-4", 5) == 0) {
        ctx->to_ucs4 = 1;
    }
    return (iconv_t)ctx;
}

size_t fc_android_iconv(iconv_t cd, const char **inbuf, size_t *inbytesleft,
                        char **outbuf, size_t *outbytesleft) {
    fc_iconv_ctx *ctx = (fc_iconv_ctx *)cd;
    if (!inbuf || !*inbuf || !inbytesleft) {
        return 0;
    }
    if (!outbuf || !*outbuf || !outbytesleft) {
        return 0;
    }
    const uint8_t *in = (const uint8_t *)(*inbuf);
    size_t inleft = *inbytesleft;
    uint8_t *out = (uint8_t *)(*outbuf);
    size_t outleft = *outbytesleft;

    if (!ctx || !ctx->to_ucs4) {
        size_t n = inleft < outleft ? inleft : outleft;
        memcpy(out, in, n);
        *inbuf += n;
        *inbytesleft -= n;
        *outbuf += n;
        *outbytesleft -= n;
        if (inleft > outleft) {
            errno = E2BIG;
            return (size_t)-1;
        }
        return 0;
    }

    /* UTF-8 -> UCS-4 native endian */
    while (inleft > 0) {
        uint32_t cp = 0;
        size_t adv = 1;
        uint8_t b0 = in[0];
        if (b0 < 0x80) {
            cp = b0; adv = 1;
        } else if ((b0 & 0xE0) == 0xC0 && inleft >= 2) {
            cp = ((uint32_t)(b0 & 0x1F) << 6) | (in[1] & 0x3F);
            adv = 2;
        } else if ((b0 & 0xF0) == 0xE0 && inleft >= 3) {
            cp = ((uint32_t)(b0 & 0x0F) << 12) | ((uint32_t)(in[1] & 0x3F) << 6) | (in[2] & 0x3F);
            adv = 3;
        } else if ((b0 & 0xF8) == 0xF0 && inleft >= 4) {
            cp = ((uint32_t)(b0 & 0x07) << 18) | ((uint32_t)(in[1] & 0x3F) << 12) |
                 ((uint32_t)(in[2] & 0x3F) << 6) | (in[3] & 0x3F);
            adv = 4;
        } else {
            cp = b0; adv = 1;
        }
        if (outleft < 4) {
            errno = E2BIG;
            return (size_t)-1;
        }
        memcpy(out, &cp, 4);
        in += adv;
        inleft -= adv;
        out += 4;
        outleft -= 4;
    }
    *inbuf = (const char *)in;
    *inbytesleft = inleft;
    *outbuf = (char *)out;
    *outbytesleft = outleft;
    return 0;
}

int fc_android_iconv_close(iconv_t cd) {
    if (cd && cd != (iconv_t)-1) {
        free(cd);
    }
    return 0;
}
