package com.transferwise.autotransfer.infrastructure.service;

import static java.lang.String.format;

public class ProfileNotFoundException extends RuntimeException {
    public ProfileNotFoundException(Long profileId) {
        super(format("Profile with profileId: %d not found", profileId));
    }
}
