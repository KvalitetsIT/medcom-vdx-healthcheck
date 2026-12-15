package dk.medcom.healthcheck.client.keycloak;

import dk.medcom.healthcheck.client.Result;

public interface KeycloakClient {
    /**
     * Perform a login against Keycloak's token endpoint.
     *
     * @return the access token received from Keycloak.
     */
    Result<String> login();
}
