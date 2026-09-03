package com.transferwise.autotransfer.client.feature;

import com.transferwise.feature.apiclient.client.FeatureServiceClient;
import com.transferwise.feature.interfaces.dto.AssignmentDTO;
import org.springframework.stereotype.Component;

@Component
public class FeatureGateway implements Features {
    private final FeatureServiceClient featureServiceClient;

    public FeatureGateway(FeatureServiceClient featureServiceClient) {
        this.featureServiceClient = featureServiceClient;
    }

    @Override
    public boolean isEnabled(String featureName) {
        return featureServiceClient.isEnabled(featureName);
    }

    @Override
    public boolean isEnabledForProfile(String featureName, Long profileId) {
        return featureServiceClient.isEnabledForProfile(featureName, profileId);
    }

    @Override
    public boolean assignForProfile(String featureName, Long profileId) {
        return featureServiceClient.assignForProfile(featureName, profileId).isEnabled();
    }

    @Override
    public boolean isEnabledForUser(String featureName, Long userId) {
        return featureServiceClient.isEnabledForUser(featureName, userId);
    }

    @Override
    public boolean assignForUser(String featureName, Long userId) {
        return featureServiceClient.assignForUser(featureName, userId).isEnabled();
    }

    @Override
    public boolean saveAssignmentForProfile(String featureName, Long profileId, Boolean turnOn) {
        return featureServiceClient.saveAssignmentForProfile(profileId, AssignmentDTO.buildEnabled(featureName, turnOn ? 1 : 0)).isEnabled();
    }
}
