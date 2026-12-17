package dk.medcom.healthcheck.client.videoapi.model;

import tools.jackson.core.JsonParser;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ValueDeserializer;

import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;

/**
 * VideoAPI v1 formats timestamps as "yyyy-MM-dd'T'HH:mm:ss Z" while v2 uses ISO-8601 ("yyyy-MM-dd'T'HH:mm:ssXXX").
 * Accepts both.
 */
public class VideoApiDateTimeDeserializer extends ValueDeserializer<OffsetDateTime> {
    private static final DateTimeFormatter V1_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss Z");

    @Override
    public OffsetDateTime deserialize(JsonParser parser, DeserializationContext context) {
        var value = parser.getValueAsString();
        if (value == null || value.isBlank()) {
            return null;
        }

        try {
            return OffsetDateTime.parse(value, DateTimeFormatter.ISO_OFFSET_DATE_TIME);
        }
        catch (DateTimeParseException e) {
            try {
                return OffsetDateTime.parse(value, V1_FORMAT);
            }
            catch (DateTimeParseException e2) {
                return (OffsetDateTime) context.handleWeirdStringValue(OffsetDateTime.class, value, "Unsupported date-time format");
            }
        }
    }
}
