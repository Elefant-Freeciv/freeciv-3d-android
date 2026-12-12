#include "freeciv_config.h"
#include "version_gen.h"

#define MESON_BUILD

#define LOCALEDIR "/data/local/tmp/locale"
#define BUG_URL "https://redmine.freeciv.org/projects/freeciv"
#define HOMEPAGE_URL "https://www.freeciv.org/"
#define DATASUBDIR "3.2"

#define AI_MOD_DEFAULT "classic"
#define AI_MOD_STATIC_CLASSIC 1
#define AI_MOD_STATIC_TEX 1

#define DEFAULT_SOCK_PORT 5556
#define INIT_BRACE_BEGIN {
#define INIT_BRACE_END   }

#define DEFAULT_DATA_PATH ".:data:~/.freeciv/3.2"
#define DEFAULT_SAVE_PATH ".:~/.freeciv/saves"
#define DEFAULT_SCENARIO_PATH ".:data/scenarios:~/.freeciv/3.2/scenarios"
#define MPICON_PATH "/data/local/tmp/mpicon.png"
#define BINDIR "/data/local/tmp/bin"
#define FC_CONF_PATH "/data/local/tmp/etc/freeciv"

#ifndef _GNU_SOURCE
#define _GNU_SOURCE
#endif

#define SIZEOF_INT 4
#define IS_DEVEL_VERSION 0
#define IS_FREEZE_VERSION 0
#define IS_BETA_VERSION 0
#define FREECIV_RELEASE_MONTH 0
#define NEXT_STABLE_VERSION "3.2.0"

#define SIZE_T_PRINTF "%zu"
#define ALWAYS_ROOT 1
#define HAVE_IP_MREQN 1

#define HAVE_ARPA_INET_H 1
#define HAVE_DLFCN_H 1
#define HAVE_FCNTL_H 1
#define HAVE_TIME_H 1
#define HAVE_LIBGEN_H 1
#define HAVE_NETDB_H 1
#define HAVE_PWD_H 1
#define HAVE_SIGNAL_H 1
#define HAVE_STDLIB_H 1
#define HAVE_STRINGS_H 1
#define HAVE_STRING_H 1
#define HAVE_SYS_FILE_H 1
#define HAVE_SYS_IOCTL_H 1
#define HAVE_SYS_SIGNAL_H 1
#define HAVE_SYS_STAT_H 1
#define HAVE_SYS_UIO_H 1
#define HAVE_SYS_UTSNAME_H 1
#define HAVE_SYS_WAIT_H 1
#define HAVE_TERMIOS_H 1
#define HAVE_LOCALE_H 1
#define HAVE_INTTYPES_H 1
#define HAVE_STDINT_H 1
#define HAVE_SYS_TYPES_H 1
#define HAVE_UNISTD_H 1
#define HAVE_SYS_TIME_H 1
#define HAVE_SYS_SOCKET_H 1
#define HAVE_SYS_SELECT_H 1
#define HAVE_NETINET_IN_H 1
#define HAVE_DIRENT_H 1
#define HAVE_STDBOOL_H 1

#define HAVE_FORK 1
#define HAVE_VFORK 1
#define HAVE_WORKING_FORK 1
#define HAVE_WORKING_VFORK 1
#define HAVE_VSNPRINTF 1
#define HAVE_WORKING_VSNPRINTF 1

#define HAVE_BIND 1
#define HAVE_CLOCK_GETTIME 1
#define HAVE_CONNECT 1
#define HAVE_FDOPEN 1
#define HAVE_FILENO 1
#define HAVE_FLOCK 1
#define HAVE_GETTIMEOFDAY 1
#define HAVE_GETADDRINFO 1
#define HAVE_GETHOSTBYNAME 1
#define HAVE_GETLINE 1
#define HAVE_GETNAMEINFO 1
#define HAVE_GETPWUID 1
#define HAVE_GMTIME_R 1
#define HAVE_INET_ATON 1
#define HAVE_INET_NTOP 1
#define HAVE_INET_PTON 1
#define HAVE_OPENDIR 1
#define HAVE_PCLOSE 1
#define HAVE_POPEN 1
#define HAVE_PUTENV 1
#define HAVE_GETCWD 1
#define HAVE_SELECT 1
#define HAVE_SETENV 1
#define HAVE_STRCASESTR 1
#define HAVE_STRCOLL 1
#define HAVE_STRERROR 1
#define HAVE_STRSTR 1
#define HAVE_UNAME 1
#define HAVE_NANOSLEEP 1
#define HAVE_USLEEP 1
#define HAVE_VA_COPY 1
#define HAVE_VPRINTF 1
#define HAVE_LOCALTIME_R 1
#define HAVE__LONGJMP 1
#define HAVE__SETJMP 1
#define HAVE_FCNTL 1
#define HAVE_IOCTL 1
#define NONBLOCKING_SOCKETS 1
#define HAVE_CURL_MIME_API 1
#define HAVE_ICONV 1
#define ICONV_CONST const
#define MALLOC_ZERO_OK 1
