package dk.medcom.healthcheck.client.videoapi;

import dk.medcom.healthcheck.client.Result;
import dk.medcom.healthcheck.client.videoapi.model.CreateMeeting;
import dk.medcom.healthcheck.client.videoapi.model.Meeting;
import dk.medcom.healthcheck.client.videoapi.model.PatchMeeting;
import dk.medcom.healthcheck.client.videoapi.model.SchedulingInfo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.time.OffsetDateTime;
import java.util.UUID;
import java.util.function.Supplier;

public class VideoApiClientImpl implements VideoApiClient {
    private static final Logger logger = LoggerFactory.getLogger(VideoApiClientImpl.class);

    private static final ApiVersion V1 = new ApiVersion("", "Holder-of-key");
    private static final ApiVersion V2 = new ApiVersion("/v2", "Bearer");

    private final WebClient webClient;

    public VideoApiClientImpl(WebClient.Builder webClientBuilder, String endpoint) {
        logger.info("Video API endpoint: {}", endpoint);
        webClient = webClientBuilder
                .baseUrl(endpoint)
                .build();
    }

    @Override
    public Result<Meeting> createMeetingV1(String accessToken, CreateMeeting meeting) {
        return timed(() -> createMeeting(V1, accessToken, meeting));
    }

    @Override
    public Result<Meeting> createMeetingV2(String accessToken, CreateMeeting meeting) {
        return timed(() -> createMeeting(V2, accessToken, meeting));
    }

    @Override
    public Result<Meeting> closeMeetingV1(String accessToken, UUID meetingUuid) {
        return timed(() -> closeMeeting(V1, accessToken, meetingUuid));
    }

    @Override
    public Result<Meeting> closeMeetingV2(String accessToken, UUID meetingUuid) {
        return timed(() -> closeMeeting(V2, accessToken, meetingUuid));
    }

    @Override
    public Result<SchedulingInfo> readSchedulingInfoV1(String accessToken, UUID meetingUuid) {
        return timed(() -> readSchedulingInfo(V1, accessToken, meetingUuid));
    }

    @Override
    public Result<SchedulingInfo> readSchedulingInfoV2(String accessToken, UUID meetingUuid) {
        return timed(() -> readSchedulingInfo(V2, accessToken, meetingUuid));
    }

    private Meeting createMeeting(ApiVersion version, String accessToken, CreateMeeting createMeeting) {
        return webClient.post()
                .uri(version.pathPrefix() + "/meetings/")
                .header("Authorization", version.authorization(accessToken))
                .bodyValue(createMeeting)
                .retrieve()
                .bodyToMono(Meeting.class)
                .block();
    }

    private Meeting closeMeeting(ApiVersion version, String accessToken, UUID meetingUuid) {
        var patchMeeting = new PatchMeeting();
        patchMeeting.setEndTime(OffsetDateTime.now());
        return webClient.patch()
                .uri(version.pathPrefix() + "/meetings/{uuid}", meetingUuid)
                .header("Authorization", version.authorization(accessToken))
                .bodyValue(patchMeeting)
                .retrieve()
                .bodyToMono(Meeting.class)
                .block();
    }

    private SchedulingInfo readSchedulingInfo(ApiVersion version, String accessToken, UUID meetingUuid) {
        return webClient.get()
                .uri(version.pathPrefix() + "/scheduling-info/{uuid}", meetingUuid)
                .header("Authorization", version.authorization(accessToken))
                .retrieve()
                .bodyToMono(SchedulingInfo.class)
                .block();
    }

    private <T> Result<T> timed(Supplier<T> call) {
        long start = System.currentTimeMillis();
        try {
            T result = call.get();
            return new Result<>(System.currentTimeMillis() - start, result);
        } catch (Exception e) {
            logger.error("Error calling Video API.", e);
            if (e instanceof WebClientResponseException we) {
                logger.error(we.getResponseBodyAsString());
            }
            return new Result<>(false, e.getMessage(), System.currentTimeMillis() - start, null);
        }
    }

    private record ApiVersion(String pathPrefix, String authorizationScheme) {
        String authorization(String accessToken) {
            return authorizationScheme + " " + accessToken;
        }
    }
}
