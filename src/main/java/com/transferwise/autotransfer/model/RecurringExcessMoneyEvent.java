package com.transferwise.autotransfer.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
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
@JsonIgnoreProperties(ignoreUnknown = true)
public class RecurringExcessMoneyEvent {
    private Long depositProfileId;
    private SiteCurrency depositCurrency;
    private Instant depositCreationTime;
    private Long balanceLimitExcessId;
}
