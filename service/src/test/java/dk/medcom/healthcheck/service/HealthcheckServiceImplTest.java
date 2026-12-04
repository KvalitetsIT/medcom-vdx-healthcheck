package dk.medcom.healthcheck.service;

import dk.medcom.healthcheck.client.Result;
import dk.medcom.healthcheck.client.keycloak.KeycloakClient;
import dk.medcom.healthcheck.client.security.AuthorizationClient;
import dk.medcom.healthcheck.client.security.StsClient;
import dk.medcom.healthcheck.client.security.TokenEncoder;
import dk.medcom.healthcheck.client.security.model.AccessToken;
import dk.medcom.healthcheck.client.shortlink.ShortLinkClient;
import dk.medcom.healthcheck.client.sms.SmsClient;
import dk.medcom.healthcheck.client.sms.model.SmsRequest;
import dk.medcom.healthcheck.client.sms.model.SmsResponse;
import dk.medcom.healthcheck.client.sms.model.SmsStatus;
import dk.medcom.healthcheck.client.videoapi.VideoApiClient;
import dk.medcom.healthcheck.client.videoapi.model.CreateMeeting;
import dk.medcom.healthcheck.client.videoapi.model.Meeting;
import dk.medcom.healthcheck.client.videoapi.model.SchedulingInfo;
import dk.medcom.healthcheck.service.model.Status;
import org.apache.cxf.ws.security.tokenstore.SecurityToken;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.time.OffsetDateTime;
import java.util.Collections;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.times;

public class HealthcheckServiceImplTest {
    private static final String KEYCLOAK_ACCESS_TOKEN = "keycloak-token";
    private static final String SHORT_LINK_V2 = "https://short.link/v2";
    private final Meeting meetingV2 = new Meeting();
    private HealthcheckService healthcheckService;
    private ShortLinkClient shortLinkClient;
    private StsClient stsClient;
    private AuthorizationClient authorizationClient;
    private VideoApiClient videoApiClient;
    private TokenEncoder tokenEncoder;
    private AuthorizationClient smsAuthorizationClient;
    private SmsClient smsClient;
    private KeycloakClient keycloakClientCredentialsClient;
    private KeycloakClient keycloakUserClient;
    private SmsClient smsV2Client;

    @BeforeEach
    public void setup() {
        meetingV2.setUuid(UUID.randomUUID());
        meetingV2.setShortLink(SHORT_LINK_V2);
        stsClient = Mockito.mock(StsClient.class);
        shortLinkClient = Mockito.mock(ShortLinkClient.class);
        Mockito.when(shortLinkClient.getShortLink(SHORT_LINK_V2)).thenReturn(new Result<>(45L, null));
        authorizationClient = Mockito.mock(AuthorizationClient.class);
        videoApiClient = Mockito.mock(VideoApiClient.class);
        tokenEncoder = Mockito.mock(TokenEncoder.class);
        smsAuthorizationClient = Mockito.mock(AuthorizationClient.class);
        smsClient = Mockito.mock(SmsClient.class);

        keycloakClientCredentialsClient = Mockito.mock(KeycloakClient.class);
        keycloakUserClient = Mockito.mock(KeycloakClient.class);
        Mockito.when(keycloakClientCredentialsClient.login()).thenReturn(new Result<>(15L, KEYCLOAK_ACCESS_TOKEN));
        Mockito.when(keycloakUserClient.login()).thenReturn(new Result<>(25L, "user-token"));

        Mockito.when(videoApiClient.createMeetingV2(Mockito.eq(KEYCLOAK_ACCESS_TOKEN), Mockito.any())).thenReturn(new Result<>(35L, meetingV2));
        Mockito.when(videoApiClient.closeMeetingV2(KEYCLOAK_ACCESS_TOKEN, meetingV2.getUuid())).thenReturn(new Result<>(5L, meetingV2));

        smsV2Client = Mockito.mock(SmsClient.class);
        Mockito.when(smsV2Client.sendSms(Mockito.eq(KEYCLOAK_ACCESS_TOKEN), Mockito.eq(meetingV2.getUuid()), Mockito.any())).thenReturn(new Result<>(55L, new SmsResponse()));

        healthcheckService = new HealthcheckServiceImpl(stsClient, shortLinkClient, authorizationClient, videoApiClient, tokenEncoder, smsAuthorizationClient, smsClient, keycloakClientCredentialsClient, keycloakUserClient, smsV2Client);
    }

