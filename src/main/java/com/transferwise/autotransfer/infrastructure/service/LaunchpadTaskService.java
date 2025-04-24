package com.transferwise.autotransfer.infrastructure.service;

import static com.wise.service.task.interfaces.TaskResourceType.HOLD_LIMIT_EXCEEDED;

import com.transferwise.autotransfer.persistence.model.LaunchpadTask;
import com.wise.service.task.client.TaskServiceClient;
import com.wise.service.task.interfaces.Money;
import com.wise.service.task.interfaces.TaskAssignee;
import com.wise.service.task.interfaces.TaskStatus;
import com.wise.service.task.interfaces.command.TaskResourceCommand;
import com.wise.service.task.interfaces.command.save_task.collect_excess_money_transfer_recipient.SaveCollectExcessMoneyTransferRecipientCommand;
import java.time.Instant;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@AllArgsConstructor
public class LaunchpadTaskService {

    private final LaunchpadTaskRecordService launchpadTaskRecordService;
    private final TaskServiceClient taskServiceClient;

    public void openLaunchpadTask(Long profileId, Long balanceReservationId, Money launchpadTaskAmount, Long transferId) {
        LaunchpadTask launchpadTask = launchpadTaskRecordService.createLaunchpadTaskEntry(profileId, balanceReservationId);
        taskServiceClient.saveTask(getNewTaskCommand(launchpadTask.getId(), launchpadTask.getCreatedAt(), profileId, launchpadTaskAmount, transferId));
    }

    public void closeLaunchpadTask(Long launchpadTaskId, Long profileId, Money launchpadTaskAmount, Long transferId) {
        LaunchpadTask launchpadTask = launchpadTaskRecordService.markLaunchpadTaskEntryAsClosed(launchpadTaskId);
        taskServiceClient.saveTask(getCompleteTaskCommand(launchpadTaskId, launchpadTask.getCreatedAt(), launchpadTask.getClosedAt(), profileId, launchpadTaskAmount, transferId));
    }

    private SaveCollectExcessMoneyTransferRecipientCommand getNewTaskCommand(Long launchpadTaskId, Instant createdAt, Long profileId, Money launchpadTaskAmount,
        Long transferId) {
        return new SaveCollectExcessMoneyTransferRecipientCommand(
            new TaskResourceCommand(
                HOLD_LIMIT_EXCEEDED,
                launchpadTaskId.toString(),
                createdAt,
                createdAt
            ),
            new TaskAssignee(
                profileId,
                null
            ),
            TaskStatus.NEW,
            null,
            launchpadTaskAmount,
            transferId
        );
    }

    private SaveCollectExcessMoneyTransferRecipientCommand getCompleteTaskCommand(Long launchpadTaskId, Instant createdAt, Instant closedAt, Long profileId,
        Money launchpadTaskAmount, Long transferId) {
        return new SaveCollectExcessMoneyTransferRecipientCommand(
            new TaskResourceCommand(
                HOLD_LIMIT_EXCEEDED,
                launchpadTaskId.toString(),
                createdAt,
                closedAt
            ),
            new TaskAssignee(
                profileId,
                null
            ),
            TaskStatus.COMPLETED,
            closedAt,
            launchpadTaskAmount,
            transferId
        );
    }

}
