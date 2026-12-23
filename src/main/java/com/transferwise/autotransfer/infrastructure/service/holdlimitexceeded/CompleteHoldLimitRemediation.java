package com.transferwise.autotransfer.infrastructure.service.holdlimitexceeded;

import com.transferwise.autotransfer.client.balancebackoffice.BalanceBackofficeClient;
import com.transferwise.autotransfer.client.balancebackoffice.ReservationReleaseStatus;
import com.transferwise.autotransfer.client.bankdetailspayment.BankDetailsPaymentClient;
import com.transferwise.autotransfer.model.TransferFromBalanceReservationCommand;
import com.transferwise.autotransfer.model.holdlimitexceeded.CloseHoldLimitBreachTaskCommand;
import com.transferwise.autotransfer.model.holdlimitexceeded.CompleteHoldLimitRemediationCommand;
import com.transferwise.autotransfer.persistence.model.holdlimitexceeded.HoldLimitBreach;
import com.transferwise.autotransfer.persistence.model.holdlimitexceeded.HoldLimitBreachClosingReason;
import com.transferwise.autotransfer.tasks.TaskType;
import com.transferwise.common.baseutils.clock.ClockHolder;
import com.transferwise.tasks.ITaskDataSerializer;
import com.transferwise.tasks.ITasksService;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.ZonedDateTime;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Component
@Slf4j
@AllArgsConstructor
public class CompleteHoldLimitRemediation {

    private final HoldLimitBreachService holdLimitBreachService;
    private final ITaskDataSerializer taskDataSerializer;
    private final ITasksService tasksService;
    private final HoldLimitBreachRecordService holdLimitBreachRecordService;
    private final BalanceBackofficeClient balanceBackofficeClient;
    private final BankDetailsPaymentClient bankDetailsPaymentClient;

    public void execute(CompleteHoldLimitRemediationCommand command) {
        switch (command.method()) {
            case ONE_TIME_REFUND_TO_SPECIFIED_RECIPIENT:
                closeHoldLimitBreachAndScheduleATransfer(command.launchpadTaskId(), command.recipientId(), HoldLimitBreachClosingReason.ONE_TIME_REFUND_TO_SPECIFIED_RECIPIENT);
                break;
            case EXCESS_MONEY_ACCOUNT:
                closeAllOpenHoldLimitBreachAndScheduleTransfers(command.profileId(), command.recipientId());
                break;
            case REFUND_TO_SENDER:
                // We want to (in order)
                // 1. Close launchpad task
                // 2. Release the reservation
                // 3. Create the payment return with the unreserved funds
                closeHoldLimitBreach(command.launchpadTaskId(), HoldLimitBreachClosingReason.REFUND_TO_SENDER);
                HoldLimitBreach holdLimitBreach = holdLimitBreachRecordService.getHoldLimitBreachById(command.launchpadTaskId());
                ReservationReleaseStatus releaseStatus = balanceBackofficeClient.releaseReservation(
                    command.profileId(),
                    holdLimitBreach.getBalanceReservationId()
                );
                switch (releaseStatus) {
                    case RELEASED -> bankDetailsPaymentClient.createPaymentReturn(command.depositPaymentId(), command.profileId());
                    case COMPLETED -> log.warn("Skipping payment return for completed reservation. profileId={}, reservationId={}",
                        command.profileId(), holdLimitBreach.getBalanceReservationId());
                }
                break;
        }
    }

    private void closeAllOpenHoldLimitBreachAndScheduleTransfers(Long profileId, Long recipientId) {
        List<HoldLimitBreach> openHoldLimitBreachForProfile = holdLimitBreachRecordService.getAllOpenHoldLimitBreachForProfileId(profileId);
        log.info("[CompleteHoldLimitRemediationOrchestrator] Given recipient: {} is External Account for profileId: {}, closing {} tasks for profile.",
            recipientId, profileId,
            openHoldLimitBreachForProfile.stream().map(HoldLimitBreach::getId).collect(Collectors.toList()));
        for (HoldLimitBreach holdLimitBreach : openHoldLimitBreachForProfile) {
            closeHoldLimitBreachAndScheduleATransfer(holdLimitBreach.getId(), recipientId, HoldLimitBreachClosingReason.EXCESS_MONEY_ACCOUNT);
        }
    }

    private void closeHoldLimitBreachAndScheduleATransfer(Long holdLimitBreachId, Long recipientId, HoldLimitBreachClosingReason closingReason) {
        HoldLimitBreach holdLimitBreach = holdLimitBreachService.getHoldLimitBreach(holdLimitBreachId);
        scheduleTransfer(holdLimitBreach.getProfileId(), holdLimitBreach.getBalanceReservationId(), recipientId);
        closeHoldLimitBreach(holdLimitBreach.getId(), closingReason);
    }

    private void scheduleTransfer(Long profileId, Long balanceReservationId, Long recipientId) {
        ZonedDateTime now = ZonedDateTime.now(ClockHolder.getClock());
        TransferFromBalanceReservationCommand data = new TransferFromBalanceReservationCommand(profileId, recipientId, balanceReservationId);

        UUID taskId = UUID.nameUUIDFromBytes(("transfer-from-balance-reservation-" + "complete-hold-limit-remediation" + profileId + balanceReservationId + recipientId).getBytes());
        log.info("[CompleteHoldLimitRemediation] Scheduling TRANSFER_FROM_BALANCE_RESERVATION task {} for profileId {}", taskId, profileId);

        tasksService.addTask(new ITasksService
            .AddTaskRequest()
            .setTaskId(taskId)
            .setData(taskDataSerializer.serializeToJson(data))
            .setType(TaskType.TRANSFER_FROM_BALANCE_RESERVATION.name())
            .setRunAfterTime(now));
    }

    private void closeHoldLimitBreach(Long holdLimitBreachId, HoldLimitBreachClosingReason closingReason) {
        ZonedDateTime now = ZonedDateTime.now(ClockHolder.getClock());
        CloseHoldLimitBreachTaskCommand data = new CloseHoldLimitBreachTaskCommand(holdLimitBreachId, closingReason);

        UUID taskId = UUID.nameUUIDFromBytes(("close-launchpad-task-" + "complete-hold-limit-remediation" + holdLimitBreachId).getBytes());
        log.info("[CompleteHoldLimitRemediation] Scheduling CLOSE_LAUNCHPAD_TASK task {} for holdLimitBreachId {}", taskId, holdLimitBreachId);

        tasksService.addTask(new ITasksService
            .AddTaskRequest()
            .setTaskId(taskId)
            .setData(taskDataSerializer.serializeToJson(data))
            .setType(TaskType.CLOSE_LAUNCHPAD_TASK.name())
            .setRunAfterTime(now));
    }
}
