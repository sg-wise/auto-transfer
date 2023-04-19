package com.transferwise.autotransfer.infrastructure.service;

import com.transferwise.account.interfaces.v2.Account;
import com.transferwise.autotransfer.client.accountDetails.AccountDetailsClient;
import com.transferwise.autotransfer.client.asiagateway.AsiaGatewayClient;
import com.transferwise.autotransfer.client.asiagateway.ExcessMoneyAccountModel;
import com.transferwise.autotransfer.model.ExcessMoney;
import com.transferwise.autotransfer.model.ExcessMoneyTransfer;
import com.transferwise.autotransfer.model.ExcessMoneyTransferEvent;
import com.transferwise.autotransfer.tasks.TaskType;
import com.transferwise.common.baseutils.clock.ClockHolder;
import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.tasks.ITasksService;
import com.transferwise.tasks.TaskDataSerializer;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Slf4j
@Service
public class ExcessMoneyTransferService {
    @Autowired
    private ExcessMoneyConditionService excessMoneyConditionService;

    @Autowired
    private AsiaGatewayClient asiaGatewayClient;

    @Autowired
    private AccountDetailsClient accountDetailsClient;

    @Autowired
    private TaskDataSerializer taskDataSerializer;

    @Autowired
    private ITasksService tasksService;

    public List<ExcessMoneyTransfer> getExcessMoneyTransferList(Long profileId, SiteCurrency currency) {

        List<ExcessMoney> excessBalances = excessMoneyConditionService.getExcessMoneyList(
            profileId,
            currency);

        if (excessBalances.isEmpty()) {
            log.info("[EXCESS MONEY] Balance for profile={} is below the threshold", profileId);
            return List.of();
        }
        List<ExcessMoneyTransfer> excessMoneyTransfers = new ArrayList<>(excessBalances.size());
        excessBalances.forEach(e -> {
            log.info("[EXCESS MONEY] Excess money for profile {} is {} {}",
                e.getProfile().getId(),
                e.getExcessAmount().getValue().toString(),
                e.getExcessAmount().getCurrency().getCode());
            ExcessMoneyAccountModel excessMoneyAccount = asiaGatewayClient.getExcessMoneyAccount(e.getProfile().getId());
            Long recipientId = excessMoneyAccount == null ? null : excessMoneyAccount.getRecipientId();

            excessMoneyTransfers.add(new ExcessMoneyTransfer(e, excessMoneyAccount, recipientId));
        });
        return excessMoneyTransfers;
    }

    public void scheduleExcessMoneyTransferTask(Long profileId, Long recipientId) {
        Account recipientAccount = accountDetailsClient.getAccount(recipientId);
        ExcessMoneyTransferEvent data = new ExcessMoneyTransferEvent(profileId, profileId, SiteCurrency.valueOf(recipientAccount.getCurrency()));

        UUID taskId = UUID.randomUUID();
        ZonedDateTime scheduledTime = ZonedDateTime.now(ClockHolder.getClock());
        log.info("[ExcessMoneyTransferService] Scheduling task {} to {}", taskId, scheduledTime);

        tasksService.addTask(new ITasksService
            .AddTaskRequest()
            .setTaskId(taskId)
            .setData(taskDataSerializer.serializeToJson(data))
            .setType(TaskType.EXCESS_MONEY_TRANSFER.name())
            .setRunAfterTime(scheduledTime));
    }
}
