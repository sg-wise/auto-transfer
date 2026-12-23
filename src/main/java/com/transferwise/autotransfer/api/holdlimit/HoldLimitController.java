package com.transferwise.autotransfer.api.holdlimit;

import com.transferwise.autotransfer.client.balancebackoffice.BalanceBackofficeClient;
import com.transferwise.autotransfer.client.balancebackoffice.ReservationReleaseStatus;
import com.transferwise.autotransfer.api.holdlimitexceeded.CloseHoldLimitBreachRequest;
import com.transferwise.autotransfer.api.holdlimitexceeded.HoldLimitBreachTransformCommand;
import com.transferwise.autotransfer.api.holdlimitexceeded.PublicHoldLimitBreach;
import com.transferwise.autotransfer.api.holdlimitexceeded.PublicHoldLimitBreachClosingReason;
import com.transferwise.autotransfer.api.holdlimitexceeded.PublicHoldLimitBreachState;
import com.transferwise.autotransfer.api.holdlimitexceeded.PublicHoldLimitBreachTransformer;
import com.transferwise.autotransfer.config.security.policy.service.CumulativeLimitServicePolicy;
import com.transferwise.autotransfer.holdlimit.ActivateMca;
import com.transferwise.autotransfer.holdlimit.CreateBalanceReservation;
import com.transferwise.autotransfer.holdlimit.DeactivateMca;
import com.transferwise.autotransfer.holdlimit.model.HoldLimitAutoConversionCommand;
import com.transferwise.autotransfer.holdlimit.model.HoldLimitRefundCommand;
import com.transferwise.autotransfer.holdlimit.model.HoldLimitTransferFromBalanceReservationCommand;
import com.transferwise.autotransfer.infrastructure.service.holdlimitexceeded.CompleteHoldLimitRemediation;
import com.transferwise.autotransfer.infrastructure.service.MCADeactivationLogService;
import com.transferwise.autotransfer.infrastructure.service.common.ProfileService;
import com.transferwise.autotransfer.infrastructure.service.excessmoney.ExcessMoneyTransferService;
import com.transferwise.autotransfer.infrastructure.service.holdlimitexceeded.HoldLimitBreachRecordService;
import com.transferwise.autotransfer.model.holdlimitexceeded.CompleteHoldLimitRemediationCommand;
import com.transferwise.autotransfer.model.holdlimitexceeded.HoldLimitRemediationMethod;
import com.transferwise.autotransfer.persistence.model.holdlimitexceeded.HoldLimitBreach;
import com.transferwise.autotransfer.persistence.model.holdlimitexceeded.HoldLimitBreachClosingReason;
import com.transferwise.autotransfer.persistence.repository.HoldLimitBreachRepository;
import com.transferwise.autotransfer.tasks.TaskType;
import com.transferwise.tasks.ITaskDataSerializer;
import com.transferwise.tasks.ITasksService;
import com.wise.api.contracts.errors.codes.access.DefaultAccessErrorCode;
import com.wise.api.contracts.errors.codes.validation.DefaultValidationErrorCode;
import com.wise.api.contracts.errors.exceptions.AccessErrorResponseException;
import com.wise.api.contracts.errors.exceptions.ValidationErrorResponseException;
import com.wise.api.contracts.errors.responses.ValidationProblemDetail;
import com.wise.common.security.annotations.SecurityPolicy;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.http.HttpStatus;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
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
    private final ActivateMca activateMca;
    private final ITasksService tasksService;
    private final ITaskDataSerializer taskDataSerializer;
    private final HoldLimitBreachRepository repository;
    private final HoldLimitBreachRecordService breachRecordService;
    private final PublicHoldLimitBreachTransformer transformer;
    private final CompleteHoldLimitRemediation remediation;
    private final ProfileService profileService;
    private final MCADeactivationLogService deactivationLogService;
    private final ExcessMoneyTransferService excessMoneyTransferService;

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
    public ResponseEntity<BalanceReservationReleaseResponse> releaseBalanceReservation(
        @PathVariable Long profileId,
        @PathVariable Long balanceTransactionId
    ) {
        return ResponseEntity.ok(new BalanceReservationReleaseResponse(balanceBackofficeClient.releaseReservation(profileId, balanceTransactionId)));
    }

    public record BalanceReservationReleaseResponse(ReservationReleaseStatus status) {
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

    @PostMapping(path = "/mca/activate")
    public ResponseEntity<Void> activateMca(@PathVariable Long profileId) {
        activateMca.execute(profileId);
        return ResponseEntity.ok().build();
    }

    /** Allows CLS to access breaches created in Auto Transfer after the public endpoints are routed to CLS. */
    @GetMapping("/breaches")
    public List<PublicHoldLimitBreach> getBreaches(
        @PathVariable Long profileId,
        @RequestParam(required = false) PublicHoldLimitBreachState state,
        @RequestParam(name = "closing_reason", required = false) PublicHoldLimitBreachClosingReason closingReason
    ) {
        HoldLimitBreachClosingReason internalReason = closingReason == null ? null : switch (closingReason) {
            case AUTOMATICALLY_RESOLVED -> HoldLimitBreachClosingReason.RESERVATION_RELEASED;
            case MANUALLY_RESOLVED -> HoldLimitBreachClosingReason.ONE_TIME_REFUND_TO_SPECIFIED_RECIPIENT;
        };
        return repository.findHoldLimitBreachByProfileIdAndFilters(
            profileId, state == PublicHoldLimitBreachState.CLOSED, state == PublicHoldLimitBreachState.OPEN, internalReason
        ).stream().map(breach -> transformer.toPresentation(new HoldLimitBreachTransformCommand(breach))).toList();
    }

    @PostMapping(path = "/breaches", consumes = "application/json")
    public ResponseEntity<Void> closeAllBreaches(@PathVariable Long profileId, @NotNull @RequestBody Long recipientId) {
        String country = profileService.getProfileById(profileId).getAddress().getCountryIso2Code();
        if ("SG".equals(country) || "MY".equals(country) || ("JP".equals(country) && deactivationLogService.latestLogIsDeactivate(profileId))) {
            excessMoneyTransferService.scheduleExcessMoneyTransferTask(profileId, recipientId);
        }
        remediation.execute(CompleteHoldLimitRemediationCommand.builder()
            .method(HoldLimitRemediationMethod.EXCESS_MONEY_ACCOUNT)
            .profileId(profileId)
            .recipientId(recipientId)
            .build());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/breaches/{breachId}")
    public ResponseEntity<Void> closeBreach(
        @PathVariable Long profileId, @PathVariable Long breachId, @Valid @RequestBody CloseHoldLimitBreachRequest request
    ) {
        if (request.state() != PublicHoldLimitBreachState.CLOSED) {
            throw new ValidationErrorResponseException(ValidationProblemDetail.forStatusWithError(
                HttpStatus.BAD_REQUEST, DefaultValidationErrorCode.INVALID_VALUE, "Only state CLOSED is supported", "state"));
        }
        HoldLimitBreach breach = breachRecordService.getHoldLimitBreachById(breachId);
        if (breach == null) {
            throw new ValidationErrorResponseException(ValidationProblemDetail.forStatusWithError(
                HttpStatus.NOT_FOUND, DefaultValidationErrorCode.NOT_FOUND, "Hold limit breach not found: " + breachId, "holdLimitBreachId"));
        }
        if (!profileId.equals(breach.getProfileId())) {
            throw new AccessErrorResponseException(HttpStatus.FORBIDDEN, DefaultAccessErrorCode.FORBIDDEN,
                "Hold limit breach " + breachId + " does not belong to profile " + profileId);
        }
        if (breach.getClosedAt() != null) {
            throw new ValidationErrorResponseException(ValidationProblemDetail.forStatusWithError(
                HttpStatus.BAD_REQUEST, DefaultValidationErrorCode.INVALID_VALUE, "Hold limit breach " + breachId + " is already closed", "holdLimitBreachId"));
        }
        remediation.execute(CompleteHoldLimitRemediationCommand.builder()
            .method(HoldLimitRemediationMethod.ONE_TIME_REFUND_TO_SPECIFIED_RECIPIENT)
            .launchpadTaskId(breachId)
            .recipientId(request.targetRecipientId())
            .profileId(profileId)
            .build());
        return ResponseEntity.noContent().build();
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
