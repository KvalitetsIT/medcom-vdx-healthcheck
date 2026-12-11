package dk.medcom.healthcheck.service;

import org.openapitools.model.ApiVersion;
import dk.medcom.healthcheck.service.model.HealthcheckResult;
import dk.medcom.healthcheck.service.model.MeetingStatus;
import dk.medcom.healthcheck.service.model.ProvisionStatus;

import java.util.UUID;

public interface HealthcheckService {
    HealthcheckResult checkHealth();

    HealthcheckResult checkHealthWithProvisioning();

    HealthcheckResult checkHealthWithProvisioningAndSms(String phone);

    MeetingStatus getStatus(UUID uuid, ApiVersion apiVersion);

    ProvisionStatus getProvisionStatus(UUID uuid, ApiVersion apiVersion);
}
