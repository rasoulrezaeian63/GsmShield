/*
 * Configuration Helper Functions for strongSwan
 */

#ifndef IKEV2_CONFIG_H
#define IKEV2_CONFIG_H

#include "strongswan_structs.h"

/* Configuration context */
typedef struct ikev2_config_t {
    char server[256];
    char username[256];
    char password[256];
    uint16_t port;
    
    peer_cfg_t *peer_cfg;
    child_cfg_t *child_cfg;
    ike_sa_t *ike_sa;
} ikev2_config_t;

/* Initialize configuration context */
int ikev2_config_init(ikev2_config_t *config, 
                      const char *server,
                      const char *username, 
                      const char *password,
                      uint16_t port);

/* Create peer configuration for IKEv2 */
peer_cfg_t* ikev2_create_peer_cfg(const char *server, uint16_t port);

/* Create child (IPsec SA) configuration */
child_cfg_t* ikev2_create_child_cfg(void);

/* Create authentication configuration for EAP-MSCHAPv2 */
auth_cfg_t* ikev2_create_auth_cfg(const char *username, const char *password);

/* Add proposals to configuration */
void ikev2_add_proposals(child_cfg_t *child_cfg);

/* Cleanup configuration */
void ikev2_config_cleanup(ikev2_config_t *config);

#endif /* IKEV2_CONFIG_H */
