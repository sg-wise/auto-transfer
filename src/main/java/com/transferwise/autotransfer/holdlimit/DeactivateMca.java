package com.transferwise.autotransfer.holdlimit;

import com.transferwise.autotransfer.infrastructure.service.BalanceLimitService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class DeactivateMca {

    private final BalanceLimitService balanceLimitService;

    public void execute(Long profileId) {
        balanceLimitService.performDeactivation(profileId);
    }
}
