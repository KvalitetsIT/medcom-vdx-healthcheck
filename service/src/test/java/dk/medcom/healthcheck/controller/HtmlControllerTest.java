package dk.medcom.healthcheck.controller;

import dk.medcom.healthcheck.controller.model.HealthCheckModel;
import dk.medcom.healthcheck.service.HealthcheckService;
import dk.medcom.healthcheck.service.model.HealthcheckResult;
import dk.medcom.healthcheck.service.model.Status;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

public class HtmlControllerTest {
    private static final Status KEYCLOAK_OK = new Status(true, null, 0L);
    private HtmlController controller;
    private HealthcheckService healthcheckService;

    @BeforeEach
    public void setup() {
        healthcheckService = Mockito.mock(HealthcheckService.class);
        controller = new HtmlController(healthcheckService);
    }

    @Test
    public void testNullMessage() {
        var sts = new Status(true, null, 10L);
        var videoApi = new Status(true, null, 20L);
        var shortLink = new Status(true, null, 30L);
        var accessTokenForVideoApi = new Status(true, null, 40L);
        var smsStatus = new Status(true, null, 50L);
        var smsV2Status = new Status(true, null, 55L);
        var serviceResponse = new HealthcheckResult(sts, videoApi, shortLink, Optional.of(smsStatus), accessTokenForVideoApi, UUID.randomUUID(), KEYCLOAK_OK, KEYCLOAK_OK, KEYCLOAK_OK, null, KEYCLOAK_OK, Optional.of(smsV2Status));

        var healthCheckModel = new HealthCheckModel();
        healthCheckModel.setPhone("911");

        Mockito.when(healthcheckService.checkHealthWithProvisioningAndSms(healthCheckModel.getPhone())).thenReturn(serviceResponse);

        var result = controller.execute(healthCheckModel);
        assertNotNull(result);

        List<dk.medcom.healthcheck.controller.model.Status> statuList = (List<dk.medcom.healthcheck.controller.model.Status>) result.getModel().get("status");
        assertNotNull(statuList);

        assertEquals(11, statuList.size());
        assertEquals(new dk.medcom.healthcheck.controller.model.Status("Get token from STS", true,  10L, null), statuList.get(0));
        assertEquals(new dk.medcom.healthcheck.controller.model.Status("Create access token for VideoAPI", true, 40L, null), statuList.get(1));
        assertEquals(new dk.medcom.healthcheck.controller.model.Status("Create meeting in VideoAPI",  true,20L, null), statuList.get(2));
        assertEquals(new dk.medcom.healthcheck.controller.model.Status("Access shortlink page", true,  30L, null), statuList.get(3));
        assertEquals(new dk.medcom.healthcheck.controller.model.Status("Login to Keycloak (client credentials)", true, 0L, null), statuList.get(4));
        assertEquals(new dk.medcom.healthcheck.controller.model.Status("Login to Keycloak (test user)", true, 0L, null), statuList.get(5));
        assertEquals(new dk.medcom.healthcheck.controller.model.Status("Create meeting in VideoAPI v2", true, 0L, null), statuList.get(6));
        assertEquals(new dk.medcom.healthcheck.controller.model.Status("Access shortlink page (VideoAPI v2 meeting)", true, 0L, null), statuList.get(7));
        assertEquals(new dk.medcom.healthcheck.controller.model.Status("Send SMS", true,  50L, null), statuList.get(8));
        assertEquals(new dk.medcom.healthcheck.controller.model.Status("Send SMS (SMS API v2)", true, 55L, null), statuList.get(9));
        assertEquals(new dk.medcom.healthcheck.controller.model.Status("Total", true, 205L, null), statuList.get(10));
        assertEquals(serviceResponse.meetingUuid(), result.getModel().get("uuid"));
    }

