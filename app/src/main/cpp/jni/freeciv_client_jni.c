#include <jni.h>
#include <android/log.h>
#include <errno.h>
#include <pthread.h>
#include <signal.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/select.h>
#include <sys/socket.h>
#include <unistd.h>

#ifdef HAVE_CONFIG_H
#include <fc_config.h>
#endif

#include "fc_prehdrs.h"

#include "capstr.h"
#include "fciconv.h"
#include "fcintl.h"
#include "log.h"
#include "mem.h"
#include "netintf.h"
#include "shared.h"
#include "support.h"

#include "actions.h"
#include "connection.h"
#include "diptreaty.h"
#include "effects.h"
#include "fc_interface.h"
#include "game.h"
#include "government.h"
#include "improvement.h"
#include "nation.h"
#include "packets.h"
#include "requirements.h"
#include "tech.h"
#include "terrain.h"
#include "unit.h"
#include "unittype.h"
#include "version.h"

#define LOG_TAG "FreecivClientJNI"
#define ALOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define ALOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

static JavaVM *g_jvm = NULL;
static jobject g_client_obj = NULL;
static jclass g_client_cls = NULL;

static jmethodID g_on_join_reply = NULL;
static jmethodID g_on_map_info = NULL;
static jmethodID g_on_game_info = NULL;
static jmethodID g_on_game_world_info = NULL;
static jmethodID g_on_tile_info = NULL;
static jmethodID g_on_ruleset_terrain = NULL;
static jmethodID g_on_ruleset_terrain_flag = NULL;
static jmethodID g_on_ruleset_extra = NULL;
static jmethodID g_on_ruleset_unit_class = NULL;
static jmethodID g_on_ruleset_unit = NULL;
static jmethodID g_on_ruleset_building = NULL;
static jmethodID g_on_ruleset_effect_info = NULL;
static jmethodID g_on_unit_nuke_flag = NULL;
static jmethodID g_on_unit_cities_flag = NULL;
static jmethodID g_on_ruleset_tech = NULL;
static jmethodID g_on_ruleset_government = NULL;
static jmethodID g_on_ruleset_style = NULL;
static jmethodID g_on_ruleset_nation = NULL;
static jmethodID g_on_nation_availability = NULL;
static jmethodID g_on_city_name_suggestion = NULL;
static jmethodID g_on_research_info = NULL;
static jmethodID g_on_diplstate = NULL;
static jmethodID g_on_player_info = NULL;
static jmethodID g_on_player_removed = NULL;
static jmethodID g_on_city_info = NULL;
static jmethodID g_on_unit_info = NULL;
static jmethodID g_on_unit_removed = NULL;
static jmethodID g_on_city_removed = NULL;
static jmethodID g_on_chat_msg = NULL;
static jmethodID g_on_disconnected = NULL;

static pthread_mutex_t g_conn_mutex = PTHREAD_MUTEX_INITIALIZER;
static pthread_once_t g_init_once = PTHREAD_ONCE_INIT;
static pthread_t g_reader_thread;
static int g_reader_thread_active = 0;
static volatile int g_reader_running = 0;

static struct connection g_conn;
static int g_my_conn_id = -1;
static int g_my_player_num = -1;
static int g_ruleset_initialized = 0;
static int g_map_xsize = 0;
static int g_map_ysize = 0;
static int g_topology_id = 0;
static int g_wrap_id = 1;
static int g_have_map_info = 0;
static int g_cur_turn = 0;
static int g_cur_year = -4000;
static int g_foodbox = 10;

/* Cached ruleset lookup tables for mapping packet fields cleanly to Kotlin */
#define MAX_CACHED_ITEMS 512
static char g_nation_names[MAX_CACHED_ITEMS][MAX_LEN_NAME];
static int g_unit_costs[MAX_CACHED_ITEMS];
static int g_bldg_costs[MAX_CACHED_ITEMS];
static int g_unit_tiles[MAX_CACHED_ITEMS * 16]; /* (unsigned int)id % (MAX_CACHED_ITEMS * 16) */

/* Extra mask mapping from PACKET_RULESET_EXTRA */
static int g_extra_bit[MAX_EXTRA_TYPES];
static int g_road_extra_id = -1;
static int g_irr_extra_id = -1;
static int g_mine_extra_id = -1;
static int g_fortress_extra_id = -1;
static int g_airbase_extra_id = -1;

/* Research info cache keyed by research/player id */
static int g_researching[MAX_NUM_PLAYER_SLOTS];
static int g_bulbs[MAX_NUM_PLAYER_SLOTS];
static int g_tech_cost[MAX_NUM_PLAYER_SLOTS];
static int g_nuclear_utflag_id = -1;
static int g_cities_utflag_id = -1;

/* Called with g_conn_mutex already held by caller (e.g., packets.c / connection.c) */
static void client_conn_close_callback(struct connection *pconn) {
    if (pconn && pconn->used) {
        connection_common_close(pconn);
    }
}

static void init_freeciv_common_once(void) {
    signal(SIGPIPE, SIG_IGN);
    i_am_client();
    init_character_encodings(FC_DEFAULT_DATA_ENCODING, FALSE);
    libfreeciv_init(FALSE);
    init_our_capability();
    fc_init_network();
    connections_set_close_callback(client_conn_close_callback);
}

static void ensure_freeciv_common_init(void) {
    pthread_once(&g_init_once, init_freeciv_common_once);
}

static void free_ruleset_tables(void) {
    if (g_ruleset_initialized) {
        unit_classes_free();
        techs_free();
        governments_free();
        nations_free();
        unit_types_free();
        improvements_free();
        extras_free();
        terrains_free();
        g_ruleset_initialized = 0;
    }
    g_nuclear_utflag_id = -1;
    g_cities_utflag_id = -1;
}

static void reset_caches(void) {
    g_my_conn_id = -1;
    g_my_player_num = -1;
    free_ruleset_tables();
    g_map_xsize = 0;
    g_map_ysize = 0;
    g_topology_id = 0;
    g_wrap_id = 1;
    g_have_map_info = 0;
    g_cur_turn = 0;
    g_cur_year = -4000;
    g_foodbox = 10;
    memset(g_nation_names, 0, sizeof(g_nation_names));
    for (int i = 0; i < MAX_CACHED_ITEMS; i++) {
        g_unit_costs[i] = 40;
        g_bldg_costs[i] = 60;
    }
    for (int i = 0; i < MAX_CACHED_ITEMS * 16; i++) g_unit_tiles[i] = -1;
    for (int i = 0; i < MAX_EXTRA_TYPES; i++) g_extra_bit[i] = 0;
    g_road_extra_id = -1;
    g_irr_extra_id = -1;
    g_mine_extra_id = -1;
    g_fortress_extra_id = -1;
    g_airbase_extra_id = -1;
    for (int i = 0; i < MAX_NUM_PLAYER_SLOTS; i++) {
        g_researching[i] = -1;
        g_bulbs[i] = 0;
        g_tech_cost[i] = 20;
    }
}

JNIEXPORT jint JNICALL JNI_OnLoad(JavaVM *vm, void *reserved) {
    (void)reserved;
    g_jvm = vm;
    return JNI_VERSION_1_6;
}

