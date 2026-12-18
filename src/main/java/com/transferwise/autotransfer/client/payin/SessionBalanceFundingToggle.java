package com.transferwise.autotransfer.client.payin;

import com.transferwise.autotransfer.client.feature.Features;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class SessionBalanceFundingToggle {

    public static final String SESSION_BASED_BALANCE_FUNDING = "auto-transfer-session-based-balance-funding";

    private final Features features;

    public boolean isEnabled(Long profileId) {
        return features.assignForProfile(SESSION_BASED_BALANCE_FUNDING, profileId);
    }
}
