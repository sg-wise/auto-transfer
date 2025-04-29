package com.transferwise.autotransfer.infrastructure.pipeline;

import com.transferwise.autotransfer.client.asiagateway.AsiaGatewayClient;
import com.transferwise.autotransfer.client.asiagateway.ExcessMoneyAccountModel;
import com.transferwise.autotransfer.infrastructure.service.holdlimitexceeded.LaunchpadTaskService;
import com.transferwise.autotransfer.model.StartHoldLimitRemediationCommand;
import com.transferwise.fx.payment.SiteCurrency;
import com.wise.service.task.interfaces.Money;
import java.math.BigDecimal;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Component
@Slf4j
@AllArgsConstructor
public class StartHoldLimitRemediation {

    private final LaunchpadTaskService launchpadTaskService;
    private final AsiaGatewayClient asiaGatewayClient;

    public void execute(StartHoldLimitRemediationCommand command) {

        ExcessMoneyAccountModel externalAccount = asiaGatewayClient.getExcessMoneyAccount(command.profileId());

        if (externalAccount != null) {
            createTransferFromBalance(command.profileId(), command.launchpadTaskAmountValue(), command.launchpadTaskAmountCurrency(),
                externalAccount.getRecipientId());
            return;
        }

        Long balanceReservationId = null;

        if (command.shouldReserveFunds()) {
            balanceReservationId = createBalanceReservation(command.profileId(), command.launchpadTaskAmountValue(),
                command.launchpadTaskAmountCurrency());
        }

        launchpadTaskService.openLaunchpadTask(command.profileId(), balanceReservationId,
            new Money(command.launchpadTaskAmountCurrency(), command.launchpadTaskAmountValue()),
            command.transferId());
    }


    private Long createBalanceReservation(Long profileId, BigDecimal reservationAmount, SiteCurrency reservationCurrency) {
        return null;
    }

    private void createTransferFromBalance(Long profileId, BigDecimal amount, SiteCurrency transferCurrency, Long recipientId) {
    }

}