    @Test
    public void testAllOk() {
        var stsResponse = new Result<>(10L, new SecurityToken());
        Mockito.when(stsClient.requestToken()).thenReturn(stsResponse);

        var token = "TOKEN";
        Mockito.when(tokenEncoder.encode(stsResponse.result())).thenReturn(token);

        var accessToken = new AccessToken();
        accessToken.setAccessToken(UUID.randomUUID());
        var accessTokenResponse = new Result<>(20L, accessToken);
        Mockito.when(authorizationClient.authorize(token)).thenReturn(accessTokenResponse);

        var meeting = new Meeting();
        meeting.setShortLink(UUID.randomUUID().toString());
        var videoApiResponse = new Result<>(30L, meeting);
        Mockito.when(videoApiClient.createMeetingV1(Mockito.eq(accessToken.getAccessToken().toString()), Mockito.any())).thenReturn(videoApiResponse);

        var shortLinkResponse = new Result<Void>(40L, null);
        Mockito.when(shortLinkClient.getShortLink(meeting.getShortLink())).thenReturn(shortLinkResponse);

        var result = healthcheckService.checkHealth();
        assertNotNull(result);
        assertStatusOk(result.sts(), stsResponse.responseTime());
        assertStatusOk(result.accessTokenForVideoApi(), accessTokenResponse.responseTime());
        assertStatusOk(result.videoAPi(), videoApiResponse.responseTime());
        assertStatusOk(result.shortLink(), shortLinkResponse.responseTime());

        Mockito.verify(stsClient, times(1)).requestToken();
        Mockito.verify(tokenEncoder, times(1)).encode(stsResponse.result());
        Mockito.verify(authorizationClient, times(1)).authorize(token);
        Mockito.verify(videoApiClient, times(1)).createMeetingV1(Mockito.eq(accessToken.getAccessToken().toString()), Mockito.any());
        Mockito.verify(shortLinkClient, times(1)).getShortLink(meeting.getShortLink());
        Mockito.verify(videoApiClient, times(1)).closeMeetingV1(Mockito.eq(accessToken.getAccessToken().toString()), Mockito.any());

        Mockito.verify(shortLinkClient, times(1)).getShortLink(SHORT_LINK_V2);
        Mockito.verify(videoApiClient, times(1)).createMeetingV2(Mockito.eq(KEYCLOAK_ACCESS_TOKEN), Mockito.any());
        Mockito.verify(videoApiClient, times(1)).closeMeetingV2(KEYCLOAK_ACCESS_TOKEN, meetingV2.getUuid());
        Mockito.verifyNoMoreInteractions(stsClient, tokenEncoder, authorizationClient, videoApiClient, shortLinkClient);
    }


    @Test
    public void testBothKeycloakLoginsAreCalledEvenIfStsFails() {
        Mockito.when(stsClient.requestToken()).thenReturn(new Result<>(false, "STS ERROR", 10L, null));

        var result = healthcheckService.checkHealth();

        assertStatusOk(result.keycloakClientCredentials(), 15L);
        assertStatusOk(result.keycloakUser(), 25L);
        assertStatusNotOk(result.sts(), 10L);
        Mockito.verify(keycloakClientCredentialsClient, times(1)).login();
        Mockito.verify(keycloakUserClient, times(1)).login();
    }

    @Test
    public void testKeycloakUserFailsClientCredentialsOk() {
        Mockito.when(stsClient.requestToken()).thenReturn(new Result<>(false, "STS ERROR", 10L, null));
        Mockito.when(keycloakUserClient.login()).thenReturn(new Result<>(false, "Wrong HTTP status from Keycloak: 401", 25L, null));

        var result = healthcheckService.checkHealth();

        assertStatusOk(result.keycloakClientCredentials(), 15L);
        assertStatusNotOk(result.keycloakUser(), 25L);
        assertEquals("Wrong HTTP status from Keycloak: 401", result.keycloakUser().message());
    }


    @Test
    public void testVideoApiV2Ok() {
        Mockito.when(stsClient.requestToken()).thenReturn(new Result<>(false, "STS ERROR", 10L, null));

        var result = healthcheckService.checkHealth();

        assertStatusOk(result.videoApiV2(), 35L);
        assertStatusOk(result.keycloakClientCredentials(), 15L);
        assertEquals(meetingV2.getUuid(), result.meetingUuidV2());

        var createMeeting = ArgumentCaptor.forClass(CreateMeeting.class);
        Mockito.verify(keycloakClientCredentialsClient, times(1)).login();
        Mockito.verify(videoApiClient, times(1)).createMeetingV2(Mockito.eq(KEYCLOAK_ACCESS_TOKEN), createMeeting.capture());
        Mockito.verify(videoApiClient, times(1)).closeMeetingV2(KEYCLOAK_ACCESS_TOKEN, meetingV2.getUuid());
        Mockito.verifyNoMoreInteractions(videoApiClient);
        assertEquals("healthcheck", createMeeting.getValue().getProjectCode());
    }

    @Test
    public void testVideoApiV2MeetingNotClosedWhenProvisioning() {
        Mockito.when(stsClient.requestToken()).thenReturn(new Result<>(false, "STS ERROR", 10L, null));

        var result = healthcheckService.checkHealthWithProvisioning();

        assertStatusOk(result.videoApiV2(), 35L);
        assertEquals(meetingV2.getUuid(), result.meetingUuidV2());
        Mockito.verify(videoApiClient, times(1)).createMeetingV2(Mockito.eq(KEYCLOAK_ACCESS_TOKEN), Mockito.any());
        Mockito.verifyNoMoreInteractions(videoApiClient);
    }

    @Test
    public void testVideoApiV2NotCalledWhenKeycloakLoginFails() {
        Mockito.when(stsClient.requestToken()).thenReturn(new Result<>(false, "STS ERROR", 10L, null));
        Mockito.when(keycloakClientCredentialsClient.login()).thenReturn(new Result<>(false, "Wrong HTTP status from Keycloak: 401", 15L, null));

        var result = healthcheckService.checkHealth();

        assertStatusNotOk(result.keycloakClientCredentials(), 15L);
        assertStatusNotOk(result.videoApiV2(), 0L);
        assertEquals("Not called due to previous error.", result.videoApiV2().message());
        assertNull(result.meetingUuidV2());
        Mockito.verifyNoInteractions(videoApiClient);
    }

    @Test
    public void testVideoApiV2CreateMeetingFails() {
        Mockito.when(stsClient.requestToken()).thenReturn(new Result<>(false, "STS ERROR", 10L, null));
        Mockito.when(videoApiClient.createMeetingV2(Mockito.eq(KEYCLOAK_ACCESS_TOKEN), Mockito.any())).thenReturn(new Result<>(false, "401 Unauthorized", 35L, null));

        var result = healthcheckService.checkHealth();

        assertStatusNotOk(result.videoApiV2(), 35L);
        assertEquals("401 Unauthorized", result.videoApiV2().message());
        assertNull(result.meetingUuidV2());
        Mockito.verify(videoApiClient, times(0)).closeMeetingV2(Mockito.any(), Mockito.any());
    }

