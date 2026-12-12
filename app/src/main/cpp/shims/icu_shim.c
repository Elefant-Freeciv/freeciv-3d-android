#include "unicode/ustring.h"
#include <stddef.h>

static uint32_t next_utf8_cp(const uint8_t **p, const uint8_t *end) {
    const uint8_t *s = *p;
    if (s >= end || *s == 0) return 0;
    uint8_t b0 = s[0];
    if (b0 < 0x80) {
        *p = s + 1;
        return b0;
    } else if ((b0 & 0xE0) == 0xC0 && s + 1 < end && (s[1] & 0xC0) == 0x80) {
        *p = s + 2;
        return ((uint32_t)(b0 & 0x1F) << 6) | (s[1] & 0x3F);
    } else if ((b0 & 0xF0) == 0xE0 && s + 2 < end && (s[1] & 0xC0) == 0x80 && (s[2] & 0xC0) == 0x80) {
        *p = s + 3;
        return ((uint32_t)(b0 & 0x0F) << 12) | ((uint32_t)(s[1] & 0x3F) << 6) | (s[2] & 0x3F);
    } else if ((b0 & 0xF8) == 0xF0 && s + 3 < end && (s[1] & 0xC0) == 0x80 && (s[2] & 0xC0) == 0x80 && (s[3] & 0xC0) == 0x80) {
        *p = s + 4;
        return ((uint32_t)(b0 & 0x07) << 18) | ((uint32_t)(s[1] & 0x3F) << 12) | ((uint32_t)(s[2] & 0x3F) << 6) | (s[3] & 0x3F);
    }
    *p = s + 1;
    return 0xFFFD;
}

static UChar *utf8_to_utf16_core(
    UChar *dest, int32_t destCapacity, int32_t *pDestLength,
    const char *src, int32_t srcLength, UErrorCode *pErrorCode
) {
    if (pErrorCode) *pErrorCode = U_ZERO_ERROR;
    if (!src) {
        if (pDestLength) *pDestLength = 0;
        if (dest && destCapacity > 0) dest[0] = 0;
        return dest;
    }
    const uint8_t *p = (const uint8_t *)src;
    const uint8_t *end = (srcLength < 0) ? (const uint8_t *)(uintptr_t)(-1) : (p + srcLength);
    int32_t count = 0;
    while (p < end && *p != 0) {
        uint32_t cp = next_utf8_cp(&p, end);
        if (cp <= 0xFFFF) {
            if (dest && count < destCapacity) dest[count] = (UChar)cp;
            count++;
        } else {
            uint32_t adj = cp - 0x10000;
            if (dest && count < destCapacity) dest[count] = (UChar)(0xD800 + (adj >> 10));
            count++;
            if (dest && count < destCapacity) dest[count] = (UChar)(0xDC00 + (adj & 0x3FF));
            count++;
        }
    }
    if (pDestLength) *pDestLength = count;
    if (count > destCapacity) {
        if (pErrorCode) *pErrorCode = U_BUFFER_OVERFLOW_ERROR;
    } else if (dest && count < destCapacity) {
        dest[count] = 0;
    }
    return dest;
}

UChar *u_strFromUTF8Lenient(
    UChar *dest, int32_t destCapacity, int32_t *pDestLength,
    const char *src, int32_t srcLength, UErrorCode *pErrorCode
) {
    return utf8_to_utf16_core(dest, destCapacity, pDestLength, src, srcLength, pErrorCode);
}

UChar *u_strFromUTF8(
    UChar *dest, int32_t destCapacity, int32_t *pDestLength,
    const char *src, int32_t srcLength, UErrorCode *pErrorCode
) {
    return utf8_to_utf16_core(dest, destCapacity, pDestLength, src, srcLength, pErrorCode);
}

char *u_strToUTF8(
    char *dest, int32_t destCapacity, int32_t *pDestLength,
    const UChar *src, int32_t srcLength, UErrorCode *pErrorCode
) {
    if (pErrorCode) *pErrorCode = U_ZERO_ERROR;
    if (!src) {
        if (pDestLength) *pDestLength = 0;
        if (dest && destCapacity > 0) dest[0] = '\0';
        return dest;
    }
    int32_t i = 0;
    int32_t out = 0;
    while ((srcLength < 0 && src[i] != 0) || (srcLength >= 0 && i < srcLength)) {
        uint32_t cp = src[i++];
        if (cp >= 0xD800 && cp <= 0xDBFF) {
            if (((srcLength < 0 && src[i] != 0) || (srcLength >= 0 && i < srcLength)) &&
                (src[i] >= 0xDC00 && src[i] <= 0xDFFF)) {
                cp = 0x10000 + (((cp - 0xD800) << 10) | (src[i++] - 0xDC00));
            }
        }
        uint8_t tmp[4];
        int n = 0;
        if (cp < 0x80) {
            tmp[0] = (uint8_t)cp; n = 1;
        } else if (cp < 0x800) {
            tmp[0] = (uint8_t)(0xC0 | (cp >> 6));
            tmp[1] = (uint8_t)(0x80 | (cp & 0x3F));
            n = 2;
        } else if (cp < 0x10000) {
            tmp[0] = (uint8_t)(0xE0 | (cp >> 12));
            tmp[1] = (uint8_t)(0x80 | ((cp >> 6) & 0x3F));
            tmp[2] = (uint8_t)(0x80 | (cp & 0x3F));
            n = 3;
        } else {
            tmp[0] = (uint8_t)(0xF0 | (cp >> 18));
            tmp[1] = (uint8_t)(0x80 | ((cp >> 12) & 0x3F));
            tmp[2] = (uint8_t)(0x80 | ((cp >> 6) & 0x3F));
            tmp[3] = (uint8_t)(0x80 | (cp & 0x3F));
            n = 4;
        }
        if (dest && out + n <= destCapacity) {
            for (int k = 0; k < n; k++) dest[out + k] = (char)tmp[k];
        }
        out += n;
    }
    if (pDestLength) *pDestLength = out;
    if (out > destCapacity) {
        if (pErrorCode) *pErrorCode = U_BUFFER_OVERFLOW_ERROR;
    } else if (dest && out < destCapacity) {
        dest[out] = '\0';
    }
    return dest;
}

static uint16_t fold_ascii_latin1(uint16_t c) {
    if (c >= 'A' && c <= 'Z') return c + ('a' - 'A');
    if (c >= 0xC0 && c <= 0xDE && c != 0xD7) return c + 0x20;
    return c;
}

int32_t u_strCaseCompare(
    const UChar *s1, int32_t length1,
    const UChar *s2, int32_t length2,
    uint32_t options, UErrorCode *pErrorCode
) {
    (void)options;
    if (pErrorCode) *pErrorCode = U_ZERO_ERROR;
    int32_t i = 0;
    while (1) {
        int end1 = (length1 < 0) ? (s1[i] == 0) : (i >= length1);
        int end2 = (length2 < 0) ? (s2[i] == 0) : (i >= length2);
        if (end1 && end2) return 0;
        if (end1) return -1;
        if (end2) return 1;
        uint16_t c1 = fold_ascii_latin1(s1[i]);
        uint16_t c2 = fold_ascii_latin1(s2[i]);
        if (c1 != c2) return (c1 < c2) ? -1 : 1;
        i++;
    }
}
