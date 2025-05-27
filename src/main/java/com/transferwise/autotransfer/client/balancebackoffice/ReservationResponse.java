package com.transferwise.autotransfer.client.balancebackoffice;

import com.wise.balance.interfaces.response.steps.StepResponse;
import com.wise.balance.interfaces.vo.BalanceAfterValue;
import com.wise.balance.interfaces.vo.DebitValue;
import com.wise.balance.interfaces.vo.MoneyValue;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import java.util.List;
import lombok.Builder;

@Builder
public record ReservationResponse(Long balanceTransactionId, MoneyValue amount, List<DebitValue> debits, String type, String state,
                                  String channelName, String channelReferenceId, List<BalanceAfterValue> balancesAfter, Instant creationTime,
                                  List<StepResponse> steps, @NotNull String reason, String creator, String ticketUrl) {
}
