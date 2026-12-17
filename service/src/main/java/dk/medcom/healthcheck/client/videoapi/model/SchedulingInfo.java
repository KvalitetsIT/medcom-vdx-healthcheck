package dk.medcom.healthcheck.client.videoapi.model;

import tools.jackson.databind.annotation.JsonDeserialize;

import java.time.OffsetDateTime;

public record SchedulingInfo(String provisionStatus,
                             @JsonDeserialize(using = VideoApiDateTimeDeserializer.class)
                             OffsetDateTime createdTime,
                             @JsonDeserialize(using = VideoApiDateTimeDeserializer.class)
                             OffsetDateTime provisionTimestamp) {
}
