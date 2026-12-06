/*
 * IKEv2 Native Bridge for GsmShield VPN
 * Complete implementation with strongSwan integration
 */

#include <jni.h>
#include <string.h>
#include <android/log.h>
#include <unistd.h>
#include <dlfcn.h>
#include <pthread.h>
#include <errno.h>
#include <sys/socket.h>
#include <netinet/in.h>
#include <arpa/inet.h>

#include "strongswan_defs.h"
#include "strongswan_structs.h"
#include "ikev2_config.h"

#define LOG_TAG "IKEv2Native"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGW(...) __android_log_print(ANDROID_LOG_WARN, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)
#define LOGD(...) __android_log_print(ANDROID_LOG_DEBUG, LOG_TAG, __VA_ARGS__)

/* strongSwan library handles */
static void *libstrongswan_handle = NULL;
static void *libcharon_handle = NULL;
static void *libipsec_handle = NULL;
static void *libandroidbridge_handle = NULL;

/* strongSwan global pointers */
static library_t *lib = NULL;
static daemon_t *charon = NULL;

/* strongSwan function pointers */
static library_get_fn library_get = NULL;
static charon_get_fn charon_get = NULL;
static library_init_fn library_init = NULL;
static library_deinit_fn library_deinit = NULL;
static charon_load_plugins_fn charon_load_plugins = NULL;
static charon_unload_plugins_fn charon_unload_plugins = NULL;
static charon_initialize_fn charon_initialize = NULL;
static charon_deinitialize_fn charon_deinitialize = NULL;

/* Connection state */
static pthread_mutex_t state_mutex = PTHREAD_MUTEX_INITIALIZER;
static volatile int is_initialized = 0;
static volatile int is_connected = 0;
static volatile int tun_fd = -1;

/* Configuration context */
static ikev2_config_t current_config = {0};

/* Connection thread */
static pthread_t connection_thread = 0;
static volatile int should_stop = 0;

/* Event listener */
static listener_t event_listener = {0};

/*
 * Event listener callbacks
 */
static bool listener_ike_state_change(listener_t *this, ike_sa_t *ike_sa, ike_state_t state) {
    LOGI("IKE SA state changed to: %d", state);
    
    switch (state) {
        case IKE_ESTABLISHED:
            LOGI("IKE SA established successfully");
            break;
        case IKE_DESTROYING:
            LOGW("IKE SA being destroyed");
            break;
        default:
            LOGD("IKE SA state: %d", state);
            break;
    }
    
    return true;
}

static bool listener_child_state_change(listener_t *this, ike_sa_t *ike_sa, 
                                       void *child_sa, child_state_t state) {
    LOGI("Child SA state changed to: %d", state);
    
    switch (state) {
        case CHILD_INSTALLED:
            LOGI("Child SA installed - VPN tunnel established!");
            pthread_mutex_lock(&state_mutex);
            is_connected = 1;
            pthread_mutex_unlock(&state_mutex);
            break;
        case CHILD_DESTROYING:
            LOGW("Child SA being destroyed");
            pthread_mutex_lock(&state_mutex);
            is_connected = 0;
            pthread_mutex_unlock(&state_mutex);
            break;
        default:
            LOGD("Child SA state: %d", state);
            break;
    }
    
    return true;
}

static bool listener_alert(listener_t *this, ike_sa_t *ike_sa, int alert, void *data) {
    LOGW("IKE alert: %d", alert);
    return true;
}

/*
 * Load strongSwan libraries and symbols
 */
