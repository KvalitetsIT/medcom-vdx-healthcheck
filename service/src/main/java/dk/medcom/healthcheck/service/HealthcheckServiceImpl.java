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
import dk.medcom.healthcheck.client.videoapi.VideoApiClient;
import dk.medcom.healthcheck.client.videoapi.model.CreateMeeting;
import dk.medcom.healthcheck.client.videoapi.model.Meeting;
import dk.medcom.healthcheck.client.videoapi.model.SchedulingInfo;
import dk.medcom.healthcheck.service.model.*;
import org.apache.cxf.ws.security.tokenstore.SecurityToken;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BiFunction;
import java.util.function.Supplier;

public class HealthcheckServiceImpl implements HealthcheckService {
    private static final Logger logger = LoggerFactory.getLogger(HealthcheckServiceImpl.class);
    private final StsClient stsClient;
    private final ShortLinkClient shortLinkClient;
    private final AuthorizationClient authorizationClient;
    private final VideoApiClient videoApiClient;
    private final TokenEncoder tokenEncoder;
    private final AuthorizationClient smsAuthorizationClient;
    private final SmsClient smsClient;
    private final KeycloakClient keycloakClientCredentialsClient;
    private final KeycloakClient keycloakUserClient;
    private final SmsClient smsV2Client;

    public HealthcheckServiceImpl(StsClient stsClient,
                                  ShortLinkClient shortLinkClient,
                                  AuthorizationClient videoApiAuthorizationClient,
                                  VideoApiClient videoApiClient,
                                  TokenEncoder tokenEncoder,
                                  AuthorizationClient smsAuthorizationClient,
                                  SmsClient smsClient,
                                  KeycloakClient keycloakClientCredentialsClient,
                                  KeycloakClient keycloakUserClient,
                                  SmsClient smsV2Client) {
        this.stsClient = stsClient;
        this.shortLinkClient = shortLinkClient;
        this.authorizationClient = videoApiAuthorizationClient;
        this.videoApiClient = videoApiClient;
        this.tokenEncoder = tokenEncoder;
        this.smsAuthorizationClient = smsAuthorizationClient;
        this.smsClient = smsClient;
        this.keycloakClientCredentialsClient = keycloakClientCredentialsClient;
        this.keycloakUserClient = keycloakUserClient;
        this.smsV2Client = smsV2Client;
    }

    @Override
    public HealthcheckResult checkHealth() {
        return checkHealth(true, null);
    }

    @Override
    public HealthcheckResult checkHealthWithProvisioning() {
        return checkHealth(false, null);
    }

    @Override
    public HealthcheckResult checkHealthWithProvisioningAndSms(String phone) {
        return checkHealth(false, phone);
    }

    @Override
    public MeetingStatus getStatus(UUID uuid) {
        var stsToken = stsClient.requestToken();

        var provisionStatus = provisionStatus(stsToken, uuid);
        var smsStatus = smsStatus(stsToken, uuid);

        return new MeetingStatus(provisionStatus, smsStatus);
    }

    @Override
    public ProvisionStatus getProvisionStatus(UUID uuid) {
        var stsToken = stsClient.requestToken();

        return provisionStatus(stsToken, uuid);
    }

    @Override
    public ProvisionStatus getProvisionStatusV2(UUID uuid) {
        var keycloakAccessToken = keycloakClientCredentialsClient.login();

        return provisionStatus(videoApiClient::readSchedulingInfoV2, videoApiClient::closeMeetingV2, keycloakAccessToken, uuid);
    }

    @Override
    public MeetingStatus getStatusV2(UUID uuid) {
        var keycloakAccessToken = keycloakClientCredentialsClient.login();

        var provisionStatus = provisionStatus(videoApiClient::readSchedulingInfoV2, videoApiClient::closeMeetingV2, keycloakAccessToken, uuid);
        var smsStatus = smsStatus(smsV2Client, keycloakAccessToken, uuid);

        return new MeetingStatus(provisionStatus, smsStatus);
    }