static void cache_callbacks(JNIEnv *env, jobject thiz) {
    if (g_client_obj) {
        (*env)->DeleteGlobalRef(env, g_client_obj);
        g_client_obj = NULL;
    }
    g_client_obj = (*env)->NewGlobalRef(env, thiz);

    if (g_client_cls == NULL) {
        jclass local_cls = (*env)->GetObjectClass(env, thiz);
        g_client_cls = (jclass)(*env)->NewGlobalRef(env, local_cls);
        (*env)->DeleteLocalRef(env, local_cls);

        g_on_join_reply = (*env)->GetMethodID(env, g_client_cls, "onJoinReply", "(ZILjava/lang/String;)V");
        g_on_map_info = (*env)->GetMethodID(env, g_client_cls, "onMapInfo", "(IIII)V");
        g_on_game_info = (*env)->GetMethodID(env, g_client_cls, "onGameInfo", "(III)V");
        g_on_game_world_info = (*env)->GetMethodID(env, g_client_cls, "onGameWorldInfo", "([I[I)V");
        g_on_tile_info = (*env)->GetMethodID(env, g_client_cls, "onTileInfo", "(IIIIII[I)V");
        g_on_ruleset_terrain = (*env)->GetMethodID(env, g_client_cls, "onRulesetTerrain", "(ILjava/lang/String;IIIIII[I[I)V");
        g_on_ruleset_terrain_flag = (*env)->GetMethodID(env, g_client_cls, "onRulesetTerrainFlag", "(ILjava/lang/String;)V");
        g_on_ruleset_extra = (*env)->GetMethodID(env, g_client_cls, "onRulesetExtra", "(ILjava/lang/String;)V");
        g_on_ruleset_unit_class = (*env)->GetMethodID(env, g_client_cls, "onRulesetUnitClass", "(ILjava/lang/String;Z)V");
        g_on_ruleset_unit = (*env)->GetMethodID(env, g_client_cls, "onRulesetUnit", "(ILjava/lang/String;IIIIIIIZZZZ[I)V");
        g_on_ruleset_building = (*env)->GetMethodID(env, g_client_cls, "onRulesetBuilding", "(ILjava/lang/String;IIZI[I[ILjava/lang/String;)V");
        g_on_ruleset_effect_info = (*env)->GetMethodID(env, g_client_cls, "onRulesetEffectInfo", "(I[I)V");
        g_on_unit_nuke_flag = (*env)->GetMethodID(env, g_client_cls, "onUnitNukeFlag", "(I)V");
        g_on_unit_cities_flag = (*env)->GetMethodID(env, g_client_cls, "onUnitCitiesFlag", "(I)V");
        g_on_ruleset_tech = (*env)->GetMethodID(env, g_client_cls, "onRulesetTech", "(ILjava/lang/String;III)V");
        g_on_ruleset_government = (*env)->GetMethodID(env, g_client_cls, "onRulesetGovernment", "(ILjava/lang/String;)V");
        g_on_ruleset_style = (*env)->GetMethodID(env, g_client_cls, "onRulesetStyle", "(ILjava/lang/String;Ljava/lang/String;)V");
        g_on_ruleset_nation = (*env)->GetMethodID(env, g_client_cls, "onRulesetNation", "(ILjava/lang/String;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;I[Ljava/lang/String;[ZZI[I)V");
        g_on_nation_availability = (*env)->GetMethodID(env, g_client_cls, "onNationAvailability", "([ZZ)V");
        g_on_city_name_suggestion = (*env)->GetMethodID(env, g_client_cls, "onCityNameSuggestion", "(ILjava/lang/String;)V");
        g_on_research_info = (*env)->GetMethodID(env, g_client_cls, "onResearchInfo", "(IIIILjava/lang/String;)V");
        g_on_diplstate = (*env)->GetMethodID(env, g_client_cls, "onDiplstate", "(III)V");
        g_on_player_info = (*env)->GetMethodID(env, g_client_cls, "onPlayerInfo", "(ILjava/lang/String;Ljava/lang/String;ZZZIIIIIIIIIIZI)V");
        g_on_player_removed = (*env)->GetMethodID(env, g_client_cls, "onPlayerRemoved", "(I)V");
        g_on_city_info = (*env)->GetMethodID(env, g_client_cls, "onCityInfo", "(ILjava/lang/String;IIIIIIIZIIIIIIIIIIZ[I)V");
        g_on_unit_info = (*env)->GetMethodID(env, g_client_cls, "onUnitInfo", "(IIIIIII)V");
        g_on_unit_removed = (*env)->GetMethodID(env, g_client_cls, "onUnitRemoved", "(I)V");
        g_on_city_removed = (*env)->GetMethodID(env, g_client_cls, "onCityRemoved", "(I)V");
        g_on_chat_msg = (*env)->GetMethodID(env, g_client_cls, "onChatMessage", "(Ljava/lang/String;I)V");
        g_on_disconnected = (*env)->GetMethodID(env, g_client_cls, "onDisconnected", "(Ljava/lang/String;)V");
    }
}

static jintArray make_reqs_jint_array(JNIEnv *env, const struct requirement *reqs, int count) {
    if (count < 0) count = 0;
    if (count > MAX_NUM_REQS) count = MAX_NUM_REQS;
    jint buf[MAX_NUM_REQS * 4];
    for (int i = 0; i < count; i++) {
        buf[i * 4 + 0] = (jint)reqs[i].source.kind;
        buf[i * 4 + 1] = (jint)universal_number(&reqs[i].source);
        buf[i * 4 + 2] = (jint)reqs[i].range;
        buf[i * 4 + 3] = (jint)(reqs[i].present ? 1 : 0);
    }
    jintArray arr = (*env)->NewIntArray(env, count * 4);
    if (arr && count > 0) {
        (*env)->SetIntArrayRegion(env, arr, 0, count * 4, buf);
    }
    return arr;
}

static jstring safe_jstring(JNIEnv *env, const char *s) {
    return (*env)->NewStringUTF(env, s ? s : "");
}

static jstring safe_jstring_unqualified(JNIEnv *env, const char *s) {
    if (!s) return (*env)->NewStringUTF(env, "");
    const char *clean = skip_intl_qualifier_prefix(s);
    return (*env)->NewStringUTF(env, clean ? clean : "");
}

static void flush_locked(void) {
    if (g_conn.used) {
        flush_connection_send_buffer_all(&g_conn);
    }
}

