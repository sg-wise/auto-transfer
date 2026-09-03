package com.transferwise.autotransfer.client.feature;

public interface Features {
  boolean isEnabled(String featureName);

  boolean isEnabledForProfile(String featureName, Long profileId);

  boolean isEnabledForUser(String featureName, Long userId);

  boolean assignForProfile(String featureName, Long profileId);

  boolean assignForUser(String featureName, Long userId);

  boolean saveAssignmentForProfile(String featureName, Long profileId, Boolean enabled);
}
