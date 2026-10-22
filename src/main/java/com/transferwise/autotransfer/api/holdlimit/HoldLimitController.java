package com.transferwise.autotransfer.api.holdlimit;

import com.transferwise.autotransfer.client.balancebackoffice.BalanceBackofficeClient;
import com.transferwise.autotransfer.config.security.policy.service.CumulativeLimitServicePolicy;
import com.transferwise.autotransfer.holdlimit.CreateBalanceReservation;
import com.transferwise.autotransfer.holdlimit.DeactivateMca;
import com.transferwise.autotransfer.holdlimit.model.HoldLimitAutoConversionCommand;
import com.transferwise.autotransfer.holdlimit.model.HoldLimitRefundCommand;
import com.transferwise.autotransfer.holdlimit.model.HoldLimitTransferFromBalanceReservationCommand;
import com.transferwise.autotransfer.tasks.TaskType;
import com.transferwise.tasks.ITaskDataSerializer;
import com.transferwise.tasks.ITasksService;
import com.wise.common.security.annotations.SecurityPolicy;
import jakarta.validation.Valid;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Slf4j
@Validated
@RestController
@RequiredArgsConstructor
@RequestMapping(path = "/v1/hold-limit/profiles/{profileId}")
@SecurityPolicy(CumulativeLimitServicePolicy.class)
public class HoldLimitController {

    private final CreateBalanceReservation createBalanceReservation;
    private final BalanceBackofficeClient balanceBackofficeClient;
    private final DeactivateMca deactivateMca;
    private final ITasksService tasksService;
    private final ITaskDataSerializer taskDataSerializer;

    @PostMapping(path = "/balance-reservations", consumes = "application/json")
    public ResponseEntity<BalanceReservationResponse> createBalanceReservation(
        @PathVariable Long profileId,
        @Valid @RequestBody CreateBalanceReservationRequest request
    ) {
        Long balanceReservationId = createBalanceReservation.reserve(
            profileId,
            request.balanceId(),
            request.groupId(),
            request.allowedBalanceIds(),
            request.reservationCurrency(),
            request.reservationAmount(),
            request.reservationIdempotencyId()
        );

        return ResponseEntity.ok(new BalanceReservationResponse(balanceReservationId));
    }

    @DeleteMapping(path = "/balance-reservations/{balanceTransactionId}")
    public ResponseEntity<Void> releaseBalanceReservation(@PathVariable Long profileId, @PathVariable Long balanceTransactionId) {
        balanceBackofficeClient.releaseReservation(profileId, balanceTransactionId);
        return ResponseEntity.ok().build();
    }

    @PostMapping(path = "/transfers/from-balance-reservation", consumes = "application/json")
    public ResponseEntity<TaskScheduledResponse> scheduleTransferFromBalanceReservation(
        @PathVariable Long profileId,
        @Valid @RequestBody ScheduleTransferFromBalanceReservationRequest request
    ) {
        HoldLimitTransferFromBalanceReservationCommand command = new HoldLimitTransferFromBalanceReservationCommand(
            profileId,
            request.recipientId(),
            request.balanceReservationId()
        );

        addTask(request.idempotencyId(), TaskType.HOLD_LIMIT_TRANSFER_FROM_BALANCE_RESERVATION, command, request.runAfterTime());
        return ResponseEntity.ok(new TaskScheduledResponse(request.idempotencyId()));
    }

    @PostMapping(path = "/auto-conversions", consumes = "application/json")
    public ResponseEntity<TaskScheduledResponse> scheduleAutoConversion(
        @PathVariable Long profileId,
        @Valid @RequestBody ScheduleAutoConversionRequest request
    ) {
        HoldLimitAutoConversionCommand command = new HoldLimitAutoConversionCommand(
            profileId,
            request.userId(),
            request.sourceBalanceId(),
            request.sourceAmount(),
            request.sourceCurrency(),
            request.targetCurrency(),
            request.transferId()
        );

        addTask(request.idempotencyId(), TaskType.HOLD_LIMIT_AUTO_CONVERSION, command, request.runAfterTime());
        return ResponseEntity.ok(new TaskScheduledResponse(request.idempotencyId()));
    }

    @PostMapping(path = "/refunds", consumes = "application/json")
    public ResponseEntity<TaskScheduledResponse> scheduleRefund(
        @PathVariable Long profileId,
        @Valid @RequestBody ScheduleRefundRequest request
    ) {
        HoldLimitRefundCommand command = new HoldLimitRefundCommand(
            profileId,
            request.transferIdToRefund(),
            request.balanceReservationId()
        );

        addTask(request.idempotencyId(), TaskType.HOLD_LIMIT_REFUND, command, request.runAfterTime());
        return ResponseEntity.ok(new TaskScheduledResponse(request.idempotencyId()));
    }

    @PostMapping(path = "/mca/deactivate")
    public ResponseEntity<Void> deactivateMca(@PathVariable Long profileId) {
        deactivateMca.execute(profileId);
        return ResponseEntity.ok().build();
    }

    private void addTask(UUID taskId, TaskType taskType, Object command, Instant runAfterTime) {
        ITasksService.AddTaskRequest addTaskRequest = new ITasksService.AddTaskRequest()
            .setTaskId(taskId)
            .setType(taskType.name())
            .setData(taskDataSerializer.serializeToJson(command));
        if (runAfterTime != null) {
            addTaskRequest.setRunAfterTime(runAfterTime.atZone(ZoneOffset.UTC));
        }
        tasksService.addTask(addTaskRequest);
    }

}