static void handle_packet(JNIEnv *env, enum packet_type type, void *pkt) {
    if (!env || !g_client_obj || !pkt) return;

    switch (type) {
    case PACKET_CONN_PING: {
        pthread_mutex_lock(&g_conn_mutex);
        if (g_conn.used) {
            send_packet_conn_pong(&g_conn);
            flush_locked();
        }
        pthread_mutex_unlock(&g_conn_mutex);
        break;
    }
    case PACKET_SERVER_JOIN_REPLY: {
        const struct packet_server_join_reply *p = (const struct packet_server_join_reply *)pkt;
        pthread_mutex_lock(&g_conn_mutex);
        if (p->capability[0] != '\0') {
            conn_set_capability(&g_conn, p->capability);
        }
        if (p->you_can_join) {
            g_my_conn_id = p->conn_id;
            g_conn.established = TRUE;
            g_conn.id = p->conn_id;
            if (g_conn.used) {
                struct packet_client_info cinfo;
                memset(&cinfo, 0, sizeof(cinfo));
                cinfo.gui = GUI_STUB;
                cinfo.emerg_version = 0;
                sz_strlcpy(cinfo.distribution, "Freeciv3D-Android");
                send_packet_client_info(&g_conn, &cinfo);
                flush_locked();
            }
        } else {
            g_conn.id = -1;
        }
        pthread_mutex_unlock(&g_conn_mutex);

        jstring jmsg = safe_jstring(env, p->message);
        (*env)->CallVoidMethod(env, g_client_obj, g_on_join_reply,
                               (jboolean)(p->you_can_join ? JNI_TRUE : JNI_FALSE),
                               (jint)-1, jmsg);
        (*env)->DeleteLocalRef(env, jmsg);
        break;
    }
    case PACKET_CONN_INFO: {
        const struct packet_conn_info *p = (const struct packet_conn_info *)pkt;
        if (p->id == g_my_conn_id && p->established && !p->observer &&
            p->player_num >= 0 && p->player_num < MAX_NUM_PLAYER_SLOTS) {
            g_my_player_num = p->player_num;
            jstring jmsg = safe_jstring(env, "Joined Freeciv 3.2.x server");
            (*env)->CallVoidMethod(env, g_client_obj, g_on_join_reply, JNI_TRUE, (jint)p->player_num, jmsg);
            (*env)->DeleteLocalRef(env, jmsg);
        }
        break;
    }
    case PACKET_RULESET_CONTROL: {
        const struct packet_ruleset_control *p = (const struct packet_ruleset_control *)pkt;
        free_ruleset_tables();
        game.control = *p;
        if (game.control.num_unit_classes > UCL_LAST) {
            game.control.num_unit_classes = UCL_LAST;
        }
        if (game.control.num_unit_types > U_LAST) {
            game.control.num_unit_types = U_LAST;
        }
        if (game.control.num_impr_types > B_LAST) {
            game.control.num_impr_types = B_LAST;
        }
        if (game.control.num_tech_types > A_LAST) {
            game.control.num_tech_types = A_LAST;
        }
        if (game.control.terrain_count > MAX_NUM_TERRAINS) {
            game.control.terrain_count = MAX_NUM_TERRAINS;
        }
        terrains_init();
        extras_init();
        improvements_init();
        techs_init();
        unit_classes_init();
        unit_types_init();
        governments_alloc(game.control.government_count);
        nations_alloc(game.control.nation_count);
        g_ruleset_initialized = 1;
        break;
    }
    case PACKET_MAP_INFO: {
        const struct packet_map_info *p = (const struct packet_map_info *)pkt;
        g_map_xsize = p->xsize;
        g_map_ysize = p->ysize;
        g_topology_id = p->topology_id;
        g_wrap_id = p->wrap_id;
        g_have_map_info = 1;
        (*env)->CallVoidMethod(env, g_client_obj, g_on_map_info,
                               (jint)p->xsize, (jint)p->ysize,
                               (jint)p->topology_id, (jint)p->wrap_id);
        break;
    }
    case PACKET_GAME_INFO: {
        const struct packet_game_info *p = (const struct packet_game_info *)pkt;
        g_cur_turn = p->turn;
        g_cur_year = p->year;
        if (p->foodbox > 0) g_foodbox = p->foodbox;

        /* Forward great wonder ownership and world-known advances */
        int impr_cnt = game.control.num_impr_types;
        if (impr_cnt < 0) impr_cnt = 0;
        if (impr_cnt > B_LAST) impr_cnt = B_LAST;
        jint wonder_buf[B_LAST * 2];
        int w_len = 0;
        for (int i = 0; i < impr_cnt; i++) {
            int owner = p->great_wonder_owners[i];
            if (owner == WONDER_DESTROYED) {
                wonder_buf[w_len++] = i;
                wonder_buf[w_len++] = -2;
            } else if (WONDER_OWNED(owner)) {
                wonder_buf[w_len++] = i;
                wonder_buf[w_len++] = owner;
            }
        }
        jintArray jwonders = (*env)->NewIntArray(env, w_len);
        if (jwonders && w_len > 0) {
            (*env)->SetIntArrayRegion(env, jwonders, 0, w_len, wonder_buf);
        }

        jint tech_buf[A_LAST];
        int t_len = 0;
        for (int i = 0; i < game.control.num_tech_types && i < A_LAST; i++) {
            if (p->global_advances[i]) {
                tech_buf[t_len++] = i;
            }
        }
        jintArray jtechs = (*env)->NewIntArray(env, t_len);
        if (jtechs && t_len > 0) {
            (*env)->SetIntArrayRegion(env, jtechs, 0, t_len, tech_buf);
        }

        if (jwonders && jtechs) {
            (*env)->CallVoidMethod(env, g_client_obj, g_on_game_world_info, jwonders, jtechs);
        }
        if (jwonders) (*env)->DeleteLocalRef(env, jwonders);
        if (jtechs) (*env)->DeleteLocalRef(env, jtechs);

        if (g_have_map_info && p->turn > 0) {
            (*env)->CallVoidMethod(env, g_client_obj, g_on_game_info, (jint)p->turn, (jint)p->year, (jint)p->citymindist);
        }
        break;
    }
    case PACKET_NEW_YEAR: {
        const struct packet_new_year *p = (const struct packet_new_year *)pkt;
        g_cur_turn = p->turn;
        g_cur_year = p->year;
        if (g_have_map_info) {
            (*env)->CallVoidMethod(env, g_client_obj, g_on_game_info, (jint)(p->turn > 0 ? p->turn : 1), (jint)p->year, (jint)-1);
        }
        break;
    }
    case PACKET_START_PHASE:
    case PACKET_BEGIN_TURN: {
        if (g_have_map_info) {
            int turn_val = (g_cur_turn > 0) ? g_cur_turn : 1;
            (*env)->CallVoidMethod(env, g_client_obj, g_on_game_info, (jint)turn_val, (jint)g_cur_year, (jint)-1);
        }
        break;
    }
    case PACKET_RULESET_EXTRA: {
        const struct packet_ruleset_extra *p = (const struct packet_ruleset_extra *)pkt;
        if (p->id >= 0 && p->id < MAX_EXTRA_TYPES) {
            const char *rn = p->rule_name;
            int mask = 0;
            if (strcasecmp(rn, "Road") == 0) { mask = 1; g_road_extra_id = p->id; }
            else if (strcasecmp(rn, "Railroad") == 0 || strcasecmp(rn, "Maglev") == 0) mask = 2;
            else if (strcasecmp(rn, "Irrigation") == 0) { mask = 4; g_irr_extra_id = p->id; }
            else if (strcasecmp(rn, "Mine") == 0 || strcasecmp(rn, "Oil Well") == 0) {
                mask = 8;
                if (g_mine_extra_id < 0 || strcasecmp(rn, "Mine") == 0) g_mine_extra_id = p->id;
            }
            else if (strcasecmp(rn, "River") == 0) mask = 16;
            else if (strcasecmp(rn, "Fortress") == 0 || strcasecmp(rn, "Fort") == 0) {
                mask = 32;
                if (g_fortress_extra_id < 0 || strcasecmp(rn, "Fortress") == 0) g_fortress_extra_id = p->id;
            }
            else if (strcasecmp(rn, "Airbase") == 0 || strcasecmp(rn, "Airstrip") == 0) {
                mask = 64;
                if (g_airbase_extra_id < 0 || strcasecmp(rn, "Airbase") == 0) g_airbase_extra_id = p->id;
            }
            else if (strcasecmp(rn, "Farmland") == 0) mask = 128;
            g_extra_bit[p->id] = mask;

            jstring jextra = safe_jstring_unqualified(env, rn[0] ? rn : p->name);
            (*env)->CallVoidMethod(env, g_client_obj, g_on_ruleset_extra, (jint)p->id, jextra);
            (*env)->DeleteLocalRef(env, jextra);
        }
        break;
    }
    case PACKET_TILE_INFO: {
        const struct packet_tile_info *p = (const struct packet_tile_info *)pkt;
        int extra_mask = 0;
        jint raw_extras[MAX_EXTRA_TYPES];
        int raw_count = 0;
        for (int i = 0; i < MAX_EXTRA_TYPES; i++) {
            if (BV_ISSET(p->extras, i)) {
                raw_extras[raw_count++] = i;
                if (g_extra_bit[i] != 0) {
                    extra_mask |= g_extra_bit[i];
                }
            }
        }
        int known_code = 0;
        if (p->known == TILE_KNOWN_SEEN) known_code = 2;
        else if (p->known == TILE_KNOWN_UNSEEN) known_code = 1;
        jintArray jraw = (*env)->NewIntArray(env, raw_count);
        if (jraw && raw_count > 0) {
            (*env)->SetIntArrayRegion(env, jraw, 0, raw_count, raw_extras);
        }
        int tile_owner = (p->owner >= 0 && p->owner < MAX_NUM_PLAYER_SLOTS)
            ? (int)p->owner : -1;
        if (jraw) {
            (*env)->CallVoidMethod(env, g_client_obj, g_on_tile_info,
                                   (jint)p->tile, (jint)p->terrain, (jint)known_code,
                                   (jint)tile_owner, (jint)-1, (jint)extra_mask, jraw);
            (*env)->DeleteLocalRef(env, jraw);
        }
        break;
    }
    case PACKET_RULESET_TERRAIN_FLAG: {
        const struct packet_ruleset_terrain_flag *p = (const struct packet_ruleset_terrain_flag *)pkt;
        jstring jfname = safe_jstring_unqualified(env, p->name);
        (*env)->CallVoidMethod(env, g_client_obj, g_on_ruleset_terrain_flag, (jint)p->id, jfname);
        (*env)->DeleteLocalRef(env, jfname);
        break;
    }
    case PACKET_RULESET_TERRAIN: {
        const struct packet_ruleset_terrain *p = (const struct packet_ruleset_terrain *)pkt;
        jstring jname = safe_jstring_unqualified(env, p->name[0] ? p->name : p->rule_name);
        jint native_buf[UCL_LAST];
        int native_count = 0;
        for (int i = 0; i < UCL_LAST; i++) {
            if (BV_ISSET(p->native_to, i)) {
                native_buf[native_count++] = i;
            }
        }
        jint flag_buf[TER_USER_LAST + 1];
        int flag_count = 0;
        for (int i = 0; i <= TER_USER_LAST; i++) {
            if (BV_ISSET(p->flags, i)) {
                flag_buf[flag_count++] = i;
            }
        }
        jintArray jnative = (*env)->NewIntArray(env, native_count);
        jintArray jflags = (*env)->NewIntArray(env, flag_count);
        if (jnative && native_count > 0) (*env)->SetIntArrayRegion(env, jnative, 0, native_count, native_buf);
        if (jflags && flag_count > 0) (*env)->SetIntArrayRegion(env, jflags, 0, flag_count, flag_buf);
        if (jnative && jflags) {
            (*env)->CallVoidMethod(env, g_client_obj, g_on_ruleset_terrain,
                                   (jint)p->id, jname,
                                   (jint)p->output[O_FOOD], (jint)p->output[O_SHIELD],
                                   (jint)p->output[O_TRADE], (jint)p->movement_cost, (jint)p->defense_bonus,
                                   (jint)p->tclass, jnative, jflags);
        }
        if (jnative) (*env)->DeleteLocalRef(env, jnative);
        if (jflags) (*env)->DeleteLocalRef(env, jflags);
        (*env)->DeleteLocalRef(env, jname);
        break;
    }
    case PACKET_RULESET_UNIT_CLASS: {
        const struct packet_ruleset_unit_class *p = (const struct packet_ruleset_unit_class *)pkt;
        jstring jname = safe_jstring_unqualified(env, p->name[0] ? p->name : p->rule_name);
        jboolean build_anywhere = BV_ISSET(p->flags, UCF_BUILD_ANYWHERE) ? JNI_TRUE : JNI_FALSE;
        (*env)->CallVoidMethod(env, g_client_obj, g_on_ruleset_unit_class,
                               (jint)p->id, jname, build_anywhere);
        (*env)->DeleteLocalRef(env, jname);
        break;
    }
    case PACKET_RULESET_UNIT_FLAG: {
        const struct packet_ruleset_unit_flag *p = (const struct packet_ruleset_unit_flag *)pkt;
        if (strcasecmp(p->name, "Nuclear") == 0) {
            g_nuclear_utflag_id = p->id;
        } else if (strcasecmp(p->name, "Cities") == 0) {
            g_cities_utflag_id = p->id;
        }
        break;
    }
    case PACKET_RULESET_UNIT: {
        const struct packet_ruleset_unit *p = (const struct packet_ruleset_unit *)pkt;
        if (p->id >= 0 && p->id < MAX_CACHED_ITEMS) {
            g_unit_costs[p->id] = p->build_cost;
        }
        int obs_id = (p->obsoleted_by >= 0 && p->obsoleted_by < game.control.num_unit_types)
            ? p->obsoleted_by : -1;
        jboolean no_build = BV_ISSET(p->flags, UTYF_NOBUILD) ? JNI_TRUE : JNI_FALSE;
        jboolean barb_only = BV_ISSET(p->flags, UTYF_BARBARIAN_ONLY) ? JNI_TRUE : JNI_FALSE;
        jboolean is_unique = BV_ISSET(p->flags, UTYF_UNIQUE) ? JNI_TRUE : JNI_FALSE;
        jboolean req_nuke = (g_nuclear_utflag_id >= 0 && g_nuclear_utflag_id < UTYF_LAST_USER_FLAG + 1 &&
                             BV_ISSET(p->flags, g_nuclear_utflag_id)) ? JNI_TRUE : JNI_FALSE;
        jboolean can_cities = (g_cities_utflag_id >= 0 && g_cities_utflag_id < UTYF_LAST_USER_FLAG + 1 &&
                               BV_ISSET(p->flags, g_cities_utflag_id)) ? JNI_TRUE : JNI_FALSE;
        jstring jname = safe_jstring_unqualified(env, p->name[0] ? p->name : p->rule_name);
        jintArray jreqs = make_reqs_jint_array(env, p->build_reqs, p->build_reqs_count);
        if (jreqs) {
            (*env)->CallVoidMethod(env, g_client_obj, g_on_ruleset_unit,
                                   (jint)p->id, jname,
                                   (jint)p->build_cost, (jint)p->attack_strength,
                                   (jint)p->defense_strength, (jint)p->hp, (jint)p->move_rate,
                                   (jint)obs_id, (jint)p->unit_class_id,
                                   no_build, barb_only, is_unique, req_nuke, jreqs);
            (*env)->DeleteLocalRef(env, jreqs);
        }
        if (can_cities && g_on_unit_cities_flag) {
            (*env)->CallVoidMethod(env, g_client_obj, g_on_unit_cities_flag, (jint)p->id);
        }
        (*env)->DeleteLocalRef(env, jname);
        break;
    }
    case PACKET_RULESET_BUILDING: {
        const struct packet_ruleset_building *p = (const struct packet_ruleset_building *)pkt;
        if (p->id >= 0 && p->id < MAX_CACHED_ITEMS) {
            g_bldg_costs[p->id] = p->build_cost;
        }
        jstring jname = safe_jstring_unqualified(env, p->name[0] ? p->name : p->rule_name);
        jstring jhelp = safe_jstring(env, p->helptext);
        jboolean is_wonder = (p->genus == IG_GREAT_WONDER || p->genus == IG_SMALL_WONDER) ? JNI_TRUE : JNI_FALSE;
        jintArray jreqs = make_reqs_jint_array(env, p->reqs, p->reqs_count);
        jintArray jobs = make_reqs_jint_array(env, p->obs_reqs, p->obs_count);
        if (jreqs && jobs) {
            (*env)->CallVoidMethod(env, g_client_obj, g_on_ruleset_building,
                                   (jint)p->id, jname, (jint)p->build_cost, (jint)p->upkeep,
                                   is_wonder, (jint)p->genus, jreqs, jobs, jhelp);
        }
        if (jreqs) (*env)->DeleteLocalRef(env, jreqs);
        if (jobs) (*env)->DeleteLocalRef(env, jobs);
        (*env)->DeleteLocalRef(env, jhelp);
        (*env)->DeleteLocalRef(env, jname);
        break;
    }
    case PACKET_RULESET_EFFECT: {
        const struct packet_ruleset_effect *p = (const struct packet_ruleset_effect *)pkt;
        if (p->effect_type == EFT_ENABLE_NUKE ||
            p->effect_type == EFT_ENABLE_SPACE ||
            p->effect_type == EFT_SS_STRUCTURAL ||
            p->effect_type == EFT_SS_COMPONENT ||
            p->effect_type == EFT_SS_MODULE) {
            jintArray jreqs = make_reqs_jint_array(env, p->reqs, p->reqs_count);
            if (jreqs) {
                (*env)->CallVoidMethod(env, g_client_obj, g_on_ruleset_effect_info,
                                       (jint)p->effect_type, jreqs);
                (*env)->DeleteLocalRef(env, jreqs);
            }
        }
        break;
    }
    case PACKET_RULESET_ACTION_ENABLER: {
        const struct packet_ruleset_action_enabler *p = (const struct packet_ruleset_action_enabler *)pkt;
        if (p->enabled_action == ACTION_NUKE ||
            p->enabled_action == ACTION_NUKE_CITY ||
            p->enabled_action == ACTION_NUKE_UNITS) {
            for (int i = 0; i < p->actor_reqs_count && i < MAX_NUM_REQS; i++) {
                if (p->actor_reqs[i].present && p->actor_reqs[i].source.kind == VUT_UTYPE) {
                    int uid = universal_number(&p->actor_reqs[i].source);
                    if (uid >= 0) {
                        (*env)->CallVoidMethod(env, g_client_obj, g_on_unit_nuke_flag, (jint)uid);
                    }
                }
            }
        } else if (p->enabled_action == ACTION_FOUND_CITY && g_on_unit_cities_flag) {
            for (int i = 0; i < p->actor_reqs_count && i < MAX_NUM_REQS; i++) {
                if (p->actor_reqs[i].present && p->actor_reqs[i].source.kind == VUT_UTYPE) {
                    int uid = universal_number(&p->actor_reqs[i].source);
                    if (uid >= 0) {
                        (*env)->CallVoidMethod(env, g_client_obj, g_on_unit_cities_flag, (jint)uid);
                    }
                } else if (p->actor_reqs[i].present && p->actor_reqs[i].source.kind == VUT_UTFLAG && g_cities_utflag_id < 0) {
                    int fid = universal_number(&p->actor_reqs[i].source);
                    if (fid >= 0) {
                        g_cities_utflag_id = fid;
                    }
                }
            }
        }
        break;
    }
    case PACKET_RULESET_TECH: {
        const struct packet_ruleset_tech *p = (const struct packet_ruleset_tech *)pkt;
        int req1 = -1, req2 = -1;
        for (int i = 0; i < p->research_reqs_count && i < MAX_NUM_REQS; i++) {
            if (p->research_reqs[i].source.kind == VUT_ADVANCE && p->research_reqs[i].present) {
                int adv_id = p->research_reqs[i].source.value.advance
                    ? advance_number(p->research_reqs[i].source.value.advance)
                    : -1;
                if (adv_id > 0) {
                    if (req1 < 0) req1 = adv_id;
                    else if (req2 < 0) req2 = adv_id;
                }
            }
        }
        int tech_cost = (p->cost > 0.0f) ? (int)p->cost : 20;
        jstring jname = safe_jstring_unqualified(env, p->name[0] ? p->name : p->rule_name);
        (*env)->CallVoidMethod(env, g_client_obj, g_on_ruleset_tech,
                               (jint)p->id, jname, (jint)req1, (jint)req2, (jint)tech_cost);
        (*env)->DeleteLocalRef(env, jname);
        break;
    }
    case PACKET_RULESET_GOVERNMENT: {
        const struct packet_ruleset_government *p = (const struct packet_ruleset_government *)pkt;
        if (g_on_ruleset_government) {
            jstring jname = safe_jstring_unqualified(env, p->name[0] ? p->name : p->rule_name);
            (*env)->CallVoidMethod(env, g_client_obj, g_on_ruleset_government, (jint)p->id, jname);
            (*env)->DeleteLocalRef(env, jname);
        }
        break;
    }
    case PACKET_RULESET_STYLE: {
        const struct packet_ruleset_style *p = (const struct packet_ruleset_style *)pkt;
        if (g_on_ruleset_style) {
            jstring jname = safe_jstring_unqualified(env, p->name[0] ? p->name : p->rule_name);
            jstring jrule = safe_jstring_unqualified(env, p->rule_name[0] ? p->rule_name : p->name);
            (*env)->CallVoidMethod(env, g_client_obj, g_on_ruleset_style, (jint)p->id, jname, jrule);
            (*env)->DeleteLocalRef(env, jname);
            (*env)->DeleteLocalRef(env, jrule);
        }
        break;
    }
    case PACKET_RULESET_NATION: {
        const struct packet_ruleset_nation *p = (const struct packet_ruleset_nation *)pkt;
        if (p->id >= 0 && p->id < MAX_CACHED_ITEMS) {
            const char *raw_nat = p->adjective[0] ? p->adjective : p->rule_name;
            sz_strlcpy(g_nation_names[p->id], skip_intl_qualifier_prefix(raw_nat));
        }
        if (g_on_ruleset_nation) {
            int lcount = p->leader_count;
            if (lcount < 0) lcount = 0;
            if (lcount > MAX_NUM_LEADERS) lcount = MAX_NUM_LEADERS;
            int scount = p->nsets;
            if (scount < 0) scount = 0;
            if (scount > MAX_NUM_NATION_SETS) scount = MAX_NUM_NATION_SETS;

            jclass str_cls = (*env)->FindClass(env, "java/lang/String");
            jobjectArray jleaders = (*env)->NewObjectArray(env, lcount, str_cls, NULL);
            jbooleanArray jmales = (*env)->NewBooleanArray(env, lcount);
            jboolean male_buf[MAX_NUM_LEADERS];
            for (int i = 0; i < lcount; i++) {
                jstring jld = safe_jstring_unqualified(env, p->leader_name[i]);
                (*env)->SetObjectArrayElement(env, jleaders, i, jld);
                (*env)->DeleteLocalRef(env, jld);
                male_buf[i] = p->leader_is_male[i] ? JNI_TRUE : JNI_FALSE;
            }
            if (jmales && lcount > 0) {
                (*env)->SetBooleanArrayRegion(env, jmales, 0, lcount, male_buf);
            }

            jint set_buf[MAX_NUM_NATION_SETS];
            for (int i = 0; i < scount; i++) {
                set_buf[i] = (jint)p->sets[i];
            }
            jintArray jsets = (*env)->NewIntArray(env, scount);
            if (jsets && scount > 0) {
                (*env)->SetIntArrayRegion(env, jsets, 0, scount, set_buf);
            }

            jstring jrule = safe_jstring_unqualified(env, p->rule_name);
            jstring jadj = safe_jstring_unqualified(env, p->adjective[0] ? p->adjective : p->rule_name);
            jstring jplural = safe_jstring_unqualified(env, p->noun_plural[0] ? p->noun_plural : p->rule_name);
            jstring jgfx = safe_jstring(env, p->graphic_str);

            if (jleaders && jmales && jsets) {
                (*env)->CallVoidMethod(
                    env, g_client_obj, g_on_ruleset_nation,
                    (jint)p->id, jrule, jadj, jplural, jgfx, (jint)p->style,
                    jleaders, jmales,
                    (jboolean)(p->is_playable ? JNI_TRUE : JNI_FALSE),
                    (jint)p->barbarian_type, jsets
                );
            }
            if (str_cls) (*env)->DeleteLocalRef(env, str_cls);
            if (jleaders) (*env)->DeleteLocalRef(env, jleaders);
            if (jmales) (*env)->DeleteLocalRef(env, jmales);
            if (jsets) (*env)->DeleteLocalRef(env, jsets);
            (*env)->DeleteLocalRef(env, jrule);
            (*env)->DeleteLocalRef(env, jadj);
            (*env)->DeleteLocalRef(env, jplural);
            (*env)->DeleteLocalRef(env, jgfx);
        }
        break;
    }
    case PACKET_NATION_AVAILABILITY: {
        const struct packet_nation_availability *p = (const struct packet_nation_availability *)pkt;
        if (g_on_nation_availability) {
            int ncnt = p->ncount;
            if (ncnt < 0) ncnt = 0;
            if (ncnt > MAX_NUM_NATIONS) ncnt = MAX_NUM_NATIONS;
            jbooleanArray jpick = (*env)->NewBooleanArray(env, ncnt);
            if (jpick) {
                jboolean buf[MAX_NUM_NATIONS];
                for (int i = 0; i < ncnt; i++) {
                    buf[i] = p->is_pickable[i] ? JNI_TRUE : JNI_FALSE;
                }
                if (ncnt > 0) {
                    (*env)->SetBooleanArrayRegion(env, jpick, 0, ncnt, buf);
                }
                (*env)->CallVoidMethod(
                    env, g_client_obj, g_on_nation_availability,
                    jpick, (jboolean)(p->nationset_change ? JNI_TRUE : JNI_FALSE)
                );
                (*env)->DeleteLocalRef(env, jpick);
            }
        }
        break;
    }
    case PACKET_CITY_NAME_SUGGESTION_INFO: {
        const struct packet_city_name_suggestion_info *p = (const struct packet_city_name_suggestion_info *)pkt;
        if (g_on_city_name_suggestion) {
            jstring jname = safe_jstring_unqualified(env, p->name);
            (*env)->CallVoidMethod(env, g_client_obj, g_on_city_name_suggestion, (jint)p->unit_id, jname);
            (*env)->DeleteLocalRef(env, jname);
        }
        break;
    }
    case PACKET_RESEARCH_INFO: {
        const struct packet_research_info *p = (const struct packet_research_info *)pkt;
        int cost = p->researching_cost > 0 ? p->researching_cost : 20;
        if (p->id >= 0 && p->id < MAX_NUM_PLAYER_SLOTS) {
            g_researching[p->id] = p->researching;
            g_bulbs[p->id] = p->bulbs_researched;
            g_tech_cost[p->id] = cost;
        }
        jstring jinv = safe_jstring(env, p->inventions);
        (*env)->CallVoidMethod(env, g_client_obj, g_on_research_info,
                               (jint)p->id, (jint)p->researching,
                               (jint)p->bulbs_researched, (jint)cost, jinv);
        (*env)->DeleteLocalRef(env, jinv);
        break;
    }
    case PACKET_PLAYER_DIPLSTATE: {
        const struct packet_player_diplstate *p = (const struct packet_player_diplstate *)pkt;
        (*env)->CallVoidMethod(env, g_client_obj, g_on_diplstate,
                               (jint)p->plr1, (jint)p->plr2, (jint)p->type);
        break;
    }
    case PACKET_PLAYER_INFO: {
        const struct packet_player_info *p = (const struct packet_player_info *)pkt;
        const char *nat = (p->nation >= 0 && p->nation < MAX_CACHED_ITEMS && g_nation_names[p->nation][0])
                          ? g_nation_names[p->nation] : "Random";
        int r_id = (p->playerno >= 0 && p->playerno < MAX_NUM_PLAYER_SLOTS) ? p->playerno : 0;
        jstring jname = safe_jstring_unqualified(env, p->name);
        jstring jnat = safe_jstring_unqualified(env, nat);
        jboolean is_human = (p->ai_skill_level == 0) ? JNI_TRUE : JNI_FALSE;
        jboolean is_barbarian = (p->barbarian_type != NOT_A_BARBARIAN) ? JNI_TRUE : JNI_FALSE;
        (*env)->CallVoidMethod(env, g_client_obj, g_on_player_info,
                               (jint)p->playerno, jname, jnat,
                               is_human,
                               (jboolean)(p->is_alive ? JNI_TRUE : JNI_FALSE),
                               (jboolean)(p->is_ready ? JNI_TRUE : JNI_FALSE),
                               (jint)p->gold, (jint)p->tax, (jint)p->science, (jint)p->luxury,
                               (jint)g_researching[r_id], (jint)g_bulbs[r_id],
                               (jint)g_tech_cost[r_id], (jint)p->score,
                               (jint)p->government, (jint)p->nation, is_barbarian,
                               (jint)p->style);
        (*env)->DeleteLocalRef(env, jname);
        (*env)->DeleteLocalRef(env, jnat);
        break;
    }
    case PACKET_PLAYER_REMOVE: {
        const struct packet_player_remove *p = (const struct packet_player_remove *)pkt;
        (*env)->CallVoidMethod(env, g_client_obj, g_on_player_removed, (jint)p->playerno);
        break;
    }
    case PACKET_CITY_INFO: {
        const struct packet_city_info *p = (const struct packet_city_info *)pkt;
        jstring jname = safe_jstring_unqualified(env, p->name);
        jboolean prod_is_unit = (p->production_kind == VUT_UTYPE) ? JNI_TRUE : JNI_FALSE;
        int pcost = 40;
        if (p->production_kind == VUT_UTYPE && p->production_value >= 0 && p->production_value < MAX_CACHED_ITEMS) {
            pcost = g_unit_costs[p->production_value];
        } else if (p->production_value >= 0 && p->production_value < MAX_CACHED_ITEMS) {
            pcost = g_bldg_costs[p->production_value];
        }
        int food_need = (p->size + 1) * g_foodbox;
        jint bldg_buf[B_LAST];
        int bldg_count = 0;
        int impr_limit = game.control.num_impr_types > 0 ? game.control.num_impr_types : B_LAST;
        if (impr_limit > B_LAST) impr_limit = B_LAST;
        for (int i = 0; i < impr_limit; i++) {
            if (BV_ISSET(p->improvements, i)) {
                bldg_buf[bldg_count++] = i;
            }
        }
        jintArray jbldgs = (*env)->NewIntArray(env, bldg_count);
        if (jbldgs && bldg_count > 0) {
            (*env)->SetIntArrayRegion(env, jbldgs, 0, bldg_count, bldg_buf);
        }
        if (jbldgs) {
            (*env)->CallVoidMethod(env, g_client_obj, g_on_city_info,
                                   (jint)p->id, jname, (jint)p->owner, (jint)p->tile, (jint)p->size,
                                   (jint)p->food_stock, (jint)food_need,
                                   (jint)p->shield_stock, (jint)pcost,
                                   prod_is_unit, (jint)p->production_value,
                                   (jint)p->surplus[O_FOOD], (jint)p->surplus[O_SHIELD], (jint)p->prod[O_TRADE],
                                   (jint)p->prod[O_GOLD], (jint)p->prod[O_SCIENCE], (jint)p->prod[O_LUXURY],
                                   (jint)p->ppl_happy[FEELING_FINAL], (jint)p->ppl_content[FEELING_FINAL],
                                   (jint)p->ppl_unhappy[FEELING_FINAL],
                                   JNI_FALSE, jbldgs);
            (*env)->DeleteLocalRef(env, jbldgs);
        }
        (*env)->DeleteLocalRef(env, jname);
        break;
    }
    case PACKET_CITY_SHORT_INFO: {
        const struct packet_city_short_info *p = (const struct packet_city_short_info *)pkt;
        jstring jname = safe_jstring_unqualified(env, p->name);
        jint bldg_buf[B_LAST];
        int bldg_count = 0;
        int impr_limit = game.control.num_impr_types > 0 ? game.control.num_impr_types : B_LAST;
        if (impr_limit > B_LAST) impr_limit = B_LAST;
        for (int i = 0; i < impr_limit; i++) {
            if (BV_ISSET(p->improvements, i)) {
                bldg_buf[bldg_count++] = i;
            }
        }
        jintArray jbldgs = (*env)->NewIntArray(env, bldg_count);
        if (jbldgs && bldg_count > 0) {
            (*env)->SetIntArrayRegion(env, jbldgs, 0, bldg_count, bldg_buf);
        }
        if (jbldgs) {
            (*env)->CallVoidMethod(env, g_client_obj, g_on_city_info,
                                   (jint)p->id, jname, (jint)p->owner, (jint)p->tile, (jint)p->size,
                                   (jint)0, (jint)20, (jint)0, (jint)40,
                                   JNI_TRUE, (jint)0, (jint)0, (jint)0, (jint)0,
                                   (jint)0, (jint)0, (jint)0,
                                   (jint)0, (jint)p->size, (jint)0,
                                   JNI_TRUE, jbldgs);
            (*env)->DeleteLocalRef(env, jbldgs);
        }
        (*env)->DeleteLocalRef(env, jname);
        break;
    }
    case PACKET_UNIT_INFO: {
        const struct packet_unit_info *p = (const struct packet_unit_info *)pkt;
        g_unit_tiles[((unsigned int)p->id) % (MAX_CACHED_ITEMS * 16)] = p->tile;
        int eff_activity = (int)p->activity;
        if (eff_activity == ACTIVITY_IDLE) {
            if (p->ssa_controller == SSA_AUTOEXPLORE) {
                eff_activity = ACTIVITY_EXPLORE;
            } else if (p->ssa_controller == SSA_AUTOSETTLER) {
                eff_activity = 16; /* Client-side Auto-Worker/Settler sentinel */
            }
        }
        (*env)->CallVoidMethod(env, g_client_obj, g_on_unit_info,
                               (jint)p->id, (jint)p->owner, (jint)p->type,
                               (jint)p->tile, (jint)p->hp, (jint)p->movesleft, (jint)eff_activity);
        break;
    }
    case PACKET_UNIT_SHORT_INFO: {
        const struct packet_unit_short_info *p = (const struct packet_unit_short_info *)pkt;
        g_unit_tiles[((unsigned int)p->id) % (MAX_CACHED_ITEMS * 16)] = p->tile;
        (*env)->CallVoidMethod(env, g_client_obj, g_on_unit_info,
                               (jint)p->id, (jint)p->owner, (jint)p->type,
                               (jint)p->tile, (jint)p->hp, (jint)0, (jint)0);
        break;
    }
    case PACKET_UNIT_REMOVE: {
        const struct packet_unit_remove *p = (const struct packet_unit_remove *)pkt;
        (*env)->CallVoidMethod(env, g_client_obj, g_on_unit_removed, (jint)p->unit_id);
        break;
    }
    case PACKET_CITY_REMOVE: {
        const struct packet_city_remove *p = (const struct packet_city_remove *)pkt;
        (*env)->CallVoidMethod(env, g_client_obj, g_on_city_removed, (jint)p->city_id);
        break;
    }
    case PACKET_CHAT_MSG:
    case PACKET_EARLY_CHAT_MSG: {
        const struct packet_chat_msg *p = (const struct packet_chat_msg *)pkt;
        jstring jmsg = safe_jstring(env, p->message);
        (*env)->CallVoidMethod(env, g_client_obj, g_on_chat_msg, jmsg, (jint)p->tile);
        (*env)->DeleteLocalRef(env, jmsg);
        break;
    }
    default:
        break;
    }

    if ((*env)->ExceptionCheck(env)) {
        (*env)->ExceptionClear(env);
    }
}

