#ifndef FC_ANDROID_ICONV_SHIM_H
#define FC_ANDROID_ICONV_SHIM_H

#include <stddef.h>

typedef void *iconv_t;

iconv_t fc_android_iconv_open(const char *tocode, const char *fromcode);
size_t fc_android_iconv(iconv_t cd, const char **inbuf, size_t *inbytesleft,
                        char **outbuf, size_t *outbytesleft);
int fc_android_iconv_close(iconv_t cd);

#define iconv_open fc_android_iconv_open
#define iconv fc_android_iconv
#define iconv_close fc_android_iconv_close

#endif /* FC_ANDROID_ICONV_SHIM_H */
