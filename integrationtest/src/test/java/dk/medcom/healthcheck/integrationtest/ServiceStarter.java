package dk.medcom.healthcheck.integrationtest;

import com.google.gson.JsonParser;
import dk.medcom.healthcheck.VideoLinkHandlerApplication;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.SpringApplication;
import org.springframework.util.ResourceUtils;
import org.testcontainers.containers.BindMode;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.Network;
import org.testcontainers.containers.output.Slf4jLogConsumer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.utility.MountableFile;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermission;
import java.time.Duration;
import java.util.Set;


public class ServiceStarter {
    private static final Logger logger = LoggerFactory.getLogger(ServiceStarter.class);
    private static final Logger serviceLogger = LoggerFactory.getLogger("medcom-vdx-healthcheck");

    private static final String KEYCLOAK_ADMIN_USERNAME = "admin";
    private static final String KEYCLOAK_ADMIN_PASSWORD = "admin";
    private static final String KEYCLOAK_NETWORK_ALIAS = "keycloak";
    private static final int KEYCLOAK_PORT = 8080;
    private static final String KEYCLOAK_THEME_IMAGE = "kvalitetsit/medcom-vdx-keycloak-theme:1.4.4";

    private Network dockerNetwork;
    private GenericContainer<?> keycloak;

    public void startServices() throws IOException {
        dockerNetwork = Network.newNetwork();
        startKeycloak();
        createIdentityProvider(keycloakBaseUrl());

        // Development configuration
        System.setProperty("spring.thymeleaf.cache", "false");

        // Application configuration.
        var clientKeystore = ResourceUtils.getFile("classpath:clientd.jks");

        System.setProperty("STS_URL_WSDL", "http://localhost/sts/sts.wsdl");
        System.setProperty("VIDEOAPI_ENDPOINT", "http://localhost/videoapi");
        System.setProperty("SMS_ENDPOINT", "http://localhost/sms");
        System.setProperty("STS_PROPERTIES", "sts.properties");
        System.setProperty("STS_TRUST_CERT", "sts.crt");
        System.setProperty("STS_STORE_PASSWORD", "Test1234");
        System.setProperty("STS_STORE", clientKeystore.getPath());
        System.setProperty("HEALTHCHECK_RATE", "PT5M");
        System.setProperty("KEYCLOAK_TOKEN_URL", keycloakBaseUrl() + AbstractIntegrationTest.KEYCLOAK_TOKEN_PATH);
        System.setProperty("KEYCLOAK_CLIENT_ID", AbstractIntegrationTest.KEYCLOAK_CLIENT_ID);
        System.setProperty("KEYCLOAK_CLIENT_SECRET", AbstractIntegrationTest.KEYCLOAK_CLIENT_SECRET);
        System.setProperty("KEYCLOAK_USER_CLIENT_ID", AbstractIntegrationTest.KEYCLOAK_USER_CLIENT_ID);
        System.setProperty("KEYCLOAK_USER_CLIENT_SECRET", AbstractIntegrationTest.KEYCLOAK_USER_CLIENT_SECRET);
        System.setProperty("KEYCLOAK_USER_REDIRECT_URI", AbstractIntegrationTest.KEYCLOAK_REDIRECT_URI);
        System.setProperty("KEYCLOAK_BROKER_IDP", AbstractIntegrationTest.KEYCLOAK_BROKER_IDP);
        System.setProperty("KEYCLOAK_USERNAME", AbstractIntegrationTest.KEYCLOAK_USERNAME);
        System.setProperty("KEYCLOAK_PASSWORD", AbstractIntegrationTest.KEYCLOAK_PASSWORD);

        System.setProperty("LOG_LEVEL", "DEBUG");

        SpringApplication.run((VideoLinkHandlerApplication.class));
    }