    @Test
    public void testShortLinkV2Ok() {
        Mockito.when(stsClient.requestToken()).thenReturn(new Result<>(false, "STS ERROR", 10L, null));

        var result = healthcheckService.checkHealth();

        assertStatusOk(result.shortLinkV2(), 45L);
        Mockito.verify(shortLinkClient, times(1)).getShortLink(SHORT_LINK_V2);
        Mockito.verifyNoMoreInteractions(shortLinkClient);
    }

    @Test
    public void testShortLinkV2Fails() {
        Mockito.when(stsClient.requestToken()).thenReturn(new Result<>(false, "STS ERROR", 10L, null));
        Mockito.when(shortLinkClient.getShortLink(SHORT_LINK_V2)).thenReturn(new Result<>(false, "Wrong HTTP status from short link: 404", 45L, null));

        var result = healthcheckService.checkHealth();

        assertStatusOk(result.videoApiV2(), 35L);
        assertStatusNotOk(result.shortLinkV2(), 45L);
        assertEquals("Wrong HTTP status from short link: 404", result.shortLinkV2().message());
    }

    @Test
    public void testShortLinkV2NotCalledWhenCreateMeetingV2Fails() {
        Mockito.when(stsClient.requestToken()).thenReturn(new Result<>(false, "STS ERROR", 10L, null));
        Mockito.when(videoApiClient.createMeetingV2(Mockito.eq(KEYCLOAK_ACCESS_TOKEN), Mockito.any())).thenReturn(new Result<>(false, "401 Unauthorized", 35L, null));

        var result = healthcheckService.checkHealth();

        assertStatusNotOk(result.shortLinkV2(), 0L);
        assertEquals("Not called due to previous error.", result.shortLinkV2().message());
        Mockito.verifyNoInteractions(shortLinkClient);
    }

    @Test
    public void testSmsV2NotSentWithoutPhone() {
        Mockito.when(stsClient.requestToken()).thenReturn(new Result<>(false, "STS ERROR", 10L, null));

        var result = healthcheckService.checkHealthWithProvisioning();

        assertTrue(result.smsV2().isEmpty());
        Mockito.verifyNoInteractions(smsV2Client);
    }

    @Test
    public void testSmsV2SentWithPhone() {
        Mockito.when(stsClient.requestToken()).thenReturn(new Result<>(false, "STS ERROR", 10L, null));

        var result = healthcheckService.checkHealthWithProvisioningAndSms("911");

        assertTrue(result.smsV2().isPresent());
        assertStatusOk(result.smsV2().get(), 55L);

        var smsRequest = ArgumentCaptor.forClass(SmsRequest.class);
        Mockito.verify(smsV2Client, times(1)).sendSms(Mockito.eq(KEYCLOAK_ACCESS_TOKEN), Mockito.eq(meetingV2.getUuid()), smsRequest.capture());
        Mockito.verifyNoMoreInteractions(smsV2Client);
        Mockito.verifyNoInteractions(smsClient);
        assertEquals("911", smsRequest.getValue().getTo());
        assertEquals("Test message from health check service (v2)", smsRequest.getValue().getMessage());
        // Meeting must stay open, as the SMS status is read later together with the provision status.
        Mockito.verify(videoApiClient, times(0)).closeMeetingV2(Mockito.any(), Mockito.any());
    }

    @Test
    public void testSmsV2NotSentWhenCreateMeetingV2Fails() {
        Mockito.when(stsClient.requestToken()).thenReturn(new Result<>(false, "STS ERROR", 10L, null));
        Mockito.when(videoApiClient.createMeetingV2(Mockito.eq(KEYCLOAK_ACCESS_TOKEN), Mockito.any())).thenReturn(new Result<>(false, "401 Unauthorized", 35L, null));

        var result = healthcheckService.checkHealthWithProvisioningAndSms("911");

        assertTrue(result.smsV2().isPresent());
        assertStatusNotOk(result.smsV2().get(), 0L);
        Mockito.verifyNoInteractions(smsV2Client);
    }

    @Test
    public void testGetStatusV2() {
        var schedulingInfo = new SchedulingInfo("AWAITS_PROVISION", OffsetDateTime.now(), null);
        Mockito.when(videoApiClient.readSchedulingInfoV2(KEYCLOAK_ACCESS_TOKEN, meetingV2.getUuid())).thenReturn(new Result<>(30L, schedulingInfo));

        var smsStatus = new SmsStatus();
        smsStatus.setStatus("DELIVERED");
        Mockito.when(smsV2Client.getStatus(KEYCLOAK_ACCESS_TOKEN, meetingV2.getUuid())).thenReturn(new Result<>(10L, Collections.singletonList(smsStatus)));

        var result = healthcheckService.getStatusV2(meetingV2.getUuid());

        assertEquals("AWAITS_PROVISION", result.provisionStatus().status());
        assertEquals(0, result.provisionStatus().timeToProvision());
        assertEquals("DELIVERED", result.smsStatus().status());

        Mockito.verify(keycloakClientCredentialsClient, times(1)).login();
        Mockito.verify(videoApiClient, times(1)).readSchedulingInfoV2(KEYCLOAK_ACCESS_TOKEN, meetingV2.getUuid());
        Mockito.verify(smsV2Client, times(1)).getStatus(KEYCLOAK_ACCESS_TOKEN, meetingV2.getUuid());
        Mockito.verifyNoMoreInteractions(videoApiClient, smsV2Client);
        Mockito.verifyNoInteractions(stsClient, authorizationClient, smsAuthorizationClient, smsClient);
    }