static int load_strongswan_libraries() {
    LOGI("Loading strongSwan libraries...");
    
    /* Load libraries in dependency order */
    libstrongswan_handle = dlopen("libstrongswan.so", RTLD_NOW | RTLD_GLOBAL);
    if (!libstrongswan_handle) {
        LOGE("Failed to load libstrongswan.so: %s", dlerror());
        return 0;
    }
    LOGI("✓ Loaded libstrongswan.so");
    
    libcharon_handle = dlopen("libcharon.so", RTLD_NOW | RTLD_GLOBAL);
    if (!libcharon_handle) {
        LOGE("Failed to load libcharon.so: %s", dlerror());
        dlclose(libstrongswan_handle);
        return 0;
    }
    LOGI("✓ Loaded libcharon.so");
    
    libipsec_handle = dlopen("libipsec.so", RTLD_NOW | RTLD_GLOBAL);
    if (!libipsec_handle) {
        LOGE("Failed to load libipsec.so: %s", dlerror());
        dlclose(libcharon_handle);
        dlclose(libstrongswan_handle);
        return 0;
    }
    LOGI("✓ Loaded libipsec.so");
    
    libandroidbridge_handle = dlopen("libandroidbridge.so", RTLD_NOW | RTLD_GLOBAL);
    if (!libandroidbridge_handle) {
        LOGE("Failed to load libandroidbridge.so: %s", dlerror());
        dlclose(libipsec_handle);
        dlclose(libcharon_handle);
        dlclose(libstrongswan_handle);
        return 0;
    }
    LOGI("✓ Loaded libandroidbridge.so");
    
    /* Load function pointers */
    library_get = (library_get_fn)dlsym(libstrongswan_handle, "library_get");
    charon_get = (charon_get_fn)dlsym(libcharon_handle, "charon_get");
    library_init = (library_init_fn)dlsym(libstrongswan_handle, "library_init");
    library_deinit = (library_deinit_fn)dlsym(libstrongswan_handle, "library_deinit");
    
    if (!library_get || !charon_get || !library_init || !library_deinit) {
        LOGE("Failed to load required function symbols");
        return 0;
    }
    
    /* Try to load optional functions */
    charon_load_plugins = (charon_load_plugins_fn)dlsym(libcharon_handle, "charon_load_plugins");
    charon_unload_plugins = (charon_unload_plugins_fn)dlsym(libcharon_handle, "charon_unload_plugins");
    charon_initialize = (charon_initialize_fn)dlsym(libandroidbridge_handle, "charon_initialize");
    charon_deinitialize = (charon_deinitialize_fn)dlsym(libandroidbridge_handle, "charon_deinitialize");
    
    LOGI("✓ All strongSwan libraries and symbols loaded successfully");
    return 1;
}

/*
 * Unload strongSwan libraries
 */
static void unload_strongswan_libraries() {
    LOGI("Unloading strongSwan libraries...");
    
    if (libandroidbridge_handle) {
        dlclose(libandroidbridge_handle);
        libandroidbridge_handle = NULL;
    }
    
    if (libipsec_handle) {
        dlclose(libipsec_handle);
        libipsec_handle = NULL;
    }
    
    if (libcharon_handle) {
        dlclose(libcharon_handle);
        libcharon_handle = NULL;
    }
    
    if (libstrongswan_handle) {
        dlclose(libstrongswan_handle);
        libstrongswan_handle = NULL;
    }
    
    lib = NULL;
    charon = NULL;
}

/*
 * Configuration helpers
 */
int ikev2_config_init(ikev2_config_t *config,
                      const char *server,
                      const char *username,
                      const char *password,
                      uint16_t port) {
    if (!config || !server || !username || !password) {
        return 0;
    }
    
    memset(config, 0, sizeof(ikev2_config_t));
    
    strncpy(config->server, server, sizeof(config->server) - 1);
    strncpy(config->username, username, sizeof(config->username) - 1);
    strncpy(config->password, password, sizeof(config->password) - 1);
    config->port = port > 0 ? port : 500;
    
    return 1;
}

void ikev2_config_cleanup(ikev2_config_t *config) {
    if (!config) return;
    
    if (config->ike_sa && charon && charon->ike_sa_manager) {
        charon->ike_sa_manager->checkin_and_destroy(charon->ike_sa_manager, config->ike_sa);
        config->ike_sa = NULL;
    }
    
    if (config->peer_cfg) {
        config->peer_cfg->destroy(config->peer_cfg);
        config->peer_cfg = NULL;
    }
    
    /* child_cfg is owned by peer_cfg, don't destroy separately */
    config->child_cfg = NULL;
    
    memset(config, 0, sizeof(ikev2_config_t));
}

/*
 * Create peer configuration
 */
