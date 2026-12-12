#include "curl/curl.h"
#include <stdarg.h>
#include <stdlib.h>
#include <string.h>

struct curl_mimepart {
    int dummy;
};

struct curl_mime {
    int dummy;
};

static int g_curl_dummy_handle = 1;

CURL *curl_easy_init(void) {
    return (CURL *)&g_curl_dummy_handle;
}

void curl_easy_reset(CURL *curl) {
    (void)curl;
}

void curl_easy_cleanup(CURL *curl) {
    (void)curl;
}

CURLcode curl_easy_setopt(CURL *curl, CURLoption option, ...) {
    (void)curl;
    (void)option;
    return CURLE_OK;
}

CURLcode curl_easy_perform(CURL *curl) {
    (void)curl;
    return CURLE_COULDNT_CONNECT;
}

CURLcode curl_easy_getinfo(CURL *curl, CURLINFO info, ...) {
    (void)curl;
    if (info == CURLINFO_RESPONSE_CODE) {
        va_list ap;
        va_start(ap, info);
        long *out = va_arg(ap, long *);
        va_end(ap);
        if (out) *out = 0;
    }
    return CURLE_OK;
}

const char *curl_easy_strerror(CURLcode code) {
    return (code == CURLE_OK) ? "No error" : "HTTP client disabled in embedded Android server";
}

struct curl_slist *curl_slist_append(struct curl_slist *list, const char *str) {
    struct curl_slist *node = (struct curl_slist *)malloc(sizeof(struct curl_slist));
    if (!node) return list;
    node->data = str ? strdup(str) : NULL;
    node->next = NULL;
    if (!list) return node;
    struct curl_slist *cur = list;
    while (cur->next) cur = cur->next;
    cur->next = node;
    return list;
}

void curl_slist_free_all(struct curl_slist *list) {
    while (list) {
        struct curl_slist *next = list->next;
        free(list->data);
        free(list);
        list = next;
    }
}

curl_mime *curl_mime_init(CURL *easy) {
    (void)easy;
    return (curl_mime *)calloc(1, sizeof(curl_mime));
}

void curl_mime_free(curl_mime *mime) {
    free(mime);
}

curl_mimepart *curl_mime_addpart(curl_mime *mime) {
    (void)mime;
    return (curl_mimepart *)calloc(1, sizeof(curl_mimepart));
}

CURLcode curl_mime_name(curl_mimepart *part, const char *name) {
    (void)part;
    (void)name;
    return CURLE_OK;
}

CURLcode curl_mime_data(curl_mimepart *part, const char *data, size_t datasize) {
    (void)part;
    (void)data;
    (void)datasize;
    return CURLE_OK;
}