    @Test
    public void testGetStatusV2SmsNotFound() {
        var now = OffsetDateTime.now();
        var schedulingInfo = new SchedulingInfo("PROVISIONED_OK", now.minusMinutes(10), now);
        Mockito.when(videoApiClient.readSchedulingInfoV2(KEYCLOAK_ACCESS_TOKEN, meetingV2.getUuid())).thenReturn(new Result<>(30L, schedulingInfo));
        Mockito.when(smsV2Client.getStatus(KEYCLOAK_ACCESS_TOKEN, meetingV2.getUuid())).thenThrow(WebClientResponseException.NotFound.class);

        var result = healthcheckService.getStatusV2(meetingV2.getUuid());

        assertEquals("PROVISIONED_OK", result.provisionStatus().status());
        assertEquals(600000, result.provisionStatus().timeToProvision());
        assertEquals("SMS NOT FOUND OR NOT SEND", result.smsStatus().status());
        Mockito.verify(videoApiClient, times(1)).closeMeetingV2(KEYCLOAK_ACCESS_TOKEN, meetingV2.getUuid());
    }

    @Test
    public void testGetStatusV2SmsError() {
        var schedulingInfo = new SchedulingInfo("AWAITS_PROVISION", OffsetDateTime.now(), null);
        Mockito.when(videoApiClient.readSchedulingInfoV2(KEYCLOAK_ACCESS_TOKEN, meetingV2.getUuid())).thenReturn(new Result<>(30L, schedulingInfo));
        Mockito.when(smsV2Client.getStatus(KEYCLOAK_ACCESS_TOKEN, meetingV2.getUuid())).thenReturn(new Result<>(false, "error", 10L, null));

        var result = healthcheckService.getStatusV2(meetingV2.getUuid());

        assertEquals("AWAITS_PROVISION", result.provisionStatus().status());
        assertEquals("ERROR GETTING STATUS", result.smsStatus().status());
    }

    @Test
    public void testGetStatusV2KeycloakLoginFails() {
        Mockito.when(keycloakClientCredentialsClient.login()).thenReturn(new Result<>(false, "Wrong HTTP status from Keycloak: 401", 15L, null));

        var result = healthcheckService.getStatusV2(meetingV2.getUuid());

        assertEquals("ERROR GETTING STATUS", result.provisionStatus().status());
        assertEquals("ERROR GETTING STATUS", result.smsStatus().status());
        Mockito.verifyNoInteractions(videoApiClient, smsV2Client);
    }

    @Test
    public void testGetProvisionStatusV2CloseMeetingOnProvisionedOk() {
        var now = OffsetDateTime.now();
        var schedulingInfo = new SchedulingInfo("PROVISIONED_OK", now.minusMinutes(10), now);
        Mockito.when(videoApiClient.readSchedulingInfoV2(KEYCLOAK_ACCESS_TOKEN, meetingV2.getUuid())).thenReturn(new Result<>(30L, schedulingInfo));

        var result = healthcheckService.getProvisionStatusV2(meetingV2.getUuid());

        assertEquals("PROVISIONED_OK", result.status());
        assertEquals(600000, result.timeToProvision());
        Mockito.verify(keycloakClientCredentialsClient, times(1)).login();
        Mockito.verify(videoApiClient, times(1)).readSchedulingInfoV2(KEYCLOAK_ACCESS_TOKEN, meetingV2.getUuid());
        Mockito.verify(videoApiClient, times(1)).closeMeetingV2(KEYCLOAK_ACCESS_TOKEN, meetingV2.getUuid());
        Mockito.verifyNoMoreInteractions(videoApiClient);
        Mockito.verifyNoInteractions(stsClient, authorizationClient);
    }

    @Test
    public void testGetProvisionStatusV2NotProvisioned() {
        var schedulingInfo = new SchedulingInfo("AWAITS_PROVISION", OffsetDateTime.now(), null);
        Mockito.when(videoApiClient.readSchedulingInfoV2(KEYCLOAK_ACCESS_TOKEN, meetingV2.getUuid())).thenReturn(new Result<>(30L, schedulingInfo));

        var result = healthcheckService.getProvisionStatusV2(meetingV2.getUuid());

        assertEquals("AWAITS_PROVISION", result.status());
        assertEquals(0, result.timeToProvision());
        Mockito.verify(videoApiClient, times(0)).closeMeetingV2(Mockito.any(), Mockito.any());
    }

    @Test
    public void testGetProvisionStatusV2KeycloakLoginFails() {
        Mockito.when(keycloakClientCredentialsClient.login()).thenReturn(new Result<>(false, "Wrong HTTP status from Keycloak: 401", 15L, null));

        var result = healthcheckService.getProvisionStatusV2(meetingV2.getUuid());

        assertEquals("ERROR GETTING STATUS", result.status());
        Mockito.verifyNoInteractions(videoApiClient);
    }

    @Test
    public void testAllStsNotOk() {
        var stsResponse = new Result<SecurityToken>(false, "STS ERROR", 10L, null);
        Mockito.when(stsClient.requestToken()).thenReturn(stsResponse);

        var token = "TOKEN";
        Mockito.when(tokenEncoder.encode(stsResponse.result())).thenReturn(token);

        var result = healthcheckService.checkHealth();
        assertNotNull(result);
        assertStatusNotOk(result.sts(), stsResponse.responseTime());
        assertStatusNotOk(result.accessTokenForVideoApi(), 0L);
        assertStatusNotOk(result.videoAPi(), 0L);
        assertStatusNotOk(result.shortLink(), 0L);

        Mockito.verify(stsClient, times(1)).requestToken();

        Mockito.verify(shortLinkClient, times(1)).getShortLink(SHORT_LINK_V2);
        Mockito.verify(videoApiClient, times(1)).createMeetingV2(Mockito.eq(KEYCLOAK_ACCESS_TOKEN), Mockito.any());
        Mockito.verify(videoApiClient, times(1)).closeMeetingV2(KEYCLOAK_ACCESS_TOKEN, meetingV2.getUuid());
        Mockito.verifyNoMoreInteractions(stsClient, tokenEncoder, authorizationClient, videoApiClient, shortLinkClient);
    }

