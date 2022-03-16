package com.transferwise.autotransfer.client.feature;

import com.transferwise.feature.presentation.api.model.AssignmentDTO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

@Slf4j
@Component
@RequiredArgsConstructor
public class RestFeatureServiceClient implements FeatureServiceClient {

    private final RestTemplate featureServiceRestTemplate;
    private static final String GET_ASSIGNMENT_FOR_PROFILE_ENDPOINT = "/api/v1/features/{featureName}/assignment?profileId={profileId}";

    @Override
    public boolean isEnabledForProfile(String featureName, Long profileId) {
        try {
            var assignmentDTO = featureServiceRestTemplate.getForObject(
                    GET_ASSIGNMENT_FOR_PROFILE_ENDPOINT,
                    AssignmentDTO.class,
                    featureName,
                    profileId.toString()
            );
            if (assignmentDTO == null) {
                return false;
            }
            return assignmentDTO.getEnabled();
        } catch (Exception e) {
            log.warn("An error occurred while getting data from feature service for feature {} and profileId {}", featureName, profileId, e);
            return false;
        }
    }
}