static void *reader_thread_fn(void *arg) {
    (void)arg;
    pthread_setname_np(pthread_self(), "FreecivClient");
    JNIEnv *env = NULL;
    int attached = 0;
    if (g_jvm && (*g_jvm)->AttachCurrentThread(g_jvm, &env, NULL) == JNI_OK) {
        attached = 1;
    }

    char reason[256] = "Disconnected from server";
    while (g_reader_running) {
        pthread_mutex_lock(&g_conn_mutex);
        int used = g_conn.used;
        int sock = g_conn.sock;
        if (used && g_conn.send_buffer && g_conn.send_buffer->ndata > 0) {
            flush_connection_send_buffer_all(&g_conn);
        }
        pthread_mutex_unlock(&g_conn_mutex);

        if (!used || sock < 0) break;

        fd_set readfs;
        FC_FD_ZERO(&readfs);
        FD_SET(sock, &readfs);
        fc_timeval tv;
        tv.tv_sec = 0;
        tv.tv_usec = 50000; /* 50ms */

        int n = fc_select(sock + 1, &readfs, NULL, NULL, &tv);
        if (n < 0) {
            if (errno == EINTR) continue;
            snprintf(reason, sizeof(reason), "Socket error: %s", strerror(errno));
            break;
        }
        if (n == 0) continue;

        pthread_mutex_lock(&g_conn_mutex);
        if (!g_conn.used) {
            pthread_mutex_unlock(&g_conn_mutex);
            break;
        }
        int nb = read_socket_data(g_conn.sock, g_conn.buffer);
        if (nb < 0) {
            snprintf(reason, sizeof(reason), (nb == -2) ? "Server closed connection" : "Network read error");
            connection_common_close(&g_conn);
            pthread_mutex_unlock(&g_conn_mutex);
            break;
        }
        while (g_conn.used) {
            enum packet_type ptype;
            void *pkt = get_packet_from_connection(&g_conn, &ptype, FALSE);
            if (!pkt) break;
            pthread_mutex_unlock(&g_conn_mutex);
            handle_packet(env, ptype, pkt);
            free(pkt);
            pthread_mutex_lock(&g_conn_mutex);
        }
        pthread_mutex_unlock(&g_conn_mutex);
    }

    if (g_reader_running && env && g_client_obj && g_on_disconnected) {
        jstring jreason = safe_jstring(env, reason);
        (*env)->CallVoidMethod(env, g_client_obj, g_on_disconnected, jreason);
        if ((*env)->ExceptionCheck(env)) (*env)->ExceptionClear(env);
        (*env)->DeleteLocalRef(env, jreason);
    }
    g_reader_running = 0;

    if (attached && g_jvm) {
        (*g_jvm)->DetachCurrentThread(g_jvm);
    }
    return NULL;
}