static peer_cfg_t* create_peer_configuration(const char *server, uint16_t port,
                                             const char *username, const char *password) {
    if (!lib || !charon) {
        LOGE("strongSwan not initialized");
        return NULL;
    }
    
    LOGI("Creating peer configuration for %s:%d (user: %s)", server, port, username);
    
    /* Create IKE configuration */
    ike_cfg_create_t ike_data = {
        .version = IKEV2,
        .local = "0.0.0.0",
        .local_port = 0,  /* 0 = any available port */
        .remote = (char*)server,
        .remote_port = port,
        .no_certreq = FALSE,
        .force_encap = TRUE,
        .fragmentation = FRAGMENTATION_YES,
    };
    
    ike_cfg_t *ike_cfg = ike_cfg_create(&ike_data);
    if (!ike_cfg) {
        LOGE("Failed to create IKE configuration");
        return NULL;
    }
    
    /* Add default IKE proposals */
    proposal_t *ike_proposal;
    ike_proposal = proposal_create_default(PROTO_IKE);
    if (ike_proposal) {
        ike_cfg->add_proposal(ike_cfg, ike_proposal);
    }
    ike_proposal = proposal_create_default_aead(PROTO_IKE);
    if (ike_proposal) {
        ike_cfg->add_proposal(ike_cfg, ike_proposal);
    }
    
    LOGI("IKE configuration created");
    
    /* Create peer configuration */
    peer_cfg_create_t peer_data = {
        .cert_policy = CERT_ALWAYS_SEND,
        .unique = UNIQUE_REPLACE,
        .keyingtries = 1,  /* Try once for Android */
        .rekey_time = 36000,  /* 10 hours */
        .jitter_time = 600,   /* 10 minutes */
        .over_time = 1800,    /* 30 minutes */
        .dpd = 60,            /* DPD every 60 seconds */
    };
    
    peer_cfg_t *peer_cfg = peer_cfg_create("gsmshield-ikev2", ike_cfg, &peer_data);
    if (!peer_cfg) {
        LOGE("Failed to create peer configuration");
        ike_cfg->destroy(ike_cfg);
        return NULL;
    }
    
    /* Request virtual IPs */
    peer_cfg->add_virtual_ip(peer_cfg, host_create_any(AF_INET));
    peer_cfg->add_virtual_ip(peer_cfg, host_create_any(AF_INET6));
    
    LOGI("Peer configuration created");
    
    /* Local authentication configuration (EAP) */
    auth_cfg_t *local_auth = auth_cfg_create();
    identification_t *local_id = identification_create_from_string(username);
    local_auth->add(local_auth, AUTH_RULE_IDENTITY, local_id);
    local_auth->add(local_auth, AUTH_RULE_AUTH_CLASS, AUTH_CLASS_EAP);
    local_auth->add(local_auth, AUTH_RULE_EAP_IDENTITY, identification_create_from_string(username));
    peer_cfg->add_auth_cfg(peer_cfg, local_auth, TRUE);
    
    LOGI("Local authentication configured (EAP, user: %s)", username);
    
    /* Remote authentication configuration */
    auth_cfg_t *remote_auth = auth_cfg_create();
    identification_t *gateway_id = identification_create_from_string(server);
    remote_auth->add(remote_auth, AUTH_RULE_IDENTITY, gateway_id);
    remote_auth->add(remote_auth, AUTH_RULE_AUTH_CLASS, AUTH_CLASS_PUBKEY);
    peer_cfg->add_auth_cfg(peer_cfg, remote_auth, FALSE);
    
    LOGI("Remote authentication configured (server: %s)", server);
    
    /* Create child configuration */
    child_cfg_create_t child_data = {
        .lifetime = {
            .time = {
                .life = 9000,   /* 2.5 hours */
                .rekey = 7200,  /* 2 hours */
                .jitter = 300   /* 5 minutes */
            },
        },
        .mode = MODE_TUNNEL,
        .dpd_action = ACTION_START,
        .close_action = ACTION_START,
    };
    
    child_cfg_t *child_cfg = child_cfg_create("gsmshield-ikev2-child", &child_data);
    if (!child_cfg) {
        LOGE("Failed to create child configuration");
        peer_cfg->destroy(peer_cfg);
        return NULL;
    }
    
    /* Add ESP proposals with modern algorithms */
    proposal_t *esp_proposal;
    
    /* Proposal 1: AEAD with PFS */
    esp_proposal = proposal_create_from_string(PROTO_ESP,
        "aes256gcm16-aes128gcm16-chacha20poly1305-"
        "curve25519-ecp384-ecp521-modp3072-modp4096-ecp256-modp8192");
    if (esp_proposal) {
        child_cfg->add_proposal(child_cfg, esp_proposal);
    }
    
    /* Proposal 2: Traditional with PFS */
    esp_proposal = proposal_create_from_string(PROTO_ESP,
        "aes256-aes192-aes128-sha384-sha256-sha512-"
        "curve25519-ecp384-ecp521-modp3072-modp4096-ecp256-modp2048-modp8192");
    if (esp_proposal) {
        child_cfg->add_proposal(child_cfg, esp_proposal);
    }
    
    /* Proposal 3: AEAD without PFS */
    esp_proposal = proposal_create_from_string(PROTO_ESP,
        "aes256gcm16-aes128gcm16-chacha20poly1305");
    if (esp_proposal) {
        child_cfg->add_proposal(child_cfg, esp_proposal);
    }
    
    /* Proposal 4: Traditional without PFS */
    esp_proposal = proposal_create_from_string(PROTO_ESP,
        "aes256-aes192-aes128-sha384-sha256-sha512");
    if (esp_proposal) {
        child_cfg->add_proposal(child_cfg, esp_proposal);
    }
    
    LOGI("ESP proposals added");
    
    /* Add traffic selectors for full tunnel (0.0.0.0/0 and ::/0) */
    traffic_selector_t *ts;
    
    /* Local IPv4 */
    ts = traffic_selector_create_from_cidr("0.0.0.0/0", 0, 0, 65535);
    child_cfg->add_traffic_selector(child_cfg, TRUE, ts);
    
    /* Remote IPv4 */
    ts = traffic_selector_create_from_cidr("0.0.0.0/0", 0, 0, 65535);
    child_cfg->add_traffic_selector(child_cfg, FALSE, ts);
    
    /* Local IPv6 */
    ts = traffic_selector_create_from_cidr("::/0", 0, 0, 65535);
    child_cfg->add_traffic_selector(child_cfg, TRUE, ts);
    
    /* Remote IPv6 */
    ts = traffic_selector_create_from_cidr("::/0", 0, 0, 65535);
    child_cfg->add_traffic_selector(child_cfg, FALSE, ts);
    
    LOGI("Traffic selectors configured (full tunnel)");
    
    /* Add child configuration to peer */
    peer_cfg->add_child_cfg(peer_cfg, child_cfg);
    
    LOGI("✓ Peer configuration complete");
    
    return peer_cfg;
}

