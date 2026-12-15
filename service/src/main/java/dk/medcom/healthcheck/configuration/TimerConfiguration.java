package dk.medcom.healthcheck.configuration;

import io.micrometer.core.instrument.Timer;
import io.micrometer.core.instrument.binder.MeterBinder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

@Configuration
public class TimerConfiguration {
    public static final String TIMER_NAME = "vdx_healthcheck";
    public static final String SERVICE_STS = "sts";
    public static final String SERVICE_VIDEO_API = "videoAPi";
    public static final String SERVICE_VIDEO_API_V2 = "videoApiV2";
    public static final String SERVICE_SHORT_LINK = "shortLink";
    public static final String SERVICE_SHORT_LINK_V2 = "shortLinkV2";
    public static final String SERVICE_ACCESS_TOKEN_FOR_VIDEO_API = "accessTokenForVideoApi";
    public static final String PROVISION_ROOM = "provisionRoom";
    public static final String PROVISION_ROOM_V2 = "provisionRoomV2";
    public static final String SERVICE_KEYCLOAK_CLIENT_CREDENTIALS = "keycloakClientCredentials";
    public static final String SERVICE_KEYCLOAK_USER = "keycloakUser";

    @Bean
    public MeterBinder stsTimer() {
        return createTimer(SERVICE_STS);
    }

    @Bean
    public MeterBinder videoApiTimer() {
        return createTimer(SERVICE_VIDEO_API);
    }

    @Bean
    public MeterBinder videoApiV2Timer() {
        return createTimer(SERVICE_VIDEO_API_V2);
    }

    @Bean
    public MeterBinder shortLinkTimer() {
        return createTimer(SERVICE_SHORT_LINK);
    }

    @Bean
    public MeterBinder shortLinkV2Timer() {
        return createTimer(SERVICE_SHORT_LINK_V2);
    }

    @Bean
    public MeterBinder accessTokenForVideoApiTimer() {
        return createTimer(SERVICE_ACCESS_TOKEN_FOR_VIDEO_API);
    }

    @Bean
    public MeterBinder provisionTimer() {
        return createTimer(PROVISION_ROOM);
    }

    @Bean
    public MeterBinder provisionV2Timer() {
        return createTimer(PROVISION_ROOM_V2);
    }

    @Bean
    public MeterBinder keycloakClientCredentialsTimer() {
        return createTimer(SERVICE_KEYCLOAK_CLIENT_CREDENTIALS);
    }

    @Bean
    public MeterBinder keycloakUserTimer() {
        return createTimer(SERVICE_KEYCLOAK_USER);
    }

    private MeterBinder createTimer(String service) {
        return registry -> Timer.builder(TimerConfiguration.TIMER_NAME)
                .distributionStatisticExpiry(Duration.ofMinutes(30L))
                .publishPercentileHistogram()
                .tag("service", service)
                .register(registry);
    }
}