static void stop_reader_and_close(void) {
    g_reader_running = 0;
    pthread_mutex_lock(&g_conn_mutex);
    if (g_conn.used && g_conn.sock >= 0) {
        shutdown(g_conn.sock, SHUT_RDWR);
    }
    pthread_mutex_unlock(&g_conn_mutex);

    if (g_reader_thread_active) {
        if (!pthread_equal(pthread_self(), g_reader_thread)) {
            pthread_join(g_reader_thread, NULL);
        }
        g_reader_thread_active = 0;
    }

    pthread_mutex_lock(&g_conn_mutex);
    if (g_conn.used) {
        connection_common_close(&g_conn);
    }
    pthread_mutex_unlock(&g_conn_mutex);
}

JNIEXPORT jboolean JNICALL
Java_com_example_freeciv_net_StandardTcpClient_nativeConnect(
    JNIEnv *env, jobject thiz, jstring jHost, jint port, jstring jPlayerName
) {
    ensure_freeciv_common_init();
    stop_reader_and_close();
    cache_callbacks(env, thiz);

    const char *host_c = (*env)->GetStringUTFChars(env, jHost, NULL);
    const char *name_c = (*env)->GetStringUTFChars(env, jPlayerName, NULL);
    char host_buf[256];
    char name_buf[64];
    snprintf(host_buf, sizeof(host_buf), "%s", host_c ? host_c : "127.0.0.1");
    snprintf(name_buf, sizeof(name_buf), "%s", (name_c && name_c[0]) ? name_c : "Player");
    (*env)->ReleaseStringUTFChars(env, jHost, host_c);
    (*env)->ReleaseStringUTFChars(env, jPlayerName, name_c);

    struct fc_sockaddr_list *list = net_lookup_service(host_buf, (int)port, FC_ADDR_ANY);
    if (!list || fc_sockaddr_list_size(list) <= 0) {
        if (list) fc_sockaddr_list_destroy(list);
        ALOGE("Lookup failed for %s:%d", host_buf, (int)port);
        return JNI_FALSE;
    }

    int sock = -1;
    fc_sockaddr_list_iterate(list, paddr) {
        sock = socket(paddr->saddr.sa_family, SOCK_STREAM, 0);
        if (sock < 0) continue;
        if (fc_connect(sock, &paddr->saddr, sockaddr_size(paddr)) == 0) {
            break;
        }
        fc_closesocket(sock);
        sock = -1;
    } fc_sockaddr_list_iterate_end;
    fc_sockaddr_list_destroy(list);

    if (sock < 0) {
        ALOGE("TCP connect failed to %s:%d", host_buf, (int)port);
        return JNI_FALSE;
    }

    pthread_mutex_lock(&g_conn_mutex);
    reset_caches();
    connection_common_init(&g_conn);
    g_conn.sock = sock;
    g_conn.client.last_request_id_used = 0;
    g_conn.client.last_processed_request_id_seen = 0;
    g_conn.client.request_id_of_currently_handled_packet = 0;

    struct packet_server_join_req req;
    memset(&req, 0, sizeof(req));
    req.major_version = MAJOR_VERSION;
    req.minor_version = MINOR_VERSION;
    req.patch_version = PATCH_VERSION;
    sz_strlcpy(req.version_label, VERSION_LABEL);
    sz_strlcpy(req.capability, our_capability);
    sz_strlcpy(req.username, name_buf);
    send_packet_server_join_req(&g_conn, &req);
    flush_locked();
    pthread_mutex_unlock(&g_conn_mutex);

    g_reader_running = 1;
    if (pthread_create(&g_reader_thread, NULL, reader_thread_fn, NULL) != 0) {
        g_reader_running = 0;
        pthread_mutex_lock(&g_conn_mutex);
        connection_common_close(&g_conn);
        pthread_mutex_unlock(&g_conn_mutex);
        return JNI_FALSE;
    }
    g_reader_thread_active = 1;
    return JNI_TRUE;
}