    @Test
    public void testGetProvisionStatus() {
        var input = UUID.randomUUID();
        var expectedStatus = "SOME_STATUS";
        var stsResponse = new Result<>(10L, new SecurityToken());
        Mockito.when(stsClient.requestToken()).thenReturn(stsResponse);

        var token = "TOKEN";
        Mockito.when(tokenEncoder.encode(stsResponse.result())).thenReturn(token);

        var accessToken = new AccessToken();
        accessToken.setAccessToken(UUID.randomUUID());
        var accessTokenResponse = new Result<>(20L, accessToken);
        Mockito.when(authorizationClient.authorize(token)).thenReturn(accessTokenResponse);

        var now = OffsetDateTime.now();
        var schedulingInfo = new SchedulingInfo(expectedStatus, now.minusMinutes(10), null);
        var videoApiResponse = new Result<>(30L, schedulingInfo);
        Mockito.when(videoApiClient.readSchedulingInfoV1(Mockito.eq(accessToken.getAccessToken().toString()), Mockito.any())).thenReturn(videoApiResponse);

        var result = healthcheckService.getProvisionStatus(input);
        assertNotNull(result);
        assertEquals(expectedStatus, result.status());
        assertEquals(0, result.timeToProvision());

        Mockito.verify(stsClient, times(1)).requestToken();
        Mockito.verify(tokenEncoder, times(1)).encode(stsResponse.result());
        Mockito.verify(authorizationClient, times(1)).authorize(token);
        Mockito.verify(videoApiClient, times(1)).readSchedulingInfoV1(Mockito.eq(accessToken.getAccessToken().toString()), Mockito.eq(input));

        Mockito.verifyNoMoreInteractions(stsClient, tokenEncoder, authorizationClient, videoApiClient, shortLinkClient);
    }

    @Test
    public void testGetStatus() {
        var input = UUID.randomUUID();
        var expectedStatus = "SOME_STATUS";
        var stsResponse = new Result<>(10L, new SecurityToken());
        Mockito.when(stsClient.requestToken()).thenReturn(stsResponse);

        var token = "TOKEN";
        Mockito.when(tokenEncoder.encode(stsResponse.result())).thenReturn(token);

        var accessToken = new AccessToken();
        accessToken.setAccessToken(UUID.randomUUID());
        var accessTokenResponse = new Result<>(20L, accessToken);
        Mockito.when(authorizationClient.authorize(token)).thenReturn(accessTokenResponse);

        var smsAccessToken = new AccessToken();
        smsAccessToken.setAccessToken(UUID.randomUUID());
        var smsAccessTokenResponse = new Result<>(20L, smsAccessToken);
        Mockito.when(smsAuthorizationClient.authorize(token)).thenReturn(smsAccessTokenResponse);

        var now = OffsetDateTime.now();
        var schedulingInfo = new SchedulingInfo(expectedStatus, now.minusMinutes(10), null);
        var videoApiResponse = new Result<>(30L, schedulingInfo);
        Mockito.when(videoApiClient.readSchedulingInfoV1(Mockito.eq(accessToken.getAccessToken().toString()), Mockito.any())).thenReturn(videoApiResponse);

        var smsStatus = new SmsStatus();
        smsStatus.setStatus("DELIVERED");
        var r = new Result<>(10L, Collections.singletonList(smsStatus));
        Mockito.when(smsClient.getStatus(Mockito.eq(smsAccessToken.getAccessToken().toString()), Mockito.any())).thenReturn(r);

        var result = healthcheckService.getStatus(input);
        assertNotNull(result);
        assertEquals(expectedStatus, result.provisionStatus().status());
        assertEquals(0, result.provisionStatus().timeToProvision());
        assertEquals(smsStatus.getStatus(), result.smsStatus().status());

        Mockito.verify(stsClient, times(1)).requestToken();
        Mockito.verify(tokenEncoder, times(2)).encode(stsResponse.result());
        Mockito.verify(authorizationClient, times(1)).authorize(token);
        Mockito.verify(videoApiClient, times(1)).readSchedulingInfoV1(Mockito.eq(accessToken.getAccessToken().toString()), Mockito.eq(input));
        Mockito.verify(smsAuthorizationClient, times(1)).authorize(token);
        Mockito.verify(smsClient, times(1)).getStatus(Mockito.eq(smsAccessToken.getAccessToken().toString()), Mockito.eq(input));

        Mockito.verifyNoMoreInteractions(stsClient, tokenEncoder, authorizationClient, videoApiClient, shortLinkClient, smsClient, smsAuthorizationClient);
    }