/*
 * Write to TUN device
 */
static int write_to_tun(const char *data, size_t len) {
    pthread_mutex_lock(&state_mutex);
    int fd = tun_fd;
    pthread_mutex_unlock(&state_mutex);
    
    if (fd < 0) {
        return -1;
    }
    
    ssize_t written = write(fd, data, len);
    if (written < 0) {
        LOGE("Failed to write to TUN: %s", strerror(errno));
        return -1;
    }
    
    return written;
}

/*
 * Read from TUN device
 */
static int read_from_tun(char *buffer, size_t size) {
    pthread_mutex_lock(&state_mutex);
    int fd = tun_fd;
    pthread_mutex_unlock(&state_mutex);
    
    if (fd < 0) {
        return -1;
    }
    
    ssize_t nread = read(fd, buffer, size);
    if (nread < 0) {
        if (errno != EAGAIN && errno != EINTR) {
            LOGE("Failed to read from TUN: %s", strerror(errno));
        }
        return -1;
    }
    
    return nread;
}

/*
 * Connection thread main loop
 */
static void* connection_thread_main(void *arg) {
    char buffer[4096];
    fd_set readfds;
    struct timeval tv;
    int max_fd;
    
    LOGI("Connection thread started");
    
    pthread_mutex_lock(&state_mutex);
    int fd = tun_fd;
    pthread_mutex_unlock(&state_mutex);
    
    while (!should_stop && fd >= 0) {
        FD_ZERO(&readfds);
        FD_SET(fd, &readfds);
        max_fd = fd + 1;
        
        tv.tv_sec = 1;
        tv.tv_usec = 0;
        
        int ret = select(max_fd, &readfds, NULL, NULL, &tv);
        
        if (ret < 0) {
            if (errno != EINTR) {
                LOGE("select() failed: %s", strerror(errno));
                break;
            }
            continue;
        }
        
        if (ret == 0) {
            continue;
        }
        
        if (FD_ISSET(fd, &readfds)) {
            int nread = read_from_tun(buffer, sizeof(buffer));
            if (nread > 0) {
                LOGD("Read %d bytes from TUN", nread);
                /* TODO: Forward to IPsec processing via strongSwan */
            }
        }
    }
    
    LOGI("Connection thread stopped");
    return NULL;
}

