package com.transferwise.autotransfer.model.holdlimitexceeded;

import com.transferwise.autotransfer.persistence.model.holdlimitexceeded.HoldLimitBreach;
import com.wise.balance.interfaces.vo.MoneyValue;
import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class HoldLimitRemediationContextResponse {
    private final Long launchpadTaskId;
    private final Long profileId;
    private final MoneyValue reserved;
    private final MoneyValue limit;

    public static HoldLimitRemediationContextResponse from(HoldLimitBreach task, MoneyValue deposit, MoneyValue limit) {
        return new HoldLimitRemediationContextResponse(
            task.getId(),
            task.getProfileId(),
            deposit,
            limit
        );
    }
}
