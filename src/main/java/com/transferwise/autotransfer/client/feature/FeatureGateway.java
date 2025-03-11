package com.transferwise.autotransfer.client.feature;

import com.transferwise.feature.apiclient.client.FeatureServiceClient;
import org.springframework.stereotype.Component;

@Component
public class FeatureGateway implements Features {
    private final FeatureServiceClient featureServiceClient;

    public FeatureGateway(FeatureServiceClient featureServiceClient) {
        this.featureServiceClient = featureServiceClient;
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
    public boolean assignForUser(String featureName, Long userId) {
        return featureServiceClient.assignForUser(featureName, userId).isEnabled();
    }
}