    public GenericContainer<?> startServicesInDocker() throws IOException {
        dockerNetwork = Network.newNetwork();
        startKeycloak();
        var keycloakInternalUrl = "http://" + KEYCLOAK_NETWORK_ALIAS + ":" + KEYCLOAK_PORT;
        createIdentityProvider(keycloakInternalUrl);

        GenericContainer<?> service;

        // Start service
        service = new GenericContainer<>("local/medcom-vdx-healthcheck-qa:dev")
                .withClasspathResourceMapping("./client/cert.pem", "/client/cert.pem", BindMode.READ_ONLY)
                .withClasspathResourceMapping("./client/key.pem", "/client/key.pem", BindMode.READ_ONLY)

                .withFileSystemBind("/tmp", "/jacoco-output", BindMode.READ_WRITE)
                .withEnv("JVM_OPTS", "-javaagent:/jacoco/jacocoagent.jar=output=file,destfile=/jacoco-output/jacoco-it.exec,dumponexit=true -cp integrationtest.jar");

        service.withNetwork(dockerNetwork)
                .withNetworkAliases("medcom-vdx-healthcheck")

                .withEnv("LOG_LEVEL", "DEBUG")

                .withEnv("STS_PROPERTIES", "sts.properties")
                .withEnv("STS_URL_WSDL", "http://localhost/sts/sts.wsdl")
                .withEnv("VIDEOAPI_ENDPOINT", "http://localhost/videoapi")
                .withEnv("SMS_ENDPOINT", "http://localhost/sms")
                .withEnv("STS_TRUST_CERT", "/client/cert.pem")
                .withEnv("STS_CLIENT_KEY", "/client/key.pem")
                .withEnv("STS_CLIENT_CERT", "/client/cert.pem")
                .withEnv("HEALTHCHECK_RATE", "PT5M")
                .withEnv("KEYCLOAK_TOKEN_URL", keycloakInternalUrl + AbstractIntegrationTest.KEYCLOAK_TOKEN_PATH)
                .withEnv("KEYCLOAK_CLIENT_ID", AbstractIntegrationTest.KEYCLOAK_CLIENT_ID)
                .withEnv("KEYCLOAK_CLIENT_SECRET", AbstractIntegrationTest.KEYCLOAK_CLIENT_SECRET)
                .withEnv("KEYCLOAK_USER_CLIENT_ID", AbstractIntegrationTest.KEYCLOAK_USER_CLIENT_ID)
                .withEnv("KEYCLOAK_USER_CLIENT_SECRET", AbstractIntegrationTest.KEYCLOAK_USER_CLIENT_SECRET)
                .withEnv("KEYCLOAK_USER_REDIRECT_URI", AbstractIntegrationTest.KEYCLOAK_REDIRECT_URI)
                .withEnv("KEYCLOAK_BROKER_IDP", AbstractIntegrationTest.KEYCLOAK_BROKER_IDP)
                .withEnv("KEYCLOAK_USERNAME", AbstractIntegrationTest.KEYCLOAK_USERNAME)
                .withEnv("KEYCLOAK_PASSWORD", AbstractIntegrationTest.KEYCLOAK_PASSWORD)

                .withExposedPorts(8081,8080)
                .waitingFor(Wait.forHttp("/actuator").forPort(8081).forStatusCode(200));
        service.start();
        attachLogger(serviceLogger, service);

        return service;
    }


    String keycloakBaseUrl() {
        return "http://" + keycloak.getHost() + ":" + keycloak.getMappedPort(KEYCLOAK_PORT);
    }

    String keycloakAdminToken(HttpClient httpClient) throws IOException, InterruptedException {
        var tokenResponse = httpClient.send(HttpRequest.newBuilder(URI.create(keycloakBaseUrl() + "/realms/master/protocol/openid-connect/token"))
                        .header("Content-Type", "application/x-www-form-urlencoded")
                        .POST(HttpRequest.BodyPublishers.ofString("grant_type=password&client_id=admin-cli&username=%s&password=%s".formatted(KEYCLOAK_ADMIN_USERNAME, KEYCLOAK_ADMIN_PASSWORD)))
                        .build(),
                HttpResponse.BodyHandlers.ofString());
        return JsonParser.parseString(tokenResponse.body()).getAsJsonObject().get("access_token").getAsString();
    }

