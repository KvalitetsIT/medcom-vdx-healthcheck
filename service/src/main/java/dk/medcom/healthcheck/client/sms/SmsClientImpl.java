package dk.medcom.healthcheck.client.sms;

import dk.medcom.healthcheck.client.Result;
import dk.medcom.healthcheck.client.sms.model.SmsRequest;
import dk.medcom.healthcheck.client.sms.model.SmsResponse;
import dk.medcom.healthcheck.client.sms.model.SmsStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.util.List;
import java.util.UUID;

public class SmsClientImpl implements SmsClient {
    private static final Logger logger = LoggerFactory.getLogger(SmsClientImpl.class);
    private final WebClient webClient;
    private final String apiVersion;
    private final String authorizationScheme;

    /**
     * @param apiVersion          version part of the API paths, e.g. "v1" or "v2".
     * @param authorizationScheme scheme of the Authorization header, e.g. "Holder-of-key" for v1 and "Bearer" for v2.
     */
    public SmsClientImpl(WebClient.Builder webClientBuilder, String endpoint, String apiVersion, String authorizationScheme) {
        this.apiVersion = apiVersion;
        this.authorizationScheme = authorizationScheme;
        logger.info("SMS API endpoint: {}, API version: {}, authorization scheme: {}", endpoint, apiVersion, authorizationScheme);
        webClient = webClientBuilder
                .baseUrl(endpoint)
                .build();
    }

    @Override
    public Result<SmsResponse> sendSms(String accessToken, UUID meeting, SmsRequest request) {
        long start = System.currentTimeMillis();
        try {
            var smsResponse = webClient.post()
                    .uri("/{version}/meeting/{uuid}", apiVersion, meeting.toString())
                    .header("Authorization", authorizationScheme + " " + accessToken)
                    .bodyValue(request)
                    .retrieve()
                    .bodyToMono(SmsResponse.class)
                    .block();

            return new Result<>(System.currentTimeMillis()-start, smsResponse);
        }
        catch(Exception e) {
            logger.error("Error calling SMS API.", e);
            if(e instanceof WebClientResponseException we) {
                logger.error(we.getResponseBodyAsString());
            }
            return new Result<>(false, e.getMessage(), System.currentTimeMillis()-start, null);
        }
    }

    @Override
    public Result<List<SmsStatus>> getStatus(String accessToken, UUID meeting) {
        long start = System.currentTimeMillis();
        try {
            List<SmsStatus> smsStatus = webClient.get()
                    .uri("/{version}/meeting/{uuid}", apiVersion, meeting)
                    .header("Authorization", authorizationScheme + " " + accessToken)
                    .retrieve()
                    .bodyToMono(new ParameterizedTypeReference<List<SmsStatus>>() {})
                    .block();

            return new Result<>(System.currentTimeMillis()-start, smsStatus);
        }
        catch(WebClientResponseException.NotFound e) {
            logger.info("No sms status found. Maybe it was not send?");
            throw e;
        }
        catch(Exception e) {
            logger.error("Error reading sms status from VideoAPI.", e);
            return new Result<>(false, e.getMessage(), System.currentTimeMillis()-start, null);
        }
    }
}
