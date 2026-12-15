package dk.medcom.healthcheck.client.videoapi;

import dk.medcom.healthcheck.client.videoapi.model.CreateMeeting;
import dk.medcom.healthcheck.client.videoapi.model.Meeting;
import dk.medcom.healthcheck.client.videoapi.model.PatchMeeting;
import dk.medcom.healthcheck.client.Result;
import dk.medcom.healthcheck.client.videoapi.model.SchedulingInfo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.time.OffsetDateTime;
import java.util.UUID;

public class VideoApiClientImpl implements VideoApiClient {
    private static final Logger logger = LoggerFactory.getLogger(VideoApiClientImpl.class);
    private final WebClient webClient;
    private final String pathPrefix;
    private final String authorizationScheme;

    /**
     * @param pathPrefix          prefix of the API paths, e.g. "/v2". Empty for v1.
     * @param authorizationScheme scheme of the Authorization header, e.g. "Holder-of-key" for v1 and "Bearer" for v2.
     */
    public VideoApiClientImpl(WebClient.Builder webClientBuilder, String endpoint, String pathPrefix, String authorizationScheme) {
        this.pathPrefix = pathPrefix;
        this.authorizationScheme = authorizationScheme;
        logger.info("Video API endpoint: {}, path prefix: '{}', authorization scheme: {}", endpoint, pathPrefix, authorizationScheme);
        webClient = webClientBuilder
                .baseUrl(endpoint)
                .build();
    }

    @Override
    public Result<Meeting> createMeeting(String accessToken, CreateMeeting createMeeting) {
        long start = System.currentTimeMillis();
        try {
            var createMeetingResult = webClient.post()
                    .uri(pathPrefix + "/meetings/")
                    .header("Authorization", authorizationScheme + " " + accessToken)
                    .bodyValue(createMeeting)
                    .retrieve()
                    .bodyToMono(Meeting.class)
                    .block();

            return new Result<>(System.currentTimeMillis()-start, createMeetingResult);
        }
        catch(Exception e) {
            logger.error("Error calling Video API.", e);
            if(e instanceof WebClientResponseException we) {
                logger.error(we.getResponseBodyAsString());
            }
            return new Result<>(false, e.getMessage(), System.currentTimeMillis()-start, null);
        }
    }

    @Override
    public Result<Meeting> closeMeeting(String accessToken, UUID createMeeting) {
        long start = System.currentTimeMillis();
        try {
            var patchMeeting = new PatchMeeting();
            patchMeeting.setEndTime(OffsetDateTime.now());
            var createMeetingResult = webClient.patch()
                    .uri(pathPrefix + "/meetings/{uuid}", createMeeting)
                    .header("Authorization", authorizationScheme + " " + accessToken)
                    .bodyValue(patchMeeting)
                    .retrieve()
                    .bodyToMono(Meeting.class);

            return new Result<>(System.currentTimeMillis()-start, createMeetingResult.block());
        }
        catch(Exception e) {
            logger.error("Error calling Video API.", e);
            return new Result<>(false, e.getMessage(), System.currentTimeMillis()-start, null);
        }
    }

    @Override
    public Result<SchedulingInfo> readSchedulingInfo(String accessToken, UUID meetingUuid) {
        long start = System.currentTimeMillis();
        try {
            var schedulingInfo = webClient.get()
                    .uri(pathPrefix + "/scheduling-info/{uuid}", meetingUuid)
                    .header("Authorization", authorizationScheme + " " + accessToken)
                    .retrieve()
                    .bodyToMono(SchedulingInfo.class)
                    .block();

            logger.debug(schedulingInfo.toString());
            return new Result(System.currentTimeMillis()-start, schedulingInfo);
        }
        catch(Exception e) {
            logger.error("Error reading scheduling info from VideoAPI.", e);
            return new Result(false, e.getMessage(), System.currentTimeMillis()-start, null);
        }
    }
}
