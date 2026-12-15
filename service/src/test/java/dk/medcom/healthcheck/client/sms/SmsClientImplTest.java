package dk.medcom.healthcheck.client.sms;

import dk.medcom.healthcheck.client.sms.model.SmsRequest;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.reactive.function.client.ClientRequest;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import reactor.core.publisher.Mono;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

public class SmsClientImplTest {
    private static final String ENDPOINT = "https://videoapi/sms";
    private static final UUID MEETING_UUID = UUID.randomUUID();

    private final List<ClientRequest> requests = new ArrayList<>();

    @Test
    public void testV1PathAndAuthorization() {
        var client = new SmsClientImpl(webClientBuilder(200, "{}"), ENDPOINT, "v1", "Holder-of-key");

        assertTrue(client.sendSms("token", MEETING_UUID, new SmsRequest()).ok());

        assertRequest(requests.getFirst(), HttpMethod.POST, ENDPOINT + "/v1/meeting/" + MEETING_UUID, "Holder-of-key token");
    }

    @Test
    public void testV2PathAndAuthorization() {
        var client = new SmsClientImpl(webClientBuilder(200, "{}"), ENDPOINT, "v2", "Bearer");

        assertTrue(client.sendSms("jwt", MEETING_UUID, new SmsRequest()).ok());

        assertRequest(requests.getFirst(), HttpMethod.POST, ENDPOINT + "/v2/meeting/" + MEETING_UUID, "Bearer jwt");
    }

    @Test
    public void testV2GetStatus() {
        var client = new SmsClientImpl(webClientBuilder(200, "[{\"status\":\"Delivered\"}]"), ENDPOINT, "v2", "Bearer");

        var result = client.getStatus("jwt", MEETING_UUID);

        assertTrue(result.ok());
        assertEquals("Delivered", result.result().getFirst().getStatus());
        assertRequest(requests.getFirst(), HttpMethod.GET, ENDPOINT + "/v2/meeting/" + MEETING_UUID, "Bearer jwt");
    }

    @Test
    public void testV2GetStatusNotFound() {
        var client = new SmsClientImpl(webClientBuilder(404, "{}"), ENDPOINT, "v2", "Bearer");

        assertThrows(WebClientResponseException.NotFound.class, () -> client.getStatus("jwt", MEETING_UUID));
    }

    @Test
    public void testV2Unauthorized() {
        var client = new SmsClientImpl(webClientBuilder(401, "{}"), ENDPOINT, "v2", "Bearer");

        var result = client.sendSms("jwt", MEETING_UUID, new SmsRequest());

        assertFalse(result.ok());
        assertTrue(result.message().contains("401"), result.message());
    }

    private WebClient.Builder webClientBuilder(int status, String body) {
        return WebClient.builder().exchangeFunction(request -> {
            requests.add(request);
            return Mono.just(ClientResponse.create(HttpStatus.valueOf(status))
                    .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                    .body(body)
                    .build());
        });
    }

    private void assertRequest(ClientRequest request, HttpMethod method, String url, String authorization) {
        assertEquals(method, request.method());
        assertEquals(url, request.url().toString());
        assertEquals(authorization, request.headers().getFirst(HttpHeaders.AUTHORIZATION));
    }
}
