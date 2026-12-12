#ifndef FC_ANDROID_CURL_SHIM_H
#define FC_ANDROID_CURL_SHIM_H

#include <stddef.h>

#define CURL_ERROR_SIZE 256
#define CURL_ZERO_TERMINATED ((size_t)-1)

typedef void CURL;
typedef struct curl_mime curl_mime;
typedef struct curl_mimepart curl_mimepart;
struct curl_slist {
    char *data;
    struct curl_slist *next;
};

typedef enum {
    CURLE_OK = 0,
    CURLE_COULDNT_CONNECT = 7
} CURLcode;

typedef enum {
    CURLOPT_URL = 10002,
    CURLOPT_WRITEDATA = 10001,
    CURLOPT_ERRORBUFFER = 10010,
    CURLOPT_INTERFACE = 10062,
    CURLOPT_CAINFO = 10065,
    CURLOPT_HTTPHEADER = 10023,
    CURLOPT_WRITEFUNCTION = 20011,
    CURLOPT_FAILONERROR = 45,
    CURLOPT_MIMEPOST = 10269
} CURLoption;

typedef enum {
    CURLINFO_RESPONSE_CODE = 0x200002
} CURLINFO;

CURL *curl_easy_init(void);
void curl_easy_reset(CURL *curl);
void curl_easy_cleanup(CURL *curl);
CURLcode curl_easy_setopt(CURL *curl, CURLoption option, ...);
CURLcode curl_easy_perform(CURL *curl);
CURLcode curl_easy_getinfo(CURL *curl, CURLINFO info, ...);
const char *curl_easy_strerror(CURLcode code);

struct curl_slist *curl_slist_append(struct curl_slist *list, const char *str);
void curl_slist_free_all(struct curl_slist *list);

curl_mime *curl_mime_init(CURL *easy);
void curl_mime_free(curl_mime *mime);
curl_mimepart *curl_mime_addpart(curl_mime *mime);
CURLcode curl_mime_name(curl_mimepart *part, const char *name);
CURLcode curl_mime_data(curl_mimepart *part, const char *data, size_t datasize);

#endif /* FC_ANDROID_CURL_SHIM_H */
