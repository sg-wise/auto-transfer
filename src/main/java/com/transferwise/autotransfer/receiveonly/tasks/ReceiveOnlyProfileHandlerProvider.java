package com.transferwise.autotransfer.receiveonly.tasks;

import com.transferwise.autotransfer.client.profile.ProfileClient;
import com.transferwise.profile.interfaces.Profile;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
@RequiredArgsConstructor
public class ReceiveOnlyProfileHandlerProvider {

    @Qualifier("cached")
    private final ProfileClient profileClient;
    private final List<ReceiveOnlyProfileHandler> receiveOnlyProfileHandlers;

    public ReceiveOnlyProfileHandler getApplicableProfileHandler(Long profileId) {
        Profile profile = profileClient.getProfileById(profileId);
        return getApplicableProfileHandler(profile);
    }

    public ReceiveOnlyProfileHandler getApplicableProfileHandler(Profile profile) {
        return receiveOnlyProfileHandlers
            .stream()
            .filter(handler -> handler.handlesProfile(profile))
            .findFirst()
            .orElseThrow(() -> new IllegalArgumentException(
                "No applicable profile handler found for RECEIVE_ONLY profile:" + profile.getId()));
    }

}
