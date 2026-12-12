#ifndef FC_ANDROID_USTRING_SHIM_H
#define FC_ANDROID_USTRING_SHIM_H

#include <stdint.h>

typedef uint16_t UChar;

typedef enum UErrorCode {
    U_ZERO_ERROR = 0,
    U_BUFFER_OVERFLOW_ERROR = 15,
    U_INVALID_CHAR_FOUND = 10
} UErrorCode;

UChar *u_strFromUTF8Lenient(
    UChar *dest,
    int32_t destCapacity,
    int32_t *pDestLength,
    const char *src,
    int32_t srcLength,
    UErrorCode *pErrorCode
);

UChar *u_strFromUTF8(
    UChar *dest,
    int32_t destCapacity,
    int32_t *pDestLength,
    const char *src,
    int32_t srcLength,
    UErrorCode *pErrorCode
);

char *u_strToUTF8(
    char *dest,
    int32_t destCapacity,
    int32_t *pDestLength,
    const UChar *src,
    int32_t srcLength,
    UErrorCode *pErrorCode
);

int32_t u_strCaseCompare(
    const UChar *s1,
    int32_t length1,
    const UChar *s2,
    int32_t length2,
    uint32_t options,
    UErrorCode *pErrorCode
);

#endif /* FC_ANDROID_USTRING_SHIM_H */
