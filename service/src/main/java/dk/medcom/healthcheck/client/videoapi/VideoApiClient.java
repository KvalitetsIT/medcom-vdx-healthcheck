package dk.medcom.healthcheck.client.videoapi;

import dk.medcom.healthcheck.client.videoapi.model.CreateMeeting;
import dk.medcom.healthcheck.client.videoapi.model.Meeting;
import dk.medcom.healthcheck.client.Result;
import dk.medcom.healthcheck.client.videoapi.model.SchedulingInfo;

import java.util.UUID;

public interface VideoApiClient {

    Result<Meeting> createMeetingV1(String accessToken, CreateMeeting meeting);

    Result<Meeting> createMeetingV2(String accessToken, CreateMeeting meeting);

    Result<Meeting> closeMeetingV1(String accessToken, UUID meetingUuid);

    Result<Meeting> closeMeetingV2(String accessToken, UUID meetingUuid);

    Result<SchedulingInfo> readSchedulingInfoV1(String accessToken, UUID meetingUuid);

    Result<SchedulingInfo> readSchedulingInfoV2(String accessToken, UUID meetingUuid);
}