    @Test
    public void testNullPhone() {
        var sts = new Status(true, null, 10L);
        var videoApi = new Status(true, null, 20L);
        var shortLink = new Status(true, null, 30L);
        var accessTokenForVideoApi = new Status(true, null, 40L);
        var serviceResponse = new HealthcheckResult(sts, videoApi, shortLink, Optional.empty(), accessTokenForVideoApi, UUID.randomUUID(), KEYCLOAK_OK, KEYCLOAK_OK, KEYCLOAK_OK, null, KEYCLOAK_OK, Optional.empty());

        Mockito.when(healthcheckService.checkHealthWithProvisioning()).thenReturn(serviceResponse);

        var result = controller.execute(new HealthCheckModel());
        assertNotNull(result);

        List<dk.medcom.healthcheck.controller.model.Status> statuList = (List<dk.medcom.healthcheck.controller.model.Status>) result.getModel().get("status");
        assertNotNull(statuList);

        assertEquals(9, statuList.size());
        assertEquals(new dk.medcom.healthcheck.controller.model.Status("Get token from STS", true,  10L, null), statuList.get(0));
        assertEquals(new dk.medcom.healthcheck.controller.model.Status("Create access token for VideoAPI", true, 40L, null), statuList.get(1));
        assertEquals(new dk.medcom.healthcheck.controller.model.Status("Create meeting in VideoAPI",  true,20L, null), statuList.get(2));
        assertEquals(new dk.medcom.healthcheck.controller.model.Status("Access shortlink page", true,  30L, null), statuList.get(3));
        assertEquals(new dk.medcom.healthcheck.controller.model.Status("Login to Keycloak (client credentials)", true, 0L, null), statuList.get(4));
        assertEquals(new dk.medcom.healthcheck.controller.model.Status("Login to Keycloak (test user)", true, 0L, null), statuList.get(5));
        assertEquals(new dk.medcom.healthcheck.controller.model.Status("Create meeting in VideoAPI v2", true, 0L, null), statuList.get(6));
        assertEquals(new dk.medcom.healthcheck.controller.model.Status("Access shortlink page (VideoAPI v2 meeting)", true, 0L, null), statuList.get(7));
        assertEquals(new dk.medcom.healthcheck.controller.model.Status("Total", true, 100L, null), statuList.get(8));
        assertEquals(serviceResponse.meetingUuid(), result.getModel().get("uuid"));
    }

    @Test
    public void testEmptyPhone() {
        var sts = new Status(true, null, 10L);
        var videoApi = new Status(true, null, 20L);
        var shortLink = new Status(true, null, 30L);
        var accessTokenForVideoApi = new Status(true, null, 40L);
        var serviceResponse = new HealthcheckResult(sts, videoApi, shortLink, Optional.empty(), accessTokenForVideoApi, UUID.randomUUID(), KEYCLOAK_OK, KEYCLOAK_OK, KEYCLOAK_OK, null, KEYCLOAK_OK, Optional.empty());

        var healthCheckModel = new HealthCheckModel();
        healthCheckModel.setPhone("");

        Mockito.when(healthcheckService.checkHealthWithProvisioning()).thenReturn(serviceResponse);

        var result = controller.execute(healthCheckModel);
        assertNotNull(result);

        List<dk.medcom.healthcheck.controller.model.Status> statuList = (List<dk.medcom.healthcheck.controller.model.Status>) result.getModel().get("status");
        assertNotNull(statuList);

        assertEquals(9, statuList.size());
        assertEquals(new dk.medcom.healthcheck.controller.model.Status("Get token from STS", true,  10L, null), statuList.get(0));
        assertEquals(new dk.medcom.healthcheck.controller.model.Status("Create access token for VideoAPI", true, 40L, null), statuList.get(1));
        assertEquals(new dk.medcom.healthcheck.controller.model.Status("Create meeting in VideoAPI",  true,20L, null), statuList.get(2));
        assertEquals(new dk.medcom.healthcheck.controller.model.Status("Access shortlink page", true,  30L, null), statuList.get(3));
        assertEquals(new dk.medcom.healthcheck.controller.model.Status("Login to Keycloak (client credentials)", true, 0L, null), statuList.get(4));
        assertEquals(new dk.medcom.healthcheck.controller.model.Status("Login to Keycloak (test user)", true, 0L, null), statuList.get(5));
        assertEquals(new dk.medcom.healthcheck.controller.model.Status("Create meeting in VideoAPI v2", true, 0L, null), statuList.get(6));
        assertEquals(new dk.medcom.healthcheck.controller.model.Status("Access shortlink page (VideoAPI v2 meeting)", true, 0L, null), statuList.get(7));
        assertEquals(new dk.medcom.healthcheck.controller.model.Status("Total", true, 100L, null), statuList.get(8));
        assertEquals(serviceResponse.meetingUuid(), result.getModel().get("uuid"));
    }