    @Test
    public void testGetProvisionStatusCloseMeetingOnProvisionedOk() {
        var input = UUID.randomUUID();
        var expectedStatus = "PROVISIONED_OK";
        var stsResponse = new Result<>(10L, new SecurityToken());
        Mockito.when(stsClient.requestToken()).thenReturn(stsResponse);

        var token = "TOKEN";
        Mockito.when(tokenEncoder.encode(stsResponse.result())).thenReturn(token);

        var accessToken = new AccessToken();
        accessToken.setAccessToken(UUID.randomUUID());
        var accessTokenResponse = new Result<>(20L, accessToken);
        Mockito.when(authorizationClient.authorize(token)).thenReturn(accessTokenResponse);

        var now = OffsetDateTime.now();
        var schedulingInfo = new SchedulingInfo(expectedStatus, now.minusMinutes(10), now);
        var schedulingInfoResponse = new Result<>(30L, schedulingInfo);
        Mockito.when(videoApiClient.readSchedulingInfoV1(Mockito.eq(accessToken.getAccessToken().toString()), Mockito.any())).thenReturn(schedulingInfoResponse);

        var result = healthcheckService.getProvisionStatus(input);
        assertNotNull(result);
        assertEquals(expectedStatus, result.status());
        assertEquals(600000, result.timeToProvision());

        Mockito.verify(stsClient, times(1)).requestToken();
        Mockito.verify(tokenEncoder, times(1)).encode(stsResponse.result());
        Mockito.verify(authorizationClient, times(1)).authorize(token);
        Mockito.verify(videoApiClient, times(1)).readSchedulingInfoV1(Mockito.eq(accessToken.getAccessToken().toString()), Mockito.eq(input));
        Mockito.verify(videoApiClient, times(1)).closeMeetingV1(Mockito.eq(accessToken.getAccessToken().toString()), Mockito.eq(input));

        Mockito.verifyNoMoreInteractions(stsClient, tokenEncoder, authorizationClient, videoApiClient, shortLinkClient);
    }

    @Test
    public void testGetProvisionStatusSomeError() {
        var input = UUID.randomUUID();
        var apiStatus = "SOME_STATUS";
        var stsResponse = new Result<>(10L, new SecurityToken());
        Mockito.when(stsClient.requestToken()).thenReturn(stsResponse);

        var token = "TOKEN";
        Mockito.when(tokenEncoder.encode(stsResponse.result())).thenReturn(token);

        var accessToken = new AccessToken();
        accessToken.setAccessToken(UUID.randomUUID());
        var accessTokenResponse = new Result<>(20L, accessToken);
        Mockito.when(authorizationClient.authorize(token)).thenReturn(accessTokenResponse);

        var now = OffsetDateTime.now();
        var schedulingInfo = new SchedulingInfo(apiStatus, now.minusMinutes(10), now);
        var videoApiResponse = new Result<>(false, "some_message", 30L, schedulingInfo);
        Mockito.when(videoApiClient.readSchedulingInfoV1(Mockito.eq(accessToken.getAccessToken().toString()), Mockito.any())).thenReturn(videoApiResponse);

        var result = healthcheckService.getProvisionStatus(input);
        assertNotNull(result);
        assertEquals("ERROR GETTING STATUS", result.status());
        assertEquals(0, result.timeToProvision());

        Mockito.verify(stsClient, times(1)).requestToken();
        Mockito.verify(tokenEncoder, times(1)).encode(stsResponse.result());
        Mockito.verify(authorizationClient, times(1)).authorize(token);
        Mockito.verify(videoApiClient, times(1)).readSchedulingInfoV1(Mockito.eq(accessToken.getAccessToken().toString()), Mockito.eq(input));

        Mockito.verifyNoMoreInteractions(stsClient, tokenEncoder, authorizationClient, videoApiClient, shortLinkClient);
    }

    @Test
    public void testGetProvisionStatusSmsError() {
        var input = UUID.randomUUID();
        var apiStatus = "SOME_STATUS";
        var stsResponse = new Result<>(10L, new SecurityToken());
        Mockito.when(stsClient.requestToken()).thenReturn(stsResponse);

        var token = "TOKEN";
        Mockito.when(tokenEncoder.encode(stsResponse.result())).thenReturn(token);

        var accessToken = new AccessToken();
        accessToken.setAccessToken(UUID.randomUUID());
        var accessTokenResponse = new Result<>(20L, accessToken);
        Mockito.when(authorizationClient.authorize(token)).thenReturn(accessTokenResponse);

        var smsAccessToken = new AccessToken();
        smsAccessToken.setAccessToken(UUID.randomUUID());
        var smsAccessTokenResponse = new Result<>(20L, smsAccessToken);
        Mockito.when(smsAuthorizationClient.authorize(token)).thenReturn(smsAccessTokenResponse);

        var now = OffsetDateTime.now();
        var schedulingInfo = new SchedulingInfo(apiStatus, now.minusMinutes(10), now);
        var videoApiResponse = new Result<>(false, "some_message", 30L, schedulingInfo);
        Mockito.when(videoApiClient.readSchedulingInfoV1(Mockito.eq(accessToken.getAccessToken().toString()), Mockito.any())).thenReturn(videoApiResponse);

        var smsStatus = new SmsStatus();
        smsStatus.setStatus("DELIVERED");
        var r = new Result<>(false, "error", 10L, Collections.singletonList(smsStatus));
        Mockito.when(smsClient.getStatus(Mockito.eq(smsAccessToken.getAccessToken().toString()), Mockito.any())).thenReturn(r);

        var result = healthcheckService.getStatus(input);
        assertNotNull(result);
        assertEquals("ERROR GETTING STATUS", result.provisionStatus().status());
        assertEquals(0, result.provisionStatus().timeToProvision());
        assertEquals("ERROR GETTING STATUS", result.smsStatus().status());

        Mockito.verify(stsClient, times(1)).requestToken();
        Mockito.verify(tokenEncoder, times(2)).encode(stsResponse.result());
        Mockito.verify(authorizationClient, times(1)).authorize(token);
        Mockito.verify(videoApiClient, times(1)).readSchedulingInfoV1(Mockito.eq(accessToken.getAccessToken().toString()), Mockito.eq(input));
        Mockito.verify(smsAuthorizationClient, times(1)).authorize(token);
        Mockito.verify(smsClient, times(1)).getStatus(Mockito.eq(smsAccessToken.getAccessToken().toString()), Mockito.eq(input));

        Mockito.verifyNoMoreInteractions(stsClient, tokenEncoder, authorizationClient, videoApiClient, shortLinkClient);
    }