JNIEXPORT void JNICALL
Java_com_example_freeciv_net_StandardTcpClient_nativeDisconnect(JNIEnv *env, jobject thiz) {
    (void)env;
    (void)thiz;
    stop_reader_and_close();
}

JNIEXPORT void JNICALL
Java_com_example_freeciv_net_StandardTcpClient_nativeSendChat(
    JNIEnv *env, jobject thiz, jstring jMsg
) {
    (void)thiz;
    const char *msg = (*env)->GetStringUTFChars(env, jMsg, NULL);
    if (!msg) return;
    pthread_mutex_lock(&g_conn_mutex);
    if (g_conn.used) {
        struct packet_chat_msg_req req;
        memset(&req, 0, sizeof(req));
        sz_strlcpy(req.message, msg);
        send_packet_chat_msg_req(&g_conn, &req);
        flush_locked();
    }
    pthread_mutex_unlock(&g_conn_mutex);
    (*env)->ReleaseStringUTFChars(env, jMsg, msg);
}

JNIEXPORT void JNICALL
Java_com_example_freeciv_net_StandardTcpClient_nativeSendReady(
    JNIEnv *env, jobject thiz, jint playerNo, jboolean ready
) {
    (void)env;
    (void)thiz;
    pthread_mutex_lock(&g_conn_mutex);
    int target_player = (playerNo >= 0) ? (int)playerNo : g_my_player_num;
    if (g_conn.used && target_player >= 0) {
        struct packet_player_ready pkt;
        pkt.player_no = target_player;
        pkt.is_ready = (ready == JNI_TRUE);
        send_packet_player_ready(&g_conn, &pkt);
        flush_locked();
    }
    pthread_mutex_unlock(&g_conn_mutex);
}

