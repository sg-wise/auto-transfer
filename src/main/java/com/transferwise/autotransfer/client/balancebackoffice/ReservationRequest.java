package com.transferwise.autotransfer.client.balancebackoffice;

import com.transferwise.fx.payment.SiteCurrency;
import com.wise.balance.interfaces.vo.MoneyValue;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import lombok.Builder;

@Builder
public record ReservationRequest(MoneyValue amount, SiteCurrency currency, boolean overdraftAllowed, boolean useSavingsAllowed,
                                 boolean ignoreConversionFee, @NotNull String reason, @NotNull String ticketUrl, List<SiteCurrency> allowedSources,
                                 List<SiteCurrency> disallowedSources, List<Long> allowedBalanceIds, Long groupId, String productName,
                                 String productReferenceId, boolean skipLimitCheck) {

}
