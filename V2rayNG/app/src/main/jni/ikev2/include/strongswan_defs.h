/*
 * strongSwan type definitions and structures for JNI bridge
 * Based on strongSwan Android implementation
 */

#ifndef STRONGSWAN_DEFS_H
#define STRONGSWAN_DEFS_H

#include <stdint.h>
#include <stdbool.h>

/* strongSwan library function pointers */
typedef struct library_t library_t;
typedef struct daemon_t daemon_t;
typedef struct ike_sa_manager_t ike_sa_manager_t;
typedef struct ike_sa_t ike_sa_t;
typedef struct peer_cfg_t peer_cfg_t;
typedef struct child_cfg_t child_cfg_t;
typedef struct auth_cfg_t auth_cfg_t;
typedef struct identification_t identification_t;
typedef struct host_t host_t;
typedef struct traffic_selector_t traffic_selector_t;
typedef struct proposal_t proposal_t;
typedef struct processor_t processor_t;

/* strongSwan status codes */
typedef enum status_t {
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
    NEED_MORE = 11,
} status_t;

/* Authentication rule types */
typedef enum auth_rule_t {
    AUTH_RULE_IDENTITY = 0,
    AUTH_RULE_AUTH_CLASS = 1,
    AUTH_RULE_EAP_IDENTITY = 2,
    AUTH_RULE_EAP_TYPE = 3,
    AUTH_RULE_CA_CERT = 4,
    AUTH_RULE_CRL_VALIDATION = 5,
    AUTH_RULE_IDENTITY_LOOSE = 6,
} auth_rule_t;

/* Authentication class */
typedef enum auth_class_t {
    AUTH_CLASS_ANY = 0,
    AUTH_CLASS_PUBKEY = 1,
    AUTH_CLASS_PSK = 2,
    AUTH_CLASS_EAP = 3,
    AUTH_CLASS_XAUTH = 4,
} auth_class_t;

/* ID types */
typedef enum id_type_t {
    ID_ANY = 0,
    ID_IPV4_ADDR = 1,
    ID_FQDN = 2,
    ID_RFC822_ADDR = 3,
    ID_IPV6_ADDR = 5,
    ID_DER_ASN1_DN = 9,
    ID_DER_ASN1_GN = 10,
    ID_KEY_ID = 11,
} id_type_t;

/* Protocol IDs */
typedef enum protocol_id_t {
    PROTO_NONE = 0,
    PROTO_IKE = 1,
    PROTO_AH = 2,
    PROTO_ESP = 3,
} protocol_id_t;

/* IKE version */
typedef enum ike_version_t {
    IKE_ANY = 0,
    IKEV1 = 1,
    IKEV2 = 2,
} ike_version_t;

/* strongSwan global objects (loaded via dlsym) */
extern library_t *lib;
extern daemon_t *charon;

/* strongSwan function pointer types */
typedef bool (*library_init_fn)(char *settings, char *namespace);
typedef void (*library_deinit_fn)(void);
typedef bool (*daemon_init_fn)(void);
typedef void (*daemon_deinit_fn)(void);

/* Library structure minimal definition */
struct library_t {
    processor_t *processor;
    void *settings;
    /* ... other fields we don't need direct access to */
};

/* Daemon structure minimal definition */
struct daemon_t {
    ike_sa_manager_t *ike_sa_manager;
    void *sender;
    void *bus;
    /* ... other fields */
};

#endif /* STRONGSWAN_DEFS_H */