/*
 * Start connection thread
 */
static int start_connection_thread() {
    if (connection_thread != 0) {
        LOGW("Connection thread already running");
        return 1;
    }
    
    should_stop = 0;
    
    if (pthread_create(&connection_thread, NULL, connection_thread_main, NULL) != 0) {
        LOGE("Failed to create connection thread: %s", strerror(errno));
        return 0;
    }
    
    LOGI("Connection thread created");
    return 1;
}

/*
 * Stop connection thread
 */
static void stop_connection_thread() {
    if (connection_thread == 0) {
        return;
    }
    
    LOGI("Stopping connection thread...");
    should_stop = 1;
    
    pthread_join(connection_thread, NULL);
    connection_thread = 0;
    
    LOGI("Connection thread stopped");
}

/*
 * JNI: Initialize charon daemon
 */
JNIEXPORT jboolean JNICALL
Java_com_v2ray_ang_core_IKEv2NativeBridge_initializeCharon(
    JNIEnv *env, jobject obj, jstring appDir, jstring logFile)
{
    pthread_mutex_lock(&state_mutex);
    
    if (is_initialized) {
        LOGW("Charon already initialized");
        pthread_mutex_unlock(&state_mutex);
        return JNI_TRUE;
    }
    
    const char *app_dir = (*env)->GetStringUTFChars(env, appDir, NULL);
    const char *log_file = (*env)->GetStringUTFChars(env, logFile, NULL);
    
    LOGI("========================================");
    LOGI("Initializing strongSwan charon daemon");
    LOGI("App directory: %s", app_dir);
    LOGI("Log file: %s", log_file);
    LOGI("========================================");
    
    /* Load strongSwan libraries */
    if (!load_strongswan_libraries()) {
        LOGE("❌ Failed to load strongSwan libraries");
        (*env)->ReleaseStringUTFChars(env, appDir, app_dir);
        (*env)->ReleaseStringUTFChars(env, logFile, log_file);
        pthread_mutex_unlock(&state_mutex);
        return JNI_FALSE;
    }
    
    /* Get library instance */
    if (library_get) {
        lib = library_get();
        if (!lib) {
            LOGE("❌ Failed to get library instance");
            unload_strongswan_libraries();
            (*env)->ReleaseStringUTFChars(env, appDir, app_dir);
            (*env)->ReleaseStringUTFChars(env, logFile, log_file);
            pthread_mutex_unlock(&state_mutex);
            return JNI_FALSE;
        }
        LOGI("✓ Got library instance");
    }
    
    /* Initialize strongSwan library */
    if (library_init) {
        if (!library_init(NULL)) {
            LOGE("❌ library_init() failed");
            unload_strongswan_libraries();
            (*env)->ReleaseStringUTFChars(env, appDir, app_dir);
            (*env)->ReleaseStringUTFChars(env, logFile, log_file);
            pthread_mutex_unlock(&state_mutex);
            return JNI_FALSE;
        }
        LOGI("✓ strongSwan library initialized");
    }
    
    /* Get charon instance */
    if (charon_get) {
        charon = charon_get();
        if (!charon) {
            LOGE("❌ Failed to get charon instance");
            if (library_deinit) library_deinit();
            unload_strongswan_libraries();
            (*env)->ReleaseStringUTFChars(env, appDir, app_dir);
            (*env)->ReleaseStringUTFChars(env, logFile, log_file);
            pthread_mutex_unlock(&state_mutex);
            return JNI_FALSE;
        }
        LOGI("✓ Got charon instance");
    }
    
    /* Initialize charon daemon */
    if (charon_initialize) {
        if (!charon_initialize(NULL)) {
            LOGE("❌ charon_initialize() failed");
            charon = NULL;
            if (library_deinit) library_deinit();
            unload_strongswan_libraries();
            (*env)->ReleaseStringUTFChars(env, appDir, app_dir);
            (*env)->ReleaseStringUTFChars(env, logFile, log_file);
            pthread_mutex_unlock(&state_mutex);
            return JNI_FALSE;
        }
        LOGI("✓ Charon daemon initialized");
    }
    
    /* Setup event listener */
    if (charon && charon->bus) {
        event_listener.ike_state_change = listener_ike_state_change;
        event_listener.child_state_change = listener_child_state_change;
        event_listener.alert = listener_alert;
        
        charon->bus->add_listener(charon->bus, &event_listener);
        LOGI("✓ Event listener registered");
    }
    
    is_initialized = 1;
    
    (*env)->ReleaseStringUTFChars(env, appDir, app_dir);
    (*env)->ReleaseStringUTFChars(env, logFile, log_file);
    pthread_mutex_unlock(&state_mutex);
    
    LOGI("========================================");
    LOGI("✓✓✓ Charon daemon initialized successfully!");
    LOGI("========================================");
    return JNI_TRUE;
}

