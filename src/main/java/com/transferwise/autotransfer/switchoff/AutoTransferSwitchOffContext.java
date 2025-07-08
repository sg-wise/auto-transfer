package com.transferwise.autotransfer.switchoff;

import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.switchoff.condition.DomainContext;
import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class AutoTransferSwitchOffContext implements DomainContext {
    private SiteCurrency sourceCurrency;

    private Long bankAccountId;

    private Long profileId;
}
