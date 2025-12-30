package com.transferwise.autotransfer.api;

import com.transferwise.fx.payment.SiteCurrency;
import lombok.*;

import java.math.BigDecimal;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@RequiredArgsConstructor
public class AutoWithdrawal {
    UUID idempotenceId;
    BigDecimal balanceAmount;
    SiteCurrency balanceCurrency;
    @Builder.Default
    SiteCurrency payoutCurrency = SiteCurrency.INR;
    Long recipientId;
    @NonNull
    String jiraTicketId;
}