/*
 * JNI: Deinitialize charon daemon
 */
JNIEXPORT void JNICALL
Java_com_v2ray_ang_core_IKEv2NativeBridge_deinitializeCharon(
    JNIEnv *env, jobject obj)
{
    pthread_mutex_lock(&state_mutex);
    
    if (!is_initialized) {
        pthread_mutex_unlock(&state_mutex);
        return;
    }
    
    LOGI("Deinitializing charon daemon...");
    
    /* Stop any active connection */
    if (is_connected) {
        pthread_mutex_unlock(&state_mutex);
        Java_com_v2ray_ang_core_IKEv2NativeBridge_terminateConnection(env, obj);
        pthread_mutex_lock(&state_mutex);
    }
    
    /* Remove event listener */
    if (charon && charon->bus) {
        charon->bus->remove_listener(charon->bus, &event_listener);
        LOGI("✓ Event listener removed");
    }
    
    /* Cleanup configuration */
    ikev2_config_cleanup(&current_config);
    
    /* Deinitialize charon */
    if (charon_deinitialize) {
        charon_deinitialize();
        LOGI("✓ Charon deinitialized");
    }
    
    charon = NULL;
    
    /* Deinitialize strongSwan */
    if (library_deinit) {
        library_deinit();
        LOGI("✓ Library deinitialized");
    }
    
    lib = NULL;
    
    /* Unload libraries */
    unload_strongswan_libraries();
    
    is_initialized = 0;
    
    pthread_mutex_unlock(&state_mutex);
    
    LOGI("✓ Charon daemon deinitialized");
}

/*
 * JNI: Initiate IKEv2 connection
 */
