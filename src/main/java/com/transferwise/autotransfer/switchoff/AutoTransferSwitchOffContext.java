package com.transferwise.autotransfer.switchoff;

import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.switchoff.condition.DomainContext;
import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.Set;

@Data
@AllArgsConstructor
public class AutoTransferSwitchOffContext implements DomainContext {
    private SiteCurrency sourceCurrency;

    private Long bankAccountId;
}