    @Test
    public void testSomeNullMessage() {
        var sts = new Status(true, null, 10L);
        var videoApi = new Status(true, null, 20L);
        var shortLink = new Status(false, "msg2", 30L);
        var accessTokenForVideoApi = new Status(false, "msg1", 40L);
        var serviceResponse = new HealthcheckResult(sts, videoApi, shortLink, Optional.empty(), accessTokenForVideoApi, UUID.randomUUID(), KEYCLOAK_OK, KEYCLOAK_OK, KEYCLOAK_OK, null, KEYCLOAK_OK, Optional.empty());

        Mockito.when(healthcheckService.checkHealthWithProvisioning()).thenReturn(serviceResponse);

        var result = controller.execute(null);
        assertNotNull(result);

        List<dk.medcom.healthcheck.controller.model.Status> statuList = (List<dk.medcom.healthcheck.controller.model.Status>) result.getModel().get("status");
        assertNotNull(statuList);

        assertEquals(9, statuList.size());
        assertEquals(new dk.medcom.healthcheck.controller.model.Status("Get token from STS", true,  10L, null), statuList.get(0));
        assertEquals(new dk.medcom.healthcheck.controller.model.Status("Create access token for VideoAPI", false, 40L, "msg1"), statuList.get(1));
        assertEquals(new dk.medcom.healthcheck.controller.model.Status("Create meeting in VideoAPI",  true,20L, null), statuList.get(2));
        assertEquals(new dk.medcom.healthcheck.controller.model.Status("Access shortlink page", false,  30L, "msg2"), statuList.get(3));
        assertEquals(new dk.medcom.healthcheck.controller.model.Status("Login to Keycloak (client credentials)", true, 0L, null), statuList.get(4));
        assertEquals(new dk.medcom.healthcheck.controller.model.Status("Login to Keycloak (test user)", true, 0L, null), statuList.get(5));
        assertEquals(new dk.medcom.healthcheck.controller.model.Status("Create meeting in VideoAPI v2", true, 0L, null), statuList.get(6));
        assertEquals(new dk.medcom.healthcheck.controller.model.Status("Access shortlink page (VideoAPI v2 meeting)", true, 0L, null), statuList.get(7));
        assertEquals(new dk.medcom.healthcheck.controller.model.Status("Total", false, 100L, "msg1,msg2"), statuList.get(8));
    }

    @Test
    public void testKeycloakFails() {
        var ok = new Status(true, null, 10L);
        var keycloakUser = new Status(false, "Wrong HTTP status from Keycloak: 401", 50L);
        var serviceResponse = new HealthcheckResult(ok, ok, ok, Optional.empty(), ok, UUID.randomUUID(), ok, keycloakUser, ok, null, ok, Optional.empty());

        Mockito.when(healthcheckService.checkHealthWithProvisioning()).thenReturn(serviceResponse);

        var result = controller.execute(null);

        List<dk.medcom.healthcheck.controller.model.Status> statuList = (List<dk.medcom.healthcheck.controller.model.Status>) result.getModel().get("status");
        assertEquals(9, statuList.size());
        assertEquals(new dk.medcom.healthcheck.controller.model.Status("Login to Keycloak (client credentials)", true, 10L, null), statuList.get(4));
        assertEquals(new dk.medcom.healthcheck.controller.model.Status("Login to Keycloak (test user)", false, 50L, "Wrong HTTP status from Keycloak: 401"), statuList.get(5));
        assertEquals(new dk.medcom.healthcheck.controller.model.Status("Create meeting in VideoAPI v2", true, 10L, null), statuList.get(6));
        assertEquals(new dk.medcom.healthcheck.controller.model.Status("Total", false, 120L, "Wrong HTTP status from Keycloak: 401"), statuList.get(8));
        assertEquals(false, result.getModel().get("allOk"));
    }

