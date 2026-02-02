package com.transferwise.autotransfer.infrastructure.service.grouplimit;

import com.transferwise.autotransfer.client.balance.BalanceClient;
import com.transferwise.autotransfer.model.grouplimit.MoneyHeldGroupLimit;
import com.transferwise.autotransfer.model.grouplimit.MoveGroupExcessFundCommand;
import com.transferwise.autotransfer.tasks.TaskType;
import com.transferwise.balance.presentation.api.models.Balance;
import com.transferwise.common.baseutils.clock.ClockHolder;
import com.transferwise.tasks.ITaskDataSerializer;
import com.transferwise.tasks.ITasksService;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.UUID;

@Component
@Slf4j
@AllArgsConstructor
public class ProfileGroupExcessFunds {

    private GetGroupLimit getGroupLimit;
    private final ITaskDataSerializer taskDataSerializer;
    private final ITasksService tasksService;
    @Qualifier("non-cached")
    private final BalanceClient balanceClient;

    public void execute(Long profileId) {
        List<MoneyHeldGroupLimit> applicableLimits = getGroupLimit.execute(profileId);
        if (applicableLimits.isEmpty()) {
            log.info("[ProfileGroupExcessFunds] No group limits found for profileId: {}", profileId);
            return;
        }

        applicableLimits.forEach(groupLimit -> {
            log.info("[ProfileGroupExcessFunds] Processing group limit for profileId: {}, groupId: {}, limit: {} {}",
                profileId, groupLimit.groupId(), groupLimit.groupLimit().amount(), groupLimit.groupLimit().currency());
            List<Long> availableBalanceIds = getAvailableBalances(profileId, groupLimit.groupId());

            if (availableBalanceIds.isEmpty()) {
                log.info("[ProfileGroupExcessFunds] No available balances found for profileId: {} in groupId: {}", profileId, groupLimit.groupId());
                return;
            }

            log.info("[ProfileGroupExcessFunds] Found {} available balances for groupId: {}", availableBalanceIds.size(), groupLimit.groupId());

            availableBalanceIds.forEach(balanceId -> {
                log.info("[ProfileGroupExcessFunds] Scheduling task for balanceId: {} (profileId: {}, groupId: {})", balanceId, profileId, groupLimit.groupId());
                moveGroupExcessFunds(profileId, balanceId, groupLimit.groupId());
            });
        });

        log.info("[ProfileGroupExcessFunds] Successfully scheduled MOVE_GROUP_EXCESS_FUND tasks for profileId: {} for {} group limits", profileId, applicableLimits.size());
    }

    private List<Long> getAvailableBalances(Long profileId, Long groupId) {
        return balanceClient.getMultiCurrencyAccountById(profileId, groupId)
            .map(mca -> mca.getBalances().stream()
                .filter(balance -> balance.getAvailableAmount().getValue().compareTo(BigDecimal.ZERO) > 0)
                .map(Balance::getId)
                .toList())
            .orElseGet(() -> {
                log.info("MultiCurrencyAccount not found for profileId: {} and groupId: {}", profileId, groupId);
                return List.of();
            });
    }

    private void moveGroupExcessFunds(Long profileId, Long balanceId, Long groupId) {
        ZonedDateTime now = ZonedDateTime.now(ClockHolder.getClock());
        MoveGroupExcessFundCommand data = new MoveGroupExcessFundCommand(profileId, balanceId, groupId);

        UUID taskId = UUID.randomUUID();
        log.info("[ProfileGroupExcessFunds] Scheduling MOVE_GROUP_EXCESS_FUND task {} for profileId: {}, balanceId: {}, groupId: {}",
            taskId, profileId, balanceId, groupId);

        tasksService.addTask(new ITasksService
            .AddTaskRequest()
            .setTaskId(taskId)
            .setData(taskDataSerializer.serializeToJson(data))
            .setType(TaskType.MOVE_GROUP_EXCESS_FUND.name())
            .setRunAfterTime(now));
    }
}