static void native_to_map_coords(int nat_x, int nat_y, int xsize, int topo_id, int *mx, int *my) {
    if (topo_id & (TF_ISO | TF_HEX)) {
        int odd = (nat_y & 1);
        *mx = ((nat_y + odd) / 2) + nat_x;
        *my = nat_y - *mx + xsize;
    } else {
        *mx = nat_x;
        *my = nat_y;
    }
}

static void map_to_native_coords(int map_x, int map_y, int xsize, int topo_id, int *nx, int *ny) {
    if (topo_id & (TF_ISO | TF_HEX)) {
        int py = map_x + map_y - xsize;
        int odd = (py & 1);
        *ny = py;
        *nx = (2 * map_x - py - odd) / 2;
    } else {
        *nx = map_x;
        *ny = map_y;
    }
}

static enum direction8 step_dir_from_delta(int dx, int dy) {
    if (dx < 0 && dy < 0) return DIR8_NORTHWEST;
    if (dx == 0 && dy < 0) return DIR8_NORTH;
    if (dx > 0 && dy < 0) return DIR8_NORTHEAST;
    if (dx < 0 && dy == 0) return DIR8_WEST;
    if (dx > 0 && dy == 0) return DIR8_EAST;
    if (dx < 0 && dy > 0) return DIR8_SOUTHWEST;
    if (dx == 0 && dy > 0) return DIR8_SOUTH;
    return DIR8_SOUTHEAST;
}

JNIEXPORT void JNICALL
Java_com_example_freeciv_net_StandardTcpClient_nativeSendUnitMove(
    JNIEnv *env, jobject thiz, jint unitId, jint destTile
) {
    (void)env;
    (void)thiz;
    pthread_mutex_lock(&g_conn_mutex);
    if (g_conn.used && g_map_xsize > 0 && g_map_ysize > 0) {
        int src = g_unit_tiles[((unsigned int)unitId) % (MAX_CACHED_ITEMS * 16)];
        if (src >= 0 && destTile >= 0 && destTile != src) {
            int snx = src % g_map_xsize, sny = src / g_map_xsize;
            int dnx = ((int)destTile) % g_map_xsize, dny = ((int)destTile) / g_map_xsize;
            int smx, smy;
            native_to_map_coords(snx, sny, g_map_xsize, g_topology_id, &smx, &smy);

            int best_dmx = 0, best_dmy = 0;
            int best_dist2 = 0x7fffffff;
            int min_wx = (g_wrap_id & WRAP_X) ? -1 : 0;
            int max_wx = (g_wrap_id & WRAP_X) ? 1 : 0;
            int min_wy = (g_wrap_id & WRAP_Y) ? -1 : 0;
            int max_wy = (g_wrap_id & WRAP_Y) ? 1 : 0;
            for (int wy = min_wy; wy <= max_wy; wy++) {
                for (int wx = min_wx; wx <= max_wx; wx++) {
                    int cand_mx, cand_my;
                    native_to_map_coords(dnx + wx * g_map_xsize, dny + wy * g_map_ysize,
                                         g_map_xsize, g_topology_id, &cand_mx, &cand_my);
                    int cdx = cand_mx - smx;
                    int cdy = cand_my - smy;
                    int dist2 = cdx * cdx + cdy * cdy;
                    if (dist2 < best_dist2) {
                        best_dist2 = dist2;
                        best_dmx = cdx;
                        best_dmy = cdy;
                    }
                }
            }

            int dx = (best_dmx > 0) ? 1 : (best_dmx < 0 ? -1 : 0);
            int dy = (best_dmy > 0) ? 1 : (best_dmy < 0 ? -1 : 0);
            if (g_topology_id & TF_HEX) {
                if ((g_topology_id & TF_ISO) && ((dx > 0 && dy < 0) || (dx < 0 && dy > 0))) {
                    /* NORTHEAST/SOUTHWEST invalid in iso-hex; pick cardinal axis */
                    if (abs(best_dmx) >= abs(best_dmy)) dy = 0; else dx = 0;
                } else if (!(g_topology_id & TF_ISO) && ((dx > 0 && dy > 0) || (dx < 0 && dy < 0))) {
                    /* SOUTHEAST/NORTHWEST invalid in plain hex; pick cardinal axis */
                    if (abs(best_dmx) >= abs(best_dmy)) dy = 0; else dx = 0;
                }
            }

            if (dx != 0 || dy != 0) {
                int step_nx, step_ny;
                map_to_native_coords(smx + dx, smy + dy, g_map_xsize, g_topology_id, &step_nx, &step_ny);
                if (g_wrap_id & WRAP_X) {
                    step_nx = ((step_nx % g_map_xsize) + g_map_xsize) % g_map_xsize;
                }
                if (g_wrap_id & WRAP_Y) {
                    step_ny = ((step_ny % g_map_ysize) + g_map_ysize) % g_map_ysize;
                }
                int next_tile = (step_nx >= 0 && step_nx < g_map_xsize && step_ny >= 0 && step_ny < g_map_ysize)
                    ? (step_ny * g_map_xsize + step_nx)
                    : (int)destTile;

                struct packet_unit_orders pkt;
                memset(&pkt, 0, sizeof(pkt));
                pkt.unit_id = (int)unitId;
                pkt.src_tile = src;
                pkt.length = 1;
                pkt.repeat = FALSE;
                pkt.vigilant = FALSE;
                pkt.dest_tile = next_tile;
                pkt.orders[0].order = ORDER_ACTION_MOVE;
                pkt.orders[0].dir = step_dir_from_delta(dx, dy);
                pkt.orders[0].activity = ACTIVITY_LAST;
                pkt.orders[0].target = -1;
                pkt.orders[0].sub_target = -1;
                pkt.orders[0].action = ACTION_NONE;
                send_packet_unit_orders(&g_conn, &pkt);
                flush_locked();
            }
        }
    }
    pthread_mutex_unlock(&g_conn_mutex);
}

JNIEXPORT void JNICALL
Java_com_example_freeciv_net_StandardTcpClient_nativeSendUnitAction(
    JNIEnv *env, jobject thiz, jint actorId, jint targetId, jint actionType, jint subTargetId, jstring jName
) {
    (void)thiz;
    const char *name_c = jName ? (*env)->GetStringUTFChars(env, jName, NULL) : NULL;
    pthread_mutex_lock(&g_conn_mutex);
    if (g_conn.used) {
        int resolved_sub = (int)subTargetId;
        if ((int)actionType == ACTION_BASE) {
            if (resolved_sub == -2 && g_airbase_extra_id >= 0) {
                resolved_sub = g_airbase_extra_id;
            } else if (resolved_sub == -3 && g_fortress_extra_id >= 0) {
                resolved_sub = g_fortress_extra_id;
            } else if (resolved_sub < -1) {
                resolved_sub = NO_TARGET;
            }
        }
        struct packet_unit_do_action pkt;
        memset(&pkt, 0, sizeof(pkt));
        pkt.actor_id = (int)actorId;
        pkt.target_id = (int)targetId;
        pkt.sub_tgt_id = resolved_sub;
        pkt.action_type = (action_id)actionType;
        if (name_c) sz_strlcpy(pkt.name, name_c);
        send_packet_unit_do_action(&g_conn, &pkt);
        flush_locked();
    }
    pthread_mutex_unlock(&g_conn_mutex);
    if (name_c) (*env)->ReleaseStringUTFChars(env, jName, name_c);
}

JNIEXPORT void JNICALL
Java_com_example_freeciv_net_StandardTcpClient_nativeSendUnitSsa(
    JNIEnv *env, jobject thiz, jint unitId, jint agent
) {
    (void)env;
    (void)thiz;
    pthread_mutex_lock(&g_conn_mutex);
    if (g_conn.used) {
        dsend_packet_unit_server_side_agent_set(&g_conn, (int)unitId, (enum server_side_agent)agent);
        flush_locked();
    }
    pthread_mutex_unlock(&g_conn_mutex);
}

