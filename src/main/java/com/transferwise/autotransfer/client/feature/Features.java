package com.transferwise.autotransfer.client.feature;

public interface Features {
    boolean isEnabledForProfile(String featureName, Long profileId);

    boolean assignForProfile(String featureName, Long profileId);

    boolean assignForUser(String featureName, Long userId);
}
