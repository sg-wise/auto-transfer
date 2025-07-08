package com.transferwise.autotransfer.switchoff.condition.profileId;

import com.transferwise.autotransfer.switchoff.AutoTransferSwitchOffContext;
import com.transferwise.switchoff.condition.Condition;
import com.transferwise.switchoff.condition.DomainContext;
import lombok.Data;
import lombok.RequiredArgsConstructor;

import java.util.Set;

@Data
@RequiredArgsConstructor
public class ProfileIdMatchesCondition implements Condition {
    private final Set<Long> profileIds;

    @Override
    public Result check(DomainContext domainContext) {
        AutoTransferSwitchOffContext context = (AutoTransferSwitchOffContext) domainContext;

        if (profileIds.contains(context.getProfileId())) {
            return Result.matching();
        }

        return Result.notMatching();
    }
}