    private void startKeycloak() throws IOException {
        keycloak = new GenericContainer<>("quay.io/keycloak/keycloak:26.8.2")
                .withCopyFileToContainer(MountableFile.forHostPath(keycloakThemeJar()), "/opt/keycloak/providers/medcom-vdx-keycloak-theme.jar")
                .withNetwork(dockerNetwork)
                .withNetworkAliases(KEYCLOAK_NETWORK_ALIAS)
                .withCopyFileToContainer(MountableFile.forClasspathResource("keycloak/test-realm.json"), "/opt/keycloak/data/import/test-realm.json")
                .withCopyFileToContainer(MountableFile.forClasspathResource("keycloak/idp-realm.json"), "/opt/keycloak/data/import/idp-realm.json")
                .withEnv("KC_BOOTSTRAP_ADMIN_USERNAME", KEYCLOAK_ADMIN_USERNAME)
                .withEnv("KC_BOOTSTRAP_ADMIN_PASSWORD", KEYCLOAK_ADMIN_PASSWORD)
                .withCommand("start-dev", "--import-realm")
                .withExposedPorts(KEYCLOAK_PORT)
                .waitingFor(Wait.forHttp("/realms/" + AbstractIntegrationTest.KEYCLOAK_REALM).forPort(KEYCLOAK_PORT).forStatusCode(200))
                .withStartupTimeout(Duration.ofMinutes(3));
        keycloak.start();
        attachLogger(LoggerFactory.getLogger("keycloak"), keycloak);
    }

    private static Path keycloakThemeJar() throws IOException {
        try(var theme = new GenericContainer<>(KEYCLOAK_THEME_IMAGE).withCommand("sleep", "300")) {
            theme.start();
            var themeJar = Files.createTempFile("theme", ".jar");
            theme.copyFileFromContainer("/module/medcom-vdx-keycloak-theme-1.0.0.jar", themeJar.toString());
            Files.setPosixFilePermissions(themeJar, Set.of(PosixFilePermission.OTHERS_READ, PosixFilePermission.OWNER_READ, PosixFilePermission.GROUP_READ));
            return themeJar;
        }
    }

    private void createIdentityProvider(String browserBaseUrl) throws IOException {
        var idpUrl = "/realms/" + AbstractIntegrationTest.KEYCLOAK_IDP_REALM + "/protocol/openid-connect";
        var backChannelUrl = "http://localhost:" + KEYCLOAK_PORT + idpUrl;
        var identityProvider = """
                {
                  "alias": "%s",
                  "providerId": "oidc",
                  "enabled": true,
                  "config": {
                    "authorizationUrl": "%s",
                    "tokenUrl": "%s",
                    "disableUserInfo": "true",
                    "logoutUrl": "%s",
                    "backchannelSupported": "true",
                    "clientId": "broker",
                    "clientSecret": "broker-secret",
                    "clientAuthMethod": "client_secret_post",
                    "defaultScope": "openid profile email",
                    "validateSignature": "false",
                    "syncMode": "FORCE"
                  }
                }
                """.formatted(AbstractIntegrationTest.KEYCLOAK_BROKER_IDP, browserBaseUrl + idpUrl + "/auth", backChannelUrl + "/token", backChannelUrl + "/logout");

        try(var httpClient = HttpClient.newHttpClient()) {
            var response = httpClient.send(HttpRequest.newBuilder(URI.create(keycloakBaseUrl() + "/admin/realms/" + AbstractIntegrationTest.KEYCLOAK_REALM + "/identity-provider/instances"))
                            .header("Authorization", "Bearer " + keycloakAdminToken(httpClient))
                            .header("Content-Type", "application/json")
                            .POST(HttpRequest.BodyPublishers.ofString(identityProvider))
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            if(response.statusCode() != 201) {
                throw new IllegalStateException("Could not create identity provider. Status: %s, body: %s".formatted(response.statusCode(), response.body()));
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException(e);
        }
    }

    private void attachLogger(Logger logger, GenericContainer<?> container) {
        ServiceStarter.logger.info("Attaching logger to container: {}", container.getContainerInfo().getName());
        Slf4jLogConsumer logConsumer = new Slf4jLogConsumer(logger);
        container.followOutput(logConsumer);
    }
}
