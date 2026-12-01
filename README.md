![Build Status](https://github.com/KvalitetsIT/medcom-vdx-healthcheck/workflows/CICD/badge.svg)
# medcom-vdx-healthcheck

Template repository showing how to be a good Java Spring Boot citizen in a k8s cluster.

## A good citizen

Below is a set of recommendations for being a good service. The recommendations are not tied to a specific language or 
framework.

1. Configuration through environment variables.
2. Expose readiness endpoint
3. Expose endpoint that Prometheus can scrape
4. Be stateless
5. Support multiple instances
6. Always be in a releasable state
7. Automate build and deployment.

Some of above recommendations are heavily inspired by [https://12factor.net/](https://12factor.net/). It is recommended 
read [https://12factor.net/](https://12factor.net/) for more inspiration and further details. Some points go 
further than just being a good service and also touches areas like operations.

## Getting started

Run `./setup.sh GIT_REPOSITORY_NAME`.

Above does a search/replace in relevant files. 

## Endpoints

### Service

The service is listening for connections on port 8080.

Spring boot actuator is listening for connections on port 8081. This is used as prometheus scrape endpoint and health monitoring. 

Prometheus scrape endpoint: `http://localhost:8081/actuator/prometheus`  
Health URL that can be used for readiness probe: `http://localhost:8081/actuator/health`

### Metrics

The healthcheck runs every `HEALTHCHECK_RATE` and exposes the following metrics:

| Metric                                        | Description                                                                                                                                      |
|-----------------------------------------------|--------------------------------------------------------------------------------------------------------------------------------------------------|
| vdx_healthcheck_seconds{service}              | Response time for each step.                                                                                                                     |
| vdx_healthcheck_up{service}                   | Result of the latest run for each step. 1 = OK, 0 = failed, NaN = not called due to an earlier error. Services: sts, accessTokenForVideoApi, videoAPi, shortLink, provisionRoom. |
| vdx_healthcheck_last_run_timestamp_seconds    | Unix timestamp of the latest completed run.                                                                                                      |

### Documentation

Documentation of the API is build as a separate Docker image. Documentation is build using Swagger. The documentation 
image is post-fixed with `-documentation`. The file `documentation/docker/compose/docker-compose.yml` contains a  setup 
that starts both the service and documentation image. The documentation can be accessed at `http://localhost/test` 
and the service can be called through the Swagger UI. 

In the docker-compose setup is also an example on how to set custom endpoints for the Swagger documentation service.

## Configuration

| Environment variable | Description                                                                                          | Required |
|----------------------|------------------------------------------------------------------------------------------------------|----------|
| LOG_LEVEL            | Log Level for applikation  log. Defaults to INFO.                                                    | No       |
| LOG_LEVEL_FRAMEWORK  | Log level for framework. Defaults to INFO.                                                           | No       |
| CORRELATION_ID       | HTTP header to take correlation id from. Used to correlate log messages. Defaults to "x-request-id". | No       |
| STS_URL_WSDL         | URL for STS WSDL.                                                                                    | Yes      |
| STS_TRUST_CERT       | Pat<br/>h to STS signing certificate.                                                                | Yes      |
| STS_CLIENT_CERT      | Path to STS Client certificate.                                                                      | Yes      |
| STS_CLIENT_KEY       | Path to STS Client key.                                                                              | Yes      |
| VIDEOAPI_ENDPOINT    | Video API endpoint                                                                                   | Yes      |
| HEALTHCHECK_RATE     | Rate of healthcheck in java.time.Duration compliant format.                                          | Yes      |
| SMS_ENDPOINT         | SMS Api endpoint                                                                                     | Yes      |
| KEYCLOAK_TOKEN_URL   | Keycloak token endpoint, e.g. `https://host/realms/REALM/protocol/openid-connect/token`. Must end with `/token`; the logout endpoint is derived from it. | Yes      |
| KEYCLOAK_CLIENT_ID   | Keycloak client id used for the client credentials login.                                            | Yes      |
| KEYCLOAK_CLIENT_SECRET | Keycloak client secret used for the client credentials login.                                      | Yes      |
| KEYCLOAK_USERNAME    | Username of the test user in the identity provider. The login uses the authorization code flow with PKCE through Keycloak's login page and the identity provider given by KEYCLOAK_BROKER_IDP (the password grant is deprecated in OAuth 2.1 and not used). The session is ended with a logout after each login. | Yes      |
| KEYCLOAK_PASSWORD    | Password of the test user in the identity provider.                                                  | Yes      |
| KEYCLOAK_BROKER_IDP  | Alias of the identity provider in the realm of KEYCLOAK_TOKEN_URL that the test user logs in through. | Yes      |
| KEYCLOAK_USER_REDIRECT_URI | Redirect URI used in the test user login. Must be a valid redirect URI on the client. It is never called. | Yes      |
| KEYCLOAK_USER_CLIENT_ID | Client id used for the test user login. A separate client from KEYCLOAK_CLIENT_ID with "Standard flow" enabled. | Yes      |
| KEYCLOAK_USER_CLIENT_SECRET | Client secret used for the test user login. Leave it out for a public client. | No       |

## Running the service

### With TestApplication class

To run the service from your favourite IDE you can start the TestApplication class. This requires a Java Keystore named 
client.jks to be placed in the same folder as this file. 

Below is the requirements to the JKS file. 
- Password must be `Test1234`
- It must contain client certificate and key.
- Client alias must be `client`
- It must contain the STS signing certificate. 

### In Docker

After building the solution you can also run it with below docker command. Volume mappings etc. is just an example.

docker run --rm  -p 8080:8080 -v /home/jonas/kit.crt:/kit.cer:ro -v /home/jonas/kit.key:/kit.key:ro -v /home/jonas/sts.cer:/sts.cer:ro -e STS_URL_WSDL=https://sts.vconf-stage.dk/sts/sts.wsdl -e VIDEOAPI_ENDPOINT=https://videoapi.vconf-stage.dk/videoapi -e STS_TRUST_CERT=/sts.cer -e STS_CLIENT_CERT=/kit.cer -e STS_CLIENT_KEY=/kit.key kvalitetsit/medcom-vdx-healthcheck:latest 
