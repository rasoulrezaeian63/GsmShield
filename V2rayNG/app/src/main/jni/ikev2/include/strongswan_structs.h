/*
 * strongSwan Structure Definitions
 * Based on strongSwan 5.x API
 */

#ifndef STRONGSWAN_STRUCTS_H
#define STRONGSWAN_STRUCTS_H

#include <stdint.h>
#include <stdbool.h>

/* Forward declarations */
typedef struct chunk_t chunk_t;
typedef struct enumerator_t enumerator_t;
typedef struct linked_list_t linked_list_t;

/* Basic chunk structure for binary data */
struct chunk_t {
    uint8_t *ptr;
    size_t len;
};

/* Enumerator for iterating collections */
struct enumerator_t {
    bool (*enumerate)(enumerator_t *this, void *arg1, ...);
    void (*destroy)(enumerator_t *this);
};

/* Linked list */
struct linked_list_t {
    void (*insert_last)(linked_list_t *this, void *item);
    void (*insert_first)(linked_list_t *this, void *item);
    int (*get_count)(linked_list_t *this);
    enumerator_t* (*create_enumerator)(linked_list_t *this);
    void (*destroy)(linked_list_t *this);
};

/* Identification */
typedef struct identification_t identification_t;
struct identification_t {
    int (*get_type)(identification_t *this);
    chunk_t (*get_encoding)(identification_t *this);
    bool (*equals)(identification_t *this, identification_t *other);
    void (*destroy)(identification_t *this);
};

/* Host (IP address + port) */
typedef struct host_t host_t;
struct host_t {
    int (*get_family)(host_t *this);
    chunk_t (*get_address)(host_t *this);
    uint16_t (*get_port)(host_t *this);
    void (*set_port)(host_t *this, uint16_t port);
    void (*destroy)(host_t *this);
};

/* Traffic selector */
typedef struct traffic_selector_t traffic_selector_t;
struct traffic_selector_t {
    uint8_t (*get_type)(traffic_selector_t *this);
    uint8_t (*get_protocol)(traffic_selector_t *this);
    uint16_t (*get_from_port)(traffic_selector_t *this);
    uint16_t (*get_to_port)(traffic_selector_t *this);
    void (*destroy)(traffic_selector_t *this);
};

/* Proposal */
typedef struct proposal_t proposal_t;
struct proposal_t {
    void (*add_algorithm)(proposal_t *this, int type, uint16_t alg, uint16_t key_size);
    void (*destroy)(proposal_t *this);
};

/* Auth configuration */
typedef struct auth_cfg_t auth_cfg_t;
struct auth_cfg_t {
    void (*add)(auth_cfg_t *this, int type, void *value);
    void* (*get)(auth_cfg_t *this, int type);
    enumerator_t* (*create_enumerator)(auth_cfg_t *this);
    void (*destroy)(auth_cfg_t *this);
};

/* Child configuration */
typedef struct child_cfg_t child_cfg_t;
struct child_cfg_t {
    char* (*get_name)(child_cfg_t *this);
    void (*add_proposal)(child_cfg_t *this, proposal_t *proposal);
    void (*add_traffic_selector)(child_cfg_t *this, bool local, traffic_selector_t *ts);
    linked_list_t* (*get_traffic_selectors)(child_cfg_t *this, bool local);
    void (*destroy)(child_cfg_t *this);
};

/* Peer configuration */
typedef struct peer_cfg_t peer_cfg_t;
struct peer_cfg_t {
    char* (*get_name)(peer_cfg_t *this);
    void (*add_child_cfg)(peer_cfg_t *this, child_cfg_t *child_cfg);
    child_cfg_t* (*get_child_cfg)(peer_cfg_t *this, char *name);
    linked_list_t* (*get_children)(peer_cfg_t *this);
    linked_list_t* (*get_local_auth_cfgs)(peer_cfg_t *this);
    linked_list_t* (*get_remote_auth_cfgs)(peer_cfg_t *this);
    void (*destroy)(peer_cfg_t *this);
};

/* IKE SA */
typedef struct ike_sa_t ike_sa_t;
struct ike_sa_t {
    uint32_t (*get_unique_id)(ike_sa_t *this);
    int (*get_state)(ike_sa_t *this);
    void (*set_peer_cfg)(ike_sa_t *this, peer_cfg_t *peer_cfg);
    peer_cfg_t* (*get_peer_cfg)(ike_sa_t *this);
    int (*initiate)(ike_sa_t *this, child_cfg_t *child_cfg, uint32_t reqid, 
                    traffic_selector_t *tsi, traffic_selector_t *tsr);
    void (*destroy)(ike_sa_t *this);
};

/* IKE SA Manager */
typedef struct ike_sa_manager_t ike_sa_manager_t;
struct ike_sa_manager_t {
    ike_sa_t* (*checkout_new)(ike_sa_manager_t *this, int version, bool initiator);
    ike_sa_t* (*checkout_by_id)(ike_sa_manager_t *this, uint32_t id);
    ike_sa_t* (*checkout_by_config)(ike_sa_manager_t *this, peer_cfg_t *peer_cfg);
    void (*checkin)(ike_sa_manager_t *this, ike_sa_t *ike_sa);
    void (*checkin_and_destroy)(ike_sa_manager_t *this, ike_sa_t *ike_sa);
};

/* Bus (event system) */
typedef struct bus_t bus_t;
typedef struct listener_t listener_t;