    private ProvisionStatus provisionStatus(Result<SecurityToken> stsToken, UUID uuid) {
        Result<AccessToken> accessToken = getVideoApiAccessToken(stsToken);
        Result<String> token = callIfOk(accessToken, () -> new Result<>(accessToken.responseTime(), accessToken.result().getAccessToken().toString()));

        return provisionStatus(videoApiClient::readSchedulingInfoV1, videoApiClient::closeMeetingV1, token, uuid);
    }

    private ProvisionStatus provisionStatus(BiFunction<String, UUID, Result<SchedulingInfo>> readSchedulingInfo,
                                            BiFunction<String, UUID, Result<Meeting>> closeMeeting,
                                            Result<String> accessToken,
                                            UUID uuid) {
        var schedulingInfo = callIfOk(accessToken, () -> readSchedulingInfo.apply(accessToken.result(), uuid));

        if(schedulingInfo.ok()) {
            if(schedulingInfo.result().provisionStatus().equals("PROVISIONED_OK")) {
                closeMeeting.apply(accessToken.result(), uuid);
            }

            var timeToProvision = 0L;
            if(schedulingInfo.result().provisionTimestamp() != null) {
                timeToProvision = (schedulingInfo.result().provisionTimestamp().toEpochSecond()-schedulingInfo.result().createdTime().toEpochSecond())*1000;
            }
            return new ProvisionStatus(schedulingInfo.result().provisionStatus(), timeToProvision);
        }
        else {
            return new ProvisionStatus("ERROR GETTING STATUS", 0);
        }
    }

    private SmsStatus smsStatus(Result<SecurityToken> stsToken, UUID uuid) {
        Result<AccessToken> accessToken = getSmsApiAccessToken(stsToken);
        Result<String> token = callIfOk(accessToken, () -> new Result<>(accessToken.responseTime(), accessToken.result().getAccessToken().toString()));

        return smsStatus(smsClient, token, uuid);
    }

    private SmsStatus smsStatus(SmsClient client, Result<String> accessToken, UUID uuid) {
        try {
            var smsStatus = callIfOk(accessToken, () -> client.getStatus(accessToken.result(), uuid));

            if(smsStatus.ok()) {
                if(smsStatus.result().size() != 1) {
                    return new SmsStatus("UNABLE TO READ SMS STATUS.");
                }

                return new SmsStatus(smsStatus.result().get(0).getStatus());
            }
            else {
                return new SmsStatus("ERROR GETTING STATUS");
            }
        }
        catch(WebClientResponseException.NotFound e) {
            return new SmsStatus("SMS NOT FOUND OR NOT SEND");
        }
    }


    private Result<AccessToken> getVideoApiAccessToken(Result<SecurityToken> securityToken) {
        return callIfOk(securityToken, () -> {
            logger.info("Base64 encode token from STS.");
            var encodedToken = tokenEncoder.encode(securityToken.result());

            // Request access token using received SAML token.
            logger.info("Requesting access token from service..");
            return authorizationClient.authorize(encodedToken);
        });
    }

    private Result<AccessToken> getSmsApiAccessToken(Result<SecurityToken> securityToken) {
        return callIfOk(securityToken, () -> {
            logger.info("Base64 encode token from STS.");
            var encodedToken = tokenEncoder.encode(securityToken.result());

            // Request access token using received SAML token.
            logger.info("Requesting access token from service..");
            return smsAuthorizationClient.authorize(encodedToken);
        });
    }

