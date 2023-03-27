package com.transferwise.autotransfer.model;

import com.transferwise.fx.payment.SiteCurrency;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class RecurringExcessMoneyEvent {
    private Long depositProfileId;
    private SiteCurrency depositCurrency;
    private Instant depositCreationTime;
}