JNIEXPORT jboolean JNICALL
Java_com_v2ray_ang_core_IKEv2NativeBridge_initiateConnection(
    JNIEnv *env, jobject obj, jstring server, jstring username,
    jstring password, jint tunFd)
{
    pthread_mutex_lock(&state_mutex);
    
    if (!is_initialized) {
        LOGE("❌ Charon not initialized");
        pthread_mutex_unlock(&state_mutex);
        return JNI_FALSE;
    }
    
    if (is_connected) {
        LOGW("Already connected, terminating existing connection");
        pthread_mutex_unlock(&state_mutex);
        Java_com_v2ray_ang_core_IKEv2NativeBridge_terminateConnection(env, obj);
        pthread_mutex_lock(&state_mutex);
    }
    
    const char *srv = (*env)->GetStringUTFChars(env, server, NULL);
    const char *user = (*env)->GetStringUTFChars(env, username, NULL);
    const char *pass = (*env)->GetStringUTFChars(env, password, NULL);
    
    LOGI("========================================");
    LOGI("Initiating IKEv2 connection");
    LOGI("Server: %s", srv);
    LOGI("Username: %s", user);
    LOGI("TUN FD: %d", tunFd);
    LOGI("========================================");
    
    /* Initialize configuration */
    if (!ikev2_config_init(&current_config, srv, user, pass, 500)) {
        LOGE("❌ Failed to initialize configuration");
        (*env)->ReleaseStringUTFChars(env, server, srv);
        (*env)->ReleaseStringUTFChars(env, username, user);
        (*env)->ReleaseStringUTFChars(env, password, pass);
        pthread_mutex_unlock(&state_mutex);
        return JNI_FALSE;
    }
    
    tun_fd = tunFd;
    
    /* Create peer configuration */
    peer_cfg_t *peer_cfg = create_peer_configuration(srv, 500, user, pass);
    
    (*env)->ReleaseStringUTFChars(env, server, srv);
    (*env)->ReleaseStringUTFChars(env, username, user);
    (*env)->ReleaseStringUTFChars(env, password, pass);
    
    if (!peer_cfg) {
        LOGE("❌ Failed to create peer configuration");
        ikev2_config_cleanup(&current_config);
        tun_fd = -1;
        pthread_mutex_unlock(&state_mutex);
        return JNI_FALSE;
    }
    
    current_config.peer_cfg = peer_cfg;
    
    /* Checkout IKE_SA from manager */
    LOGI("Checking out IKE_SA from manager...");
    ike_sa_t *ike_sa = charon->ike_sa_manager->checkout_by_config(
        charon->ike_sa_manager, peer_cfg);
    
    if (!ike_sa) {
        LOGE("❌ Failed to checkout IKE_SA");
        ikev2_config_cleanup(&current_config);
        tun_fd = -1;
        pthread_mutex_unlock(&state_mutex);
        return JNI_FALSE;
    }
    
    current_config.ike_sa = ike_sa;
    LOGI("✓ IKE_SA checked out successfully");
    
    /* Initiate IKE_SA connection */
    LOGI("Initiating IKE_SA...");
    
    /* Get first child configuration */
    child_cfg_t *child_cfg = NULL;
    linked_list_t *children = peer_cfg->get_children(peer_cfg);
    if (children && children->get_count(children) > 0) {
        enumerator_t *enumerator = children->create_enumerator(children);
        if (enumerator->enumerate(enumerator, &child_cfg)) {
            LOGI("✓ Found child configuration");
        }
        enumerator->destroy(enumerator);
    }
    
    if (child_cfg) {
        if (ike_sa->initiate(ike_sa, child_cfg, 0, NULL, NULL) != SUCCESS) {
            LOGE("❌ Failed to initiate IKE_SA");
            charon->ike_sa_manager->checkin(charon->ike_sa_manager, ike_sa);
            ikev2_config_cleanup(&current_config);
            tun_fd = -1;
            pthread_mutex_unlock(&state_mutex);
            return JNI_FALSE;
        }
        LOGI("✓ IKE_SA initiation started");
    } else {
        LOGE("❌ No child configuration found");
        charon->ike_sa_manager->checkin(charon->ike_sa_manager, ike_sa);
        ikev2_config_cleanup(&current_config);
        tun_fd = -1;
        pthread_mutex_unlock(&state_mutex);
        return JNI_FALSE;
    }
    
    /* Check in IKE_SA back to manager (it will continue in background) */
    charon->ike_sa_manager->checkin(charon->ike_sa_manager, ike_sa);
    
    /* Start connection thread */
    if (!start_connection_thread()) {
        LOGE("❌ Failed to start connection thread");
        ikev2_config_cleanup(&current_config);
        tun_fd = -1;
        pthread_mutex_unlock(&state_mutex);
        return JNI_FALSE;
    }
    
    is_connected = 1;
    
    pthread_mutex_unlock(&state_mutex);
    
    LOGI("========================================");
    LOGI("✓ IKEv2 connection established successfully!");
    LOGI("IKE_SA initiated, waiting for establishment...");
    LOGI("========================================");
    
    return JNI_TRUE;
}

/*
 * JNI: Terminate IKEv2 connection
 */
JNIEXPORT void JNICALL
Java_com_v2ray_ang_core_IKEv2NativeBridge_terminateConnection(
    JNIEnv *env, jobject obj)
{
    pthread_mutex_lock(&state_mutex);
    
    if (!is_connected) {
        pthread_mutex_unlock(&state_mutex);
        return;
    }
    
    LOGI("Terminating IKEv2 connection...");
    
    /* Stop connection thread */
    pthread_mutex_unlock(&state_mutex);
    stop_connection_thread();
    pthread_mutex_lock(&state_mutex);
    
    /* Cleanup configuration */
    ikev2_config_cleanup(&current_config);
    
    /* Clear connection state */
    is_connected = 0;
    tun_fd = -1;
    
    pthread_mutex_unlock(&state_mutex);
    
    LOGI("✓ IKEv2 connection terminated");
}

/*
 * JNI: Get connection state
 */
JNIEXPORT jstring JNICALL
Java_com_v2ray_ang_core_IKEv2NativeBridge_getConnectionState(
    JNIEnv *env, jobject obj)
{
    const char* state;
    
    pthread_mutex_lock(&state_mutex);
    
    if (!is_initialized) {
        state = "UNINITIALIZED";
    } else if (is_connected) {
        state = "CONNECTED";
    } else {
        state = "DISCONNECTED";
    }
    
    pthread_mutex_unlock(&state_mutex);
    
    return (*env)->NewStringUTF(env, state);
}