struct listener_t {
    bool (*ike_state_change)(listener_t *this, ike_sa_t *ike_sa, int state);
    bool (*child_state_change)(listener_t *this, ike_sa_t *ike_sa, void *child_sa, int state);
    bool (*alert)(listener_t *this, ike_sa_t *ike_sa, int alert, void *data);
};

struct bus_t {
    void (*add_listener)(bus_t *this, listener_t *listener);
    void (*remove_listener)(bus_t *this, listener_t *listener);
    void (*listen)(bus_t *this, listener_t *listener, int event, int priority);
};

/* Processor */
typedef struct processor_t processor_t;
struct processor_t {
    void (*queue_job)(processor_t *this, void *job);
    void (*set_threads)(processor_t *this, uint32_t count);
};

/* Settings */
typedef struct settings_t settings_t;
struct settings_t {
    char* (*get_str)(settings_t *this, const char *key, const char *default_value);
    int (*get_int)(settings_t *this, const char *key, int default_value);
    bool (*get_bool)(settings_t *this, const char *key, bool default_value);
};

/* Library structure (expanded) */
typedef struct library_t library_t;
struct library_t {
    processor_t *processor;
    settings_t *settings;
    /* Additional methods */
    identification_t* (*identification_create_from_string)(char *string);
    host_t* (*host_create_from_string)(char *string, uint16_t port);
};

/* Daemon structure (expanded) */
typedef struct daemon_t daemon_t;
struct daemon_t {
    ike_sa_manager_t *ike_sa_manager;
    void *sender;
    bus_t *bus;
    /* Additional methods */
    peer_cfg_t* (*peer_cfg_create)(char *name, int ike_version, 
                                    host_t *my_host, uint16_t my_port,
                                    host_t *other_host, uint16_t other_port);
    child_cfg_t* (*child_cfg_create)(char *name);
    auth_cfg_t* (*auth_cfg_create)(void);
};

/* Function pointer types for dynamic loading */
typedef library_t* (*library_get_fn)(void);
typedef daemon_t* (*charon_get_fn)(void);
typedef int (*library_init_fn)(const char *settings);
typedef void (*library_deinit_fn)(void);
typedef bool (*charon_load_plugins_fn)(void);
typedef void (*charon_unload_plugins_fn)(void);
typedef bool (*charon_initialize_fn)(const char *config);
typedef void (*charon_deinitialize_fn)(void);

/* Status codes */
typedef enum {
    SUCCESS = 0,
    FAILED = 1,
    OUT_OF_RES = 2,
    ALREADY_DONE = 3,
    NOT_SUPPORTED = 4,
    INVALID_ARG = 5,
    NOT_FOUND = 6,
    PARSE_ERROR = 7,
    VERIFY_ERROR = 8,
    INVALID_STATE = 9,
    DESTROY_ME = 10,
    NEED_MORE = 11
} status_t;

/* Enums */
typedef enum {
    IKE_VERSION_ANY = 0,
    IKE_VERSION_1 = 1,
    IKE_VERSION_2 = 2
} ike_version_t;

typedef enum {
    IKE_CREATED = 0,
    IKE_CONNECTING = 1,
    IKE_ESTABLISHED = 2,
    IKE_PASSIVE = 3,
    IKE_REKEYING = 4,
    IKE_REKEYED = 5,
    IKE_DELETING = 6,
    IKE_DESTROYING = 7
} ike_state_t;

typedef enum {
    CHILD_CREATED = 0,
    CHILD_ROUTED = 1,
    CHILD_CONNECTING = 2,
    CHILD_INSTALLED = 3,
    CHILD_UPDATING = 4,
    CHILD_REKEYING = 5,
    CHILD_REKEYED = 6,
    CHILD_RETRYING = 7,
    CHILD_DELETING = 8,
    CHILD_DELETED = 9,
    CHILD_DESTROYING = 10
} child_state_t;

typedef enum {
    ENCR_DES = 1,
    ENCR_3DES = 2,
    ENCR_AES_CBC = 7,
    ENCR_AES_CTR = 9,
    ENCR_AES_GCM_8 = 18,
    ENCR_AES_GCM_12 = 19,
    ENCR_AES_GCM_16 = 20
} encryption_algorithm_t;

typedef enum {
    AUTH_HMAC_MD5_96 = 1,
    AUTH_HMAC_SHA1_96 = 2,
    AUTH_HMAC_SHA2_256_128 = 5,
    AUTH_HMAC_SHA2_384_192 = 6,
    AUTH_HMAC_SHA2_512_256 = 7
} integrity_algorithm_t;

typedef enum {
    PRF_HMAC_MD5 = 1,
    PRF_HMAC_SHA1 = 2,
    PRF_HMAC_SHA2_256 = 5,
    PRF_HMAC_SHA2_384 = 6,
    PRF_HMAC_SHA2_512 = 7
} pseudo_random_function_t;

typedef enum {
    MODP_768_BIT = 1,
    MODP_1024_BIT = 2,
    MODP_1536_BIT = 5,
    MODP_2048_BIT = 14,
    MODP_3072_BIT = 15,
    MODP_4096_BIT = 16,
    ECP_256_BIT = 19,
    ECP_384_BIT = 20,
    ECP_521_BIT = 21
} diffie_hellman_group_t;

typedef enum {
    PROPOSAL_ENCRYPTION = 1,
    PROPOSAL_INTEGRITY = 2,
    PROPOSAL_PRF = 3,
    PROPOSAL_DH_GROUP = 4
} transform_type_t;

#endif /* STRONGSWAN_STRUCTS_H */