    @Test
    public void testGetProvisionStatusSmsNotFound() {
        var input = UUID.randomUUID();
        var apiStatus = "SOME_STATUS";
        var stsResponse = new Result<>(10L, new SecurityToken());
        Mockito.when(stsClient.requestToken()).thenReturn(stsResponse);

        var token = "TOKEN";
        Mockito.when(tokenEncoder.encode(stsResponse.result())).thenReturn(token);

        var accessToken = new AccessToken();
        accessToken.setAccessToken(UUID.randomUUID());
        var accessTokenResponse = new Result<>(20L, accessToken);
        Mockito.when(authorizationClient.authorize(token)).thenReturn(accessTokenResponse);

        var smsAccessToken = new AccessToken();
        smsAccessToken.setAccessToken(UUID.randomUUID());
        var smsAccessTokenResponse = new Result<>(20L, smsAccessToken);
        Mockito.when(smsAuthorizationClient.authorize(token)).thenReturn(smsAccessTokenResponse);

        var now = OffsetDateTime.now();
        var schedulingInfo = new SchedulingInfo(apiStatus, now.minusMinutes(10), now);
        var videoApiResponse = new Result<>(false, "some_message", 30L, schedulingInfo);
        Mockito.when(videoApiClient.readSchedulingInfoV1(Mockito.eq(accessToken.getAccessToken().toString()), Mockito.any())).thenReturn(videoApiResponse);

        Mockito.when(smsClient.getStatus(Mockito.eq(smsAccessToken.getAccessToken().toString()), Mockito.any())).thenThrow(WebClientResponseException.NotFound.class);

        var result = healthcheckService.getStatus(input);
        assertNotNull(result);
        assertEquals("ERROR GETTING STATUS", result.provisionStatus().status());
        assertEquals(0, result.provisionStatus().timeToProvision());
        assertEquals("SMS NOT FOUND OR NOT SEND", result.smsStatus().status());

        Mockito.verify(stsClient, times(1)).requestToken();
        Mockito.verify(tokenEncoder, times(2)).encode(stsResponse.result());
        Mockito.verify(authorizationClient, times(1)).authorize(token);
        Mockito.verify(videoApiClient, times(1)).readSchedulingInfoV1(Mockito.eq(accessToken.getAccessToken().toString()), Mockito.eq(input));
        Mockito.verify(smsAuthorizationClient, times(1)).authorize(token);
        Mockito.verify(smsClient, times(1)).getStatus(Mockito.eq(smsAccessToken.getAccessToken().toString()), Mockito.eq(input));

        Mockito.verifyNoMoreInteractions(stsClient, tokenEncoder, authorizationClient, videoApiClient, shortLinkClient);
    }

    @Test
    public void testAllVideoApiNotOk() {
        var stsResponse = new Result<>(10L, new SecurityToken());
        Mockito.when(stsClient.requestToken()).thenReturn(stsResponse);

        var token = "TOKEN";
        Mockito.when(tokenEncoder.encode(stsResponse.result())).thenReturn(token);

        var accessToken = new AccessToken();
        accessToken.setAccessToken(UUID.randomUUID());
        var accessTokenResponse = new Result<>(20L, accessToken);
        Mockito.when(authorizationClient.authorize(token)).thenReturn(accessTokenResponse);

        var videoApiResponse = new Result<Meeting>(false, "VIDEO API ERROR", 30L, null);
        Mockito.when(videoApiClient.createMeetingV1(Mockito.eq(accessToken.getAccessToken().toString()), Mockito.any())).thenReturn(videoApiResponse);

        var result = healthcheckService.checkHealth();
        assertNotNull(result);
        assertStatusOk(result.sts(), stsResponse.responseTime());
        assertStatusOk(result.accessTokenForVideoApi(), accessTokenResponse.responseTime());
        assertStatusNotOk(result.videoAPi(), videoApiResponse.responseTime());
        assertStatusNotOk(result.shortLink(), 0L);

        Mockito.verify(stsClient, times(1)).requestToken();
        Mockito.verify(tokenEncoder, times(1)).encode(stsResponse.result());
        Mockito.verify(authorizationClient, times(1)).authorize(token);
        Mockito.verify(videoApiClient, times(1)).createMeetingV1(Mockito.eq(accessToken.getAccessToken().toString()), Mockito.any());

        Mockito.verify(shortLinkClient, times(1)).getShortLink(SHORT_LINK_V2);
        Mockito.verify(videoApiClient, times(1)).createMeetingV2(Mockito.eq(KEYCLOAK_ACCESS_TOKEN), Mockito.any());
        Mockito.verify(videoApiClient, times(1)).closeMeetingV2(KEYCLOAK_ACCESS_TOKEN, meetingV2.getUuid());
        Mockito.verifyNoMoreInteractions(stsClient, tokenEncoder, authorizationClient, videoApiClient, shortLinkClient);
    }