    @Test
    public void testVideoApiV2Fails() {
        var ok = new Status(true, null, 10L);
        var videoApiV2 = new Status(false, "401 Unauthorized", 20L);
        var serviceResponse = new HealthcheckResult(ok, ok, ok, Optional.empty(), ok, UUID.randomUUID(), ok, ok, videoApiV2, null, ok, Optional.empty());

        Mockito.when(healthcheckService.checkHealthWithProvisioning()).thenReturn(serviceResponse);

        var result = controller.execute(null);

        List<dk.medcom.healthcheck.controller.model.Status> statuList = (List<dk.medcom.healthcheck.controller.model.Status>) result.getModel().get("status");
        assertEquals(9, statuList.size());
        assertEquals(new dk.medcom.healthcheck.controller.model.Status("Create meeting in VideoAPI v2", false, 20L, "401 Unauthorized"), statuList.get(6));
        assertEquals(new dk.medcom.healthcheck.controller.model.Status("Total", false, 90L, "401 Unauthorized"), statuList.get(8));
        assertEquals(false, result.getModel().get("allOk"));
    }

    @Test
    public void testMeetingUuidV2InModel() {
        var ok = new Status(true, null, 10L);
        var meetingUuidV2 = UUID.randomUUID();
        var serviceResponse = new HealthcheckResult(ok, ok, ok, Optional.empty(), ok, UUID.randomUUID(), ok, ok, ok, meetingUuidV2, ok, Optional.empty());

        Mockito.when(healthcheckService.checkHealthWithProvisioning()).thenReturn(serviceResponse);

        var result = controller.execute(null);

        assertEquals(serviceResponse.meetingUuid(), result.getModel().get("uuid"));
        assertEquals(meetingUuidV2, result.getModel().get("uuidV2"));
    }

    @Test
    public void testShortLinkV2Fails() {
        var ok = new Status(true, null, 10L);
        var shortLinkV2 = new Status(false, "Wrong HTTP status from short link: 404", 20L);
        var serviceResponse = new HealthcheckResult(ok, ok, ok, Optional.empty(), ok, UUID.randomUUID(), ok, ok, ok, UUID.randomUUID(), shortLinkV2, Optional.empty());

        Mockito.when(healthcheckService.checkHealthWithProvisioning()).thenReturn(serviceResponse);

        var result = controller.execute(null);

        List<dk.medcom.healthcheck.controller.model.Status> statuList = (List<dk.medcom.healthcheck.controller.model.Status>) result.getModel().get("status");
        assertEquals(9, statuList.size());
        assertEquals(new dk.medcom.healthcheck.controller.model.Status("Access shortlink page (VideoAPI v2 meeting)", false, 20L, "Wrong HTTP status from short link: 404"), statuList.get(7));
        assertEquals(new dk.medcom.healthcheck.controller.model.Status("Total", false, 90L, "Wrong HTTP status from short link: 404"), statuList.get(8));
        assertEquals(false, result.getModel().get("allOk"));
    }

    @Test
    public void testSmsV2Fails() {
        var ok = new Status(true, null, 10L);
        var smsV2 = new Status(false, "401 Unauthorized", 20L);
        var serviceResponse = new HealthcheckResult(ok, ok, ok, Optional.of(ok), ok, UUID.randomUUID(), ok, ok, ok, UUID.randomUUID(), ok, Optional.of(smsV2));

        var healthCheckModel = new HealthCheckModel();
        healthCheckModel.setPhone("911");
        Mockito.when(healthcheckService.checkHealthWithProvisioningAndSms("911")).thenReturn(serviceResponse);

        var result = controller.execute(healthCheckModel);

        List<dk.medcom.healthcheck.controller.model.Status> statuList = (List<dk.medcom.healthcheck.controller.model.Status>) result.getModel().get("status");
        assertEquals(11, statuList.size());
        assertEquals(new dk.medcom.healthcheck.controller.model.Status("Send SMS", true, 10L, null), statuList.get(8));
        assertEquals(new dk.medcom.healthcheck.controller.model.Status("Send SMS (SMS API v2)", false, 20L, "401 Unauthorized"), statuList.get(9));
        assertEquals(new dk.medcom.healthcheck.controller.model.Status("Total", false, 110L, "401 Unauthorized"), statuList.get(10));
    }
}
