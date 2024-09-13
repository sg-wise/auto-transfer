package com.transferwise.autotransfer.infrastructure.service;

import com.transferwise.account.interfaces.v2.Account;
import com.transferwise.autotransfer.client.accountdetails.AccountDetailsClient;
import com.transferwise.autotransfer.client.asiagateway.AsiaGatewayClient;
import com.transferwise.autotransfer.client.asiagateway.ExcessMoneyAccountModel;
import com.transferwise.autotransfer.model.ExcessMoney;
import com.transferwise.autotransfer.model.ExcessMoneyTransfer;
import com.transferwise.autotransfer.model.ExcessMoneyTransferEvent;
import com.transferwise.autotransfer.tasks.TaskType;
import com.transferwise.common.baseutils.clock.ClockHolder;
import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.profile.interfaces.Profile;
import com.transferwise.tasks.ITasksService;
import com.transferwise.tasks.TaskDataSerializer;
import com.wise.balance.interfaces.vo.MoneyValue;
import java.time.ZonedDateTime;
import java.util.Optional;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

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

    public Optional<ExcessMoneyTransfer> getExcessMoneyTransfer(Long profileId, SiteCurrency currency) {

        Optional<ExcessMoney> maybeExcessBalance = excessMoneyConditionService.getExcessMoney(
            profileId,
            currency);

        if (maybeExcessBalance.isEmpty()) {
            log.info("[EXCESS MONEY] Balance for profile={} is below the threshold", profileId);
            return Optional.empty();
        }

        Profile profile = maybeExcessBalance.get().getProfile();
        MoneyValue excessAmount = maybeExcessBalance.get().getExcessAmount();

        log.info("[EXCESS MONEY] Excess money for profile {} is {} {}",
            profile.getId(),
            excessAmount.getValue(),
            excessAmount.getCurrency());
            ExcessMoneyAccountModel excessMoneyAccount = asiaGatewayClient.getExcessMoneyAccount(profile.getId());
            Long recipientId = excessMoneyAccount == null ? null : excessMoneyAccount.getRecipientId();

            return Optional.of(new ExcessMoneyTransfer(maybeExcessBalance.get(), excessMoneyAccount, recipientId));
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