    @Test
    public void testAllOkProvisioning() {
        var stsResponse = new Result<>(10L, new SecurityToken());
        Mockito.when(stsClient.requestToken()).thenReturn(stsResponse);

        var token = "TOKEN";
        Mockito.when(tokenEncoder.encode(stsResponse.result())).thenReturn(token);

        var accessToken = new AccessToken();
        accessToken.setAccessToken(UUID.randomUUID());
        var accessTokenResponse = new Result<>(20L, accessToken);
        Mockito.when(authorizationClient.authorize(token)).thenReturn(accessTokenResponse);

        var meeting = new Meeting();
        meeting.setShortLink(UUID.randomUUID().toString());
        meeting.setUuid(UUID.randomUUID());
        var videoApiResponse = new Result<>(30L, meeting);
        Mockito.when(videoApiClient.createMeetingV1(Mockito.eq(accessToken.getAccessToken().toString()), Mockito.any())).thenReturn(videoApiResponse);

        var shortLinkResponse = new Result<Void>(40L, null);
        Mockito.when(shortLinkClient.getShortLink(meeting.getShortLink())).thenReturn(shortLinkResponse);

        var result = healthcheckService.checkHealthWithProvisioning();
        assertNotNull(result);
        assertStatusOk(result.sts(), stsResponse.responseTime());
        assertStatusOk(result.accessTokenForVideoApi(), accessTokenResponse.responseTime());
        assertStatusOk(result.videoAPi(), videoApiResponse.responseTime());
        assertStatusOk(result.shortLink(), shortLinkResponse.responseTime());
        assertEquals(meeting.getUuid(), result.meetingUuid());

        Mockito.verify(stsClient, times(1)).requestToken();
        Mockito.verify(tokenEncoder, times(1)).encode(stsResponse.result());
        Mockito.verify(authorizationClient, times(1)).authorize(token);
        Mockito.verify(videoApiClient, times(1)).createMeetingV1(Mockito.eq(accessToken.getAccessToken().toString()), Mockito.any());
        Mockito.verify(shortLinkClient, times(1)).getShortLink(meeting.getShortLink());
        Mockito.verify(videoApiClient, times(0)).closeMeetingV1(Mockito.any(), Mockito.any());

        Mockito.verify(shortLinkClient, times(1)).getShortLink(SHORT_LINK_V2);
        Mockito.verify(videoApiClient, times(1)).createMeetingV2(Mockito.eq(KEYCLOAK_ACCESS_TOKEN), Mockito.any());
        Mockito.verifyNoMoreInteractions(stsClient, tokenEncoder, authorizationClient, videoApiClient, shortLinkClient);
    }

    @Test
    public void testAllOkProvisioningAndSms() {
        var stsResponse = new Result<>(10L, new SecurityToken());
        Mockito.when(stsClient.requestToken()).thenReturn(stsResponse);

        var token = "TOKEN";
        Mockito.when(tokenEncoder.encode(stsResponse.result())).thenReturn(token);

        var accessToken = new AccessToken();
        accessToken.setAccessToken(UUID.randomUUID());
        var accessTokenResponse = new Result<>(20L, accessToken);
        Mockito.when(authorizationClient.authorize(token)).thenReturn(accessTokenResponse);

        var meeting = new Meeting();
        meeting.setShortLink(UUID.randomUUID().toString());
        meeting.setUuid(UUID.randomUUID());
        var videoApiResponse = new Result<>(30L, meeting);
        Mockito.when(videoApiClient.createMeetingV1(Mockito.eq(accessToken.getAccessToken().toString()), Mockito.any())).thenReturn(videoApiResponse);

        var shortLinkResponse = new Result<Void>(40L, null);
        Mockito.when(shortLinkClient.getShortLink(meeting.getShortLink())).thenReturn(shortLinkResponse);

        var smsResponse = new Result<>(50L, new SmsResponse());
        Mockito.when(smsClient.sendSms(Mockito.eq(accessToken.getAccessToken().toString()), Mockito.eq(meeting.getUuid()), Mockito.any())).thenReturn(smsResponse);

        var result = healthcheckService.checkHealthWithProvisioningAndSms("911");
        assertNotNull(result);
        assertStatusOk(result.sts(), stsResponse.responseTime());
        assertStatusOk(result.accessTokenForVideoApi(), accessTokenResponse.responseTime());
        assertStatusOk(result.videoAPi(), videoApiResponse.responseTime());
        assertStatusOk(result.shortLink(), shortLinkResponse.responseTime());
        assertTrue(result.sms().isPresent());
        assertStatusOk(result.sms().get(), smsResponse.responseTime());
        assertEquals(meeting.getUuid(), result.meetingUuid());

        Mockito.verify(stsClient, times(1)).requestToken();
        Mockito.verify(tokenEncoder, times(1)).encode(stsResponse.result());
        Mockito.verify(authorizationClient, times(1)).authorize(token);
        Mockito.verify(videoApiClient, times(1)).createMeetingV1(Mockito.eq(accessToken.getAccessToken().toString()), Mockito.any());
        Mockito.verify(shortLinkClient, times(1)).getShortLink(meeting.getShortLink());
        Mockito.verify(videoApiClient, times(0)).closeMeetingV1(Mockito.any(), Mockito.any());
        Mockito.verify(smsClient).sendSms(Mockito.eq(accessToken.getAccessToken().toString()), Mockito.eq(meeting.getUuid()), Mockito.any());

        Mockito.verify(shortLinkClient, times(1)).getShortLink(SHORT_LINK_V2);
        Mockito.verify(videoApiClient, times(1)).createMeetingV2(Mockito.eq(KEYCLOAK_ACCESS_TOKEN), Mockito.any());
        Mockito.verifyNoMoreInteractions(stsClient, tokenEncoder, authorizationClient, videoApiClient, shortLinkClient, smsClient, smsAuthorizationClient);
    }



    private void assertStatusNotOk(Status status, long expectedResponseTime) {
        assertNotNull(status);
        assertEquals(expectedResponseTime, status.responseTime());
        assertFalse(status.ok());
        assertNotNull(status.message());
    }

    private void assertStatusOk(Status status, long expectedResponseTime) {
        assertNotNull(status);
        assertEquals(expectedResponseTime, status.responseTime());
        assertTrue(status.ok());
        assertNull(status.message());
    }
}