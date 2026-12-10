package dk.medcom.healthcheck.service;

import dk.medcom.healthcheck.configuration.TimerConfiguration;
import org.openapitools.model.ApiVersion;
import dk.medcom.healthcheck.service.model.HealthcheckResult;
import dk.medcom.healthcheck.service.model.ProvisionStatus;
import dk.medcom.healthcheck.service.model.Status;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;

public class HealthcheckServiceMetricImpl implements HealthcheckServiceMetrics {
    private static final Logger logger = LoggerFactory.getLogger(HealthcheckServiceMetricImpl.class);
    private final HealthcheckService healthcheckService;
    private final MeterRegistry meterRegistry;

    private final int maxProvisionCheckTime = 120;

    public HealthcheckServiceMetricImpl(HealthcheckService healthcheckService, MeterRegistry meterRegistry) {
        this.healthcheckService = healthcheckService;
        this.meterRegistry = meterRegistry;
    }

    @Override
    public HealthcheckResult checkHealth() {
        logger.info("Running healthcheck for prometheus metrics.");

        var stsTimer = meterRegistry.timer(TimerConfiguration.TIMER_NAME, "service", TimerConfiguration.SERVICE_STS);
        var videoApiTimer = meterRegistry.timer(TimerConfiguration.TIMER_NAME, "service", TimerConfiguration.SERVICE_VIDEO_API);
        var videoApiV2Timer = meterRegistry.timer(TimerConfiguration.TIMER_NAME, "service", TimerConfiguration.SERVICE_VIDEO_API_V2);
        var shortLinkTimer = meterRegistry.timer(TimerConfiguration.TIMER_NAME, "service", TimerConfiguration.SERVICE_SHORT_LINK);
        var shortLinkV2Timer = meterRegistry.timer(TimerConfiguration.TIMER_NAME, "service", TimerConfiguration.SERVICE_SHORT_LINK_V2);
        var accessTokenForVideoApi = meterRegistry.timer(TimerConfiguration.TIMER_NAME, "service", TimerConfiguration.SERVICE_ACCESS_TOKEN_FOR_VIDEO_API);
        var provisionMeetingRoom = meterRegistry.timer(TimerConfiguration.TIMER_NAME, "service", TimerConfiguration.PROVISION_ROOM);
        var provisionMeetingRoomV2 = meterRegistry.timer(TimerConfiguration.TIMER_NAME, "service", TimerConfiguration.PROVISION_ROOM_V2);
        var keycloakClientCredentialsTimer = meterRegistry.timer(TimerConfiguration.TIMER_NAME, "service", TimerConfiguration.SERVICE_KEYCLOAK_CLIENT_CREDENTIALS);
        var keycloakUserTimer = meterRegistry.timer(TimerConfiguration.TIMER_NAME, "service", TimerConfiguration.SERVICE_KEYCLOAK_USER);

        var health = healthcheckService.checkHealthWithProvisioning();

        var provisionCheck = new ProvisionCheck(health.meetingUuid(), uuid -> healthcheckService.getProvisionStatus(uuid, ApiVersion.V1));
        var provisionCheckV2 = new ProvisionCheck(health.meetingUuidV2(), uuid -> healthcheckService.getProvisionStatus(uuid, ApiVersion.V2));
        checkProvisionStatus(List.of(provisionCheck, provisionCheckV2));

        recordTimeIfPositiveResponse(health.sts(), stsTimer, TimerConfiguration.SERVICE_STS);
        recordTimeIfPositiveResponse(health.videoAPi(), videoApiTimer, TimerConfiguration.SERVICE_VIDEO_API);
        recordTimeIfPositiveResponse(health.videoApiV2(), videoApiV2Timer, TimerConfiguration.SERVICE_VIDEO_API_V2);
        recordTimeIfPositiveResponse(health.shortLink(), shortLinkTimer, TimerConfiguration.SERVICE_SHORT_LINK);
        recordTimeIfPositiveResponse(health.shortLinkV2(), shortLinkV2Timer, TimerConfiguration.SERVICE_SHORT_LINK_V2);
        recordTimeIfPositiveResponse(health.accessTokenForVideoApi(), accessTokenForVideoApi, TimerConfiguration.SERVICE_ACCESS_TOKEN_FOR_VIDEO_API);
        recordTimeIfProvisionedOk(provisionCheck.provisionStatus, provisionMeetingRoom, TimerConfiguration.PROVISION_ROOM);
        recordTimeIfProvisionedOk(provisionCheckV2.provisionStatus, provisionMeetingRoomV2, TimerConfiguration.PROVISION_ROOM_V2);
        recordTimeIfPositiveResponse(health.keycloakClientCredentials(), keycloakClientCredentialsTimer, TimerConfiguration.SERVICE_KEYCLOAK_CLIENT_CREDENTIALS);
        recordTimeIfPositiveResponse(health.keycloakUser(), keycloakUserTimer, TimerConfiguration.SERVICE_KEYCLOAK_USER);

        return health;
    }


    private static class ProvisionCheck {
        private final UUID meetingUuid;
        private final Function<UUID, ProvisionStatus> getProvisionStatus;
        private ProvisionStatus provisionStatus;

        ProvisionCheck(UUID meetingUuid, Function<UUID, ProvisionStatus> getProvisionStatus) {
            this.meetingUuid = meetingUuid;
            this.getProvisionStatus = getProvisionStatus;
        }

        boolean done() {
            return meetingUuid == null || (provisionStatus != null && provisionStatus.status().equals("PROVISIONED_OK"));
        }
    }

    private void checkProvisionStatus(List<ProvisionCheck> provisionChecks) {
        logger.debug("Checking provision status.");
        int runTime = 0;

        while (runTime < maxProvisionCheckTime) {
            for(var provisionCheck : provisionChecks) {
                if(!provisionCheck.done()) {
                    provisionCheck.provisionStatus = provisionCheck.getProvisionStatus.apply(provisionCheck.meetingUuid);
                }
            }

            if (provisionChecks.stream().allMatch(ProvisionCheck::done)) {
                logger.debug("Provision status OK or no meeting to check. Breaking loop.");
                break;
            }

            try {
                logger.debug("Sleeping - waiting to check provision status again.");
                runTime += 5;
                Thread.sleep(5000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }

        logger.debug("Done checking for provision status.");
    }

    private void recordTimeIfProvisionedOk(ProvisionStatus provisionStatus, Timer timer, String timerName) {
        if(provisionStatus != null && provisionStatus.timeToProvision() > 0) {
            logger.debug("Recording metric in timer. Timer: {}. Response time: {}", timerName, provisionStatus.timeToProvision());
            timer.record(provisionStatus.timeToProvision(), TimeUnit.MILLISECONDS);
        }
    }

    private void recordTimeIfPositiveResponse(Status status, Timer timer, String timerName) {
        if(status.responseTime() > 0) {
            logger.debug("Recording metric in timer. Timer: {}. Response time: {}", timerName, status.responseTime());
            timer.record(status.responseTime(), TimeUnit.MILLISECONDS);
        }
    }
}