JNIEXPORT void JNICALL
Java_com_example_freeciv_net_StandardTcpClient_nativeSendUnitActivity(
    JNIEnv *env, jobject thiz, jint unitId, jint activity, jint targetExtra
) {
    (void)env;
    (void)thiz;
    pthread_mutex_lock(&g_conn_mutex);
    if (g_conn.used) {
        if (activity == ACTIVITY_EXPLORE) {
            dsend_packet_unit_server_side_agent_set(&g_conn, (int)unitId, SSA_AUTOEXPLORE);
            flush_locked();
        } else {
            if (activity == ACTIVITY_IDLE) {
                dsend_packet_unit_server_side_agent_set(&g_conn, (int)unitId, SSA_NONE);
            }
            struct packet_unit_change_activity pkt;
            memset(&pkt, 0, sizeof(pkt));
            pkt.unit_id = (int)unitId;
            int tgt = (int)targetExtra;
            if (tgt == -2 && g_airbase_extra_id >= 0) {
                tgt = g_airbase_extra_id;
            } else if (tgt == -3 && g_fortress_extra_id >= 0) {
                tgt = g_fortress_extra_id;
            } else if (tgt < 0) {
                if (activity == ACTIVITY_GEN_ROAD) tgt = g_road_extra_id;
                else if (activity == ACTIVITY_IRRIGATE) tgt = g_irr_extra_id;
                else if (activity == ACTIVITY_MINE) tgt = g_mine_extra_id;
                else if (activity == ACTIVITY_BASE) tgt = (g_fortress_extra_id >= 0) ? g_fortress_extra_id : g_airbase_extra_id;
                else tgt = NO_TARGET;
            }
            pkt.activity = (enum unit_activity)activity;
            pkt.target = tgt;
            send_packet_unit_change_activity(&g_conn, &pkt);
            flush_locked();
        }
    }
    pthread_mutex_unlock(&g_conn_mutex);
}

JNIEXPORT void JNICALL
Java_com_example_freeciv_net_StandardTcpClient_nativeSendCityChange(
    JNIEnv *env, jobject thiz, jint cityId, jint prodKind, jint prodValue
) {
    (void)env;
    (void)thiz;
    pthread_mutex_lock(&g_conn_mutex);
    if (g_conn.used) {
        struct packet_city_change pkt;
        pkt.city_id = (int)cityId;
        pkt.production_kind = (prodKind == 1) ? VUT_UTYPE : VUT_IMPROVEMENT;
        pkt.production_value = (int)prodValue;
        send_packet_city_change(&g_conn, &pkt);
        flush_locked();
    }
    pthread_mutex_unlock(&g_conn_mutex);
}

JNIEXPORT void JNICALL
Java_com_example_freeciv_net_StandardTcpClient_nativeSendCityBuy(
    JNIEnv *env, jobject thiz, jint cityId
) {
    (void)env;
    (void)thiz;
    pthread_mutex_lock(&g_conn_mutex);
    if (g_conn.used) {
        struct packet_city_buy pkt;
        pkt.city_id = (int)cityId;
        send_packet_city_buy(&g_conn, &pkt);
        flush_locked();
    }
    pthread_mutex_unlock(&g_conn_mutex);
}

JNIEXPORT void JNICALL
Java_com_example_freeciv_net_StandardTcpClient_nativeSendCityWorker(
    JNIEnv *env, jobject thiz, jint cityId, jint tileIdx, jboolean assign
) {
    (void)env;
    (void)thiz;
    pthread_mutex_lock(&g_conn_mutex);
    if (g_conn.used) {
        if (assign == JNI_TRUE) {
            struct packet_city_make_worker pkt;
            pkt.city_id = (int)cityId;
            pkt.tile_id = (int)tileIdx;
            send_packet_city_make_worker(&g_conn, &pkt);
        } else {
            struct packet_city_make_specialist pkt;
            pkt.city_id = (int)cityId;
            pkt.tile_id = (int)tileIdx;
            send_packet_city_make_specialist(&g_conn, &pkt);
        }
        flush_locked();
    }
    pthread_mutex_unlock(&g_conn_mutex);
}

JNIEXPORT void JNICALL
Java_com_example_freeciv_net_StandardTcpClient_nativeSendCityRename(
    JNIEnv *env, jobject thiz, jint cityId, jstring jNewName
) {
    (void)thiz;
    const char *name_c = (*env)->GetStringUTFChars(env, jNewName, NULL);
    pthread_mutex_lock(&g_conn_mutex);
    if (g_conn.used && name_c) {
        struct packet_city_rename pkt;
        memset(&pkt, 0, sizeof(pkt));
        pkt.city_id = (int)cityId;
        sz_strlcpy(pkt.name, name_c);
        send_packet_city_rename(&g_conn, &pkt);
        flush_locked();
    }
    pthread_mutex_unlock(&g_conn_mutex);
    if (name_c) (*env)->ReleaseStringUTFChars(env, jNewName, name_c);
}

JNIEXPORT void JNICALL
Java_com_example_freeciv_net_StandardTcpClient_nativeSendResearch(
    JNIEnv *env, jobject thiz, jint techId
) {
    (void)env;
    (void)thiz;
    pthread_mutex_lock(&g_conn_mutex);
    if (g_conn.used) {
        struct packet_player_research pkt;
        pkt.tech = (int)techId;
        send_packet_player_research(&g_conn, &pkt);
        flush_locked();
    }
    pthread_mutex_unlock(&g_conn_mutex);
}

JNIEXPORT void JNICALL
Java_com_example_freeciv_net_StandardTcpClient_nativeSendRates(
    JNIEnv *env, jobject thiz, jint tax, jint science, jint luxury
) {
    (void)env;
    (void)thiz;
    pthread_mutex_lock(&g_conn_mutex);
    if (g_conn.used) {
        struct packet_player_rates pkt;
        pkt.tax = (int)tax;
        pkt.science = (int)science;
        pkt.luxury = (int)luxury;
        send_packet_player_rates(&g_conn, &pkt);
        flush_locked();
    }
    pthread_mutex_unlock(&g_conn_mutex);
}

JNIEXPORT void JNICALL
Java_com_example_freeciv_net_StandardTcpClient_nativeSendDiplomacy(
    JNIEnv *env, jobject thiz, jint targetPlayerId, jint pactOrdinal
) {
    (void)env;
    (void)thiz;
    pthread_mutex_lock(&g_conn_mutex);
    if (g_conn.used) {
        if (pactOrdinal == 0) {
            struct packet_diplomacy_cancel_pact pkt;
            pkt.other_player_id = (int)targetPlayerId;
            pkt.clause = CLAUSE_PEACE;
            send_packet_diplomacy_cancel_pact(&g_conn, &pkt);
        } else {
            struct packet_diplomacy_init_meeting_req mreq;
            mreq.counterpart = (int)targetPlayerId;
            send_packet_diplomacy_init_meeting_req(&g_conn, &mreq);

            struct packet_diplomacy_create_clause_req creq;
            creq.counterpart = (int)targetPlayerId;
            creq.giver = (int)targetPlayerId;
            creq.type = (pactOrdinal >= 4) ? CLAUSE_ALLIANCE : (pactOrdinal == 3 ? CLAUSE_PEACE : CLAUSE_CEASEFIRE);
            creq.value = 0;
            send_packet_diplomacy_create_clause_req(&g_conn, &creq);

            struct packet_diplomacy_accept_treaty_req areq;
            areq.counterpart = (int)targetPlayerId;
            send_packet_diplomacy_accept_treaty_req(&g_conn, &areq);
        }
        flush_locked();
    }
    pthread_mutex_unlock(&g_conn_mutex);
}

JNIEXPORT void JNICALL
Java_com_example_freeciv_net_StandardTcpClient_nativeSendTurnDone(
    JNIEnv *env, jobject thiz, jint turn
) {
    (void)env;
    (void)thiz;
    pthread_mutex_lock(&g_conn_mutex);
    if (g_conn.used) {
        dsend_packet_player_phase_done(&g_conn, (int)turn);
        flush_locked();
    }
    pthread_mutex_unlock(&g_conn_mutex);
}

JNIEXPORT void JNICALL
Java_com_example_freeciv_net_StandardTcpClient_nativeSendCityNameSuggestionReq(
    JNIEnv *env, jobject thiz, jint unitId
) {
    (void)env;
    (void)thiz;
    pthread_mutex_lock(&g_conn_mutex);
    if (g_conn.used && unitId > 0) {
        dsend_packet_city_name_suggestion_req(&g_conn, (int)unitId);
        flush_locked();
    }
    pthread_mutex_unlock(&g_conn_mutex);
}

JNIEXPORT void JNICALL
Java_com_example_freeciv_net_StandardTcpClient_nativeSendSelectNation(
    JNIEnv *env, jobject thiz, jint playerNo, jint nationId, jstring jLeaderName, jboolean isMale, jint styleId
) {
    (void)thiz;
    const char *name_c = jLeaderName ? (*env)->GetStringUTFChars(env, jLeaderName, NULL) : NULL;
    char leader_buf[MAX_LEN_NAME];
    snprintf(leader_buf, sizeof(leader_buf), "%s", name_c ? name_c : "");
    if (name_c) {
        (*env)->ReleaseStringUTFChars(env, jLeaderName, name_c);
    }

    pthread_mutex_lock(&g_conn_mutex);
    int target_player = (playerNo >= 0) ? (int)playerNo : g_my_player_num;
    if (g_conn.used && target_player >= 0) {
        int eff_nation = (nationId >= 0) ? (int)nationId : -1;
        int eff_style = (styleId >= 0) ? (int)styleId : 0;
        dsend_packet_nation_select_req(
            &g_conn,
            target_player,
            (Nation_type_id)eff_nation,
            (isMale == JNI_TRUE),
            leader_buf,
            eff_style
        );
        flush_locked();
    }
    pthread_mutex_unlock(&g_conn_mutex);
}