    private HealthcheckResult checkHealth(boolean closeMeeting, String phone) {
        logger.info("Executing health check.");

        logger.info("About to call STS to get token.");
        var stsToken = stsClient.requestToken();
        var accessToken = getVideoApiAccessToken(stsToken);

        UUID meetingUuid = null;
        var createMeetingResponse = callIfOk(accessToken, () -> {
            logger.info("Call VideoAPI using access token.");
            return videoApiClient.createMeetingV1(accessToken.result().getAccessToken().toString(), createMeeting());
        });

        if(createMeetingResponse.ok()) {
            meetingUuid = createMeetingResponse.result().getUuid();
        }

        logger.info("Call short link service.");
        var shortLinkResponse = callIfOk(createMeetingResponse, () -> shortLinkClient.getShortLink(createMeetingResponse.result().getShortLink()));

        Result<SmsResponse> smsResponse = null;
        if(phone != null) {
            smsResponse = callIfOk(createMeetingResponse, () -> smsClient.sendSms(accessToken.result().getAccessToken().toString(), createMeetingResponse.result().getUuid(), smsRequest(phone, "")));
        }

        if(closeMeeting) {
            // Closing meeting again by setting end time to now().
            callIfOk(createMeetingResponse, () -> videoApiClient.closeMeetingV1(accessToken.result().getAccessToken().toString(), createMeetingResponse.result().getUuid()));
        }

        // Video API v2 is called with the access token from the Keycloak client credentials login.
        var keycloakClientCredentials = keycloakClientCredentialsClient.login();
        var createMeetingV2Response = callIfOk(keycloakClientCredentials, () -> {
            logger.info("Call VideoAPI v2 using access token from Keycloak.");
            return videoApiClient.createMeetingV2(keycloakClientCredentials.result(), createMeeting());
        });

        UUID meetingUuidV2 = null;
        if(createMeetingV2Response.ok()) {
            meetingUuidV2 = createMeetingV2Response.result().getUuid();
        }

        logger.info("Call short link service for meeting created in VideoAPI v2.");
        var shortLinkV2Response = callIfOk(createMeetingV2Response, () -> shortLinkClient.getShortLink(createMeetingV2Response.result().getShortLink()));

        Result<SmsResponse> smsV2Response = null;
        if(phone != null) {
            smsV2Response = callIfOk(createMeetingV2Response, () -> smsV2Client.sendSms(keycloakClientCredentials.result(), createMeetingV2Response.result().getUuid(), smsRequest(phone, " (v2)")));
        }

        if(closeMeeting) {
            callIfOk(createMeetingV2Response, () -> videoApiClient.closeMeetingV2(keycloakClientCredentials.result(), createMeetingV2Response.result().getUuid()));
        }

        return new HealthcheckResult(createStatus(stsToken),
                createStatus(createMeetingResponse),
                createStatus(shortLinkResponse),
                smsResponse == null ? Optional.empty() : Optional.of(createStatus(smsResponse)),
                createStatus(accessToken),
                meetingUuid,
                createStatus(keycloakClientCredentials),
                createStatus(keycloakUserClient.login()),
                createStatus(createMeetingV2Response),
                meetingUuidV2,
                createStatus(shortLinkV2Response),
                smsV2Response == null ? Optional.empty() : Optional.of(createStatus(smsV2Response)));
    }

    private SmsRequest smsRequest(String phone, String suffix) {
        var smsRequest = new SmsRequest();
        smsRequest.setMessage("Test message from health check service" + suffix);
        smsRequest.setTo(phone);
        return smsRequest;
    }

    private CreateMeeting createMeeting() {
        var createMeeting = new CreateMeeting();
        createMeeting.setSubject("Healthcheck Meeting - %s".formatted(LocalDateTime.now()));
        createMeeting.setEndTime(OffsetDateTime.now().plusHours(1));
        createMeeting.setStartTime(OffsetDateTime.now());
        createMeeting.setDescription("This is a meeting created by healthcheck service at %s".formatted(LocalDateTime.now()));
        createMeeting.setProjectCode("healthcheck");
        return createMeeting;
    }

    private <T> Status createStatus(Result<T> result) {
        return new Status(result.ok(), result.message(), result.responseTime());
    }

    private <T, Z>  Result<T> callIfOk(Result<Z> previousCallStatus, Supplier<Result<T>> nextCall) {
        if(previousCallStatus == null || !previousCallStatus.ok()) {
            return new Result<>(false, "Not called due to previous error.", 0L, null);
        }

        return nextCall.get();
    }
}
