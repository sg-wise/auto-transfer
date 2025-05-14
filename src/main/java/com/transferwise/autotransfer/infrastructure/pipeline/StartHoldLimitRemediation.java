package com.transferwise.autotransfer.infrastructure.pipeline;

import com.transferwise.autotransfer.client.asiagateway.AsiaGatewayClient;
import com.transferwise.autotransfer.client.asiagateway.ExcessMoneyAccountModel;
import com.transferwise.autotransfer.infrastructure.service.holdlimitexceeded.CreateBalanceReservation;
import com.transferwise.autotransfer.model.holdlimitexceeded.OpenLaunchpadTaskCommand;
import com.transferwise.autotransfer.model.holdlimitexceeded.StartHoldLimitRemediationCommand;
import com.transferwise.autotransfer.tasks.TaskType;
import com.transferwise.common.baseutils.clock.ClockHolder;
import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.tasks.ITaskDataSerializer;
import com.transferwise.tasks.ITasksService;
import com.wise.service.task.interfaces.Money;
import java.math.BigDecimal;
import java.time.ZonedDateTime;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Component
@Slf4j
@AllArgsConstructor
public class StartHoldLimitRemediation {

    private final AsiaGatewayClient asiaGatewayClient;
    private final CreateBalanceReservation createBalanceReservation;
    private final ITaskDataSerializer taskDataSerializer;
    private final ITasksService tasksService;

    public void execute(StartHoldLimitRemediationCommand command) {

        Long balanceReservationId = createBalanceReservation.reserve(command.profileId(),
                command.depositEventBalanceId(),
                command.depositEventGroupId(),
                command.launchpadTaskAmountCurrency(),
                command.launchpadTaskAmountValue(),
                command.reservationUUID());

        ExcessMoneyAccountModel externalAccount = asiaGatewayClient.getExcessMoneyAccount(command.profileId());

        if (externalAccount != null) {
            createTransferFromBalance(command.profileId(), command.launchpadTaskAmountValue(), command.launchpadTaskAmountCurrency(),
                externalAccount.getRecipientId());
            return;
        }

        createLaunchpadTask(command.profileId(), balanceReservationId,
            new Money(command.launchpadTaskAmountCurrency(), command.launchpadTaskAmountValue()), command.transferId());
    }

    private void createTransferFromBalance(Long profileId, BigDecimal amount, SiteCurrency transferCurrency, Long recipientId) {
    }

    private void createLaunchpadTask(Long profileId, Long balanceReservationId, Money transferAmount, Long transferId) {

        ZonedDateTime now = ZonedDateTime.now(ClockHolder.getClock());
        OpenLaunchpadTaskCommand data = new OpenLaunchpadTaskCommand(profileId, balanceReservationId, transferAmount, transferId);

        UUID taskId = UUID.randomUUID();
        log.info("[StartHoldLimitRemediation] Scheduling OPEN_LAUNCHPAD_TASK task {}", taskId);

        tasksService.addTask(new ITasksService
            .AddTaskRequest()
            .setTaskId(taskId)
            .setData(taskDataSerializer.serializeToJson(data))
            .setType(TaskType.OPEN_LAUNCHPAD_TASK.name())
            .setRunAfterTime(now));
    }

}
