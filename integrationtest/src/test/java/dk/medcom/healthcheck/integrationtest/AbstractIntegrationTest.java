package dk.medcom.healthcheck.integrationtest;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.testcontainers.containers.GenericContainer;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

public abstract class AbstractIntegrationTest {
    private static final Logger logger = LoggerFactory.getLogger(AbstractIntegrationTest.class);

    // The health check logs in to realm "test" (keycloak/test-realm.json) through the identity provider
    // KEYCLOAK_BROKER_IDP, which is realm "idp" (keycloak/idp-realm.json) where the test user is defined.
    static final String KEYCLOAK_REALM = "test";
    static final String KEYCLOAK_IDP_REALM = "idp";
    static final String KEYCLOAK_BROKER_IDP = "test-idp";
    static final String KEYCLOAK_TOKEN_PATH = "/realms/" + KEYCLOAK_REALM + "/protocol/openid-connect/token";
    static final String KEYCLOAK_CLIENT_ID = "healthcheck";
    static final String KEYCLOAK_CLIENT_SECRET = "healthcheck-secret";
    static final String KEYCLOAK_USER_CLIENT_ID = "healthcheck-user";
    static final String KEYCLOAK_USER_CLIENT_SECRET = "healthcheck-user-secret";
    static final String KEYCLOAK_REDIRECT_URI = "http://localhost/healthcheck/callback";
    static final String KEYCLOAK_USERNAME = "testuser";
    static final String KEYCLOAK_PASSWORD = "testpassword";

    public static GenericContainer<?> healthcheckService;
    private static ServiceStarter serviceStarter;
    private static String apiBasePath;

    @AfterAll
    public static void afterAll() {
        if(healthcheckService != null) {
            healthcheckService.getDockerClient().stopContainerCmd(healthcheckService.getContainerId()).exec();
        }
    }

    @BeforeAll
    public static void beforeAll() throws IOException {
        setup();
    }

    private static void setup() throws IOException {
        boolean runInDocker = Boolean.getBoolean("runInDocker");
        logger.info("Running integration test in docker container: {}", runInDocker);

        serviceStarter = new ServiceStarter();

        if(runInDocker) {
            healthcheckService = serviceStarter.startServicesInDocker();
            apiBasePath = "http://" + healthcheckService.getHost() + ":" + healthcheckService.getMappedPort(8080);
        } else {
            serviceStarter.startServices();
            apiBasePath = "http://localhost:8080";
        }
    }

    private static String keycloakBaseUrl() {
        return serviceStarter.keycloakBaseUrl();
    }

    /**
     * @return number of active Keycloak sessions of the test user in the given realm.
     */
    static int keycloakUserSessionCount(String realm) throws IOException, InterruptedException {
        try(var httpClient = HttpClient.newHttpClient()) {
            var adminToken = adminToken(httpClient);
            var userId = keycloakUserId(httpClient, adminToken, realm);
            if(userId == null) {
                return 0;
            }

            var sessions = adminGet(httpClient, adminToken, keycloakBaseUrl() + "/admin/realms/" + realm + "/users/" + userId + "/sessions");
            return JsonParser.parseString(sessions).getAsJsonArray().size();
        }
    }

    /**
     * Wait until the health check run by the scheduler at startup has logged in and out, so it does not interfere with the test.
     * Then delete the test user in the broker realm, so the next login is a first broker login.
     */
    static void awaitScheduledKeycloakLoginAndDeleteBrokerUser() throws IOException, InterruptedException {
        try(var httpClient = HttpClient.newHttpClient()) {
            var deadline = System.currentTimeMillis() + Duration.ofMinutes(1).toMillis();
            String userId;
            while((userId = keycloakUserId(httpClient, adminToken(httpClient), KEYCLOAK_REALM)) == null
                    || keycloakUserSessionCount(KEYCLOAK_REALM) != 0
                    || keycloakUserSessionCount(KEYCLOAK_IDP_REALM) != 0) {
                if(System.currentTimeMillis() > deadline) {
                    throw new IllegalStateException("Scheduled health check did not login to Keycloak.");
                }
                Thread.sleep(500);
            }

            var response = httpClient.send(HttpRequest.newBuilder(URI.create(keycloakBaseUrl() + "/admin/realms/" + KEYCLOAK_REALM + "/users/" + userId))
                            .header("Authorization", "Bearer " + adminToken(httpClient))
                            .DELETE()
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            if(response.statusCode() != 204) {
                throw new IllegalStateException("Could not delete user. Status: %s, body: %s".formatted(response.statusCode(), response.body()));
            }
        }
    }

    private static String keycloakUserId(HttpClient httpClient, String adminToken, String realm) throws IOException, InterruptedException {
        var users = adminGet(httpClient, adminToken, keycloakBaseUrl() + "/admin/realms/" + realm + "/users?exact=true&username=" + URLEncoder.encode(KEYCLOAK_USERNAME, StandardCharsets.UTF_8));
        var usersArray = JsonParser.parseString(users).getAsJsonArray();
        return usersArray.isEmpty() ? null : usersArray.get(0).getAsJsonObject().get("id").getAsString();
    }

    private static String adminToken(HttpClient httpClient) throws IOException, InterruptedException {
        return serviceStarter.keycloakAdminToken(httpClient);
    }

    private static String adminGet(HttpClient httpClient, String adminToken, String url) throws IOException, InterruptedException {
        var response = httpClient.send(HttpRequest.newBuilder(URI.create(url))
                        .header("Authorization", "Bearer " + adminToken)
                        .GET()
                        .build(),
                HttpResponse.BodyHandlers.ofString());
        if(response.statusCode() != 200) {
            throw new IllegalStateException("Keycloak admin request %s failed. Status: %s, body: %s".formatted(url, response.statusCode(), response.body()));
        }
        return response.body();
    }

    String getApiBasePath() {
        return apiBasePath;
    }
}
