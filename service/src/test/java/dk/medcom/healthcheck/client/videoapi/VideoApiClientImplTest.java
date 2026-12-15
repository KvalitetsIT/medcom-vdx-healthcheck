package dk.medcom.healthcheck.client.videoapi;

import dk.medcom.healthcheck.client.videoapi.model.CreateMeeting;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.reactive.function.client.ClientRequest;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

public class VideoApiClientImplTest {
    private static final String ENDPOINT = "https://videoapi/videoapi";
    private static final UUID MEETING_UUID = UUID.randomUUID();

    private final List<ClientRequest> requests = new ArrayList<>();

    @Test
    public void testV1PathAndAuthorization() {
        var client = new VideoApiClientImpl(webClientBuilder(200), ENDPOINT, "", "Holder-of-key");

        assertTrue(client.createMeeting("token", new CreateMeeting()).ok());
        assertTrue(client.closeMeeting("token", MEETING_UUID).ok());
        assertTrue(client.readSchedulingInfo("token", MEETING_UUID).ok());

        assertRequest(requests.get(0), HttpMethod.POST, ENDPOINT + "/meetings/", "Holder-of-key token");
        assertRequest(requests.get(1), HttpMethod.PATCH, ENDPOINT + "/meetings/" + MEETING_UUID, "Holder-of-key token");
        assertRequest(requests.get(2), HttpMethod.GET, ENDPOINT + "/scheduling-info/" + MEETING_UUID, "Holder-of-key token");
    }

    @Test
    public void testV2PathAndAuthorization() {
        var client = new VideoApiClientImpl(webClientBuilder(200), ENDPOINT, "/v2", "Bearer");

        var meeting = client.createMeeting("jwt", new CreateMeeting());
        assertTrue(meeting.ok());
        assertEquals(MEETING_UUID, meeting.result().getUuid());
        assertTrue(client.closeMeeting("jwt", MEETING_UUID).ok());
        assertTrue(client.readSchedulingInfo("jwt", MEETING_UUID).ok());

        assertRequest(requests.get(0), HttpMethod.POST, ENDPOINT + "/v2/meetings/", "Bearer jwt");
        assertRequest(requests.get(1), HttpMethod.PATCH, ENDPOINT + "/v2/meetings/" + MEETING_UUID, "Bearer jwt");
        assertRequest(requests.get(2), HttpMethod.GET, ENDPOINT + "/v2/scheduling-info/" + MEETING_UUID, "Bearer jwt");
    }

    @Test
    public void testV2Unauthorized() {
        var client = new VideoApiClientImpl(webClientBuilder(401), ENDPOINT, "/v2", "Bearer");

        var result = client.createMeeting("jwt", new CreateMeeting());

        assertFalse(result.ok());
        assertTrue(result.message().contains("401"), result.message());
    }

    private WebClient.Builder webClientBuilder(int status) {
        return WebClient.builder().exchangeFunction(request -> {
            requests.add(request);
            return Mono.just(ClientResponse.create(HttpStatus.valueOf(status))
                    .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                    .body("{\"uuid\":\"%s\",\"shortLink\":\"https://link\",\"provisionStatus\":\"AWAITS_PROVISION\"}".formatted(MEETING_UUID))
                    .build());
        });
    }

    private void assertRequest(ClientRequest request, HttpMethod method, String url, String authorization) {
        assertEquals(method, request.method());
        assertEquals(url, request.url().toString());
        assertEquals(authorization, request.headers().getFirst(HttpHeaders.AUTHORIZATION));
    }
}
