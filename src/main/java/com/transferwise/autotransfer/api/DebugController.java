package com.transferwise.autotransfer.api;

import com.transferwise.autotransfer.client.selfservice.SelfServiceClient;
import com.transferwise.autotransfer.config.security.policy.backoffice.DebugDevPolicy;
import com.transferwise.autotransfer.config.security.policy.backoffice.SouthEastAsiaDevPolicy;
import com.transferwise.autotransfer.api.indiainpersonkyc.IndiaInPersonKycDeferredTopupSetupRequest;
import com.transferwise.autotransfer.infrastructure.service.indiainpersonkyc.IndiaInPersonKycDeferredTopupSetupService;
import com.transferwise.autotransfer.infrastructure.service.jpydefaultholdinglimitnotif.SendJpyDefaultHoldingLimitNotif;
import com.transferwise.autotransfer.persistence.model.AutoTransfer;
import com.transferwise.autotransfer.persistence.repository.AutoTransferRepository;
import com.transferwise.autotransfer.receiveonly.tasks.IndiaReceiveOnlyProfileHandler;
import com.transferwise.autotransfer.tasks.TaskType;
import com.transferwise.autotransfer.util.DefaultJsonConverter;
import com.transferwise.common.baseutils.jackson.JsonConverter;
import com.transferwise.tasks.ITasksService;
import com.wise.balance.interfaces.event.v2.DepositEvent;
import com.wise.common.security.annotations.AllOf;
import com.wise.common.security.annotations.SecurityPolicy;
import com.wise.mmruleexecutor.client.MmRuleExecutorClient;
import com.wise.mmruleexecutor.limits.interfaces.model.LimitKey;
import com.wise.mmruleexecutor.limits.interfaces.model.ProfileLimitQuery;
import com.wise.mmruleexecutor.limits.interfaces.model.response.ProfileLimit;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Slf4j
@RestController
@RequestMapping(path = {"/v1/debug"})
@AllArgsConstructor
@SecurityPolicy(DebugDevPolicy.class)
public class DebugController {

    private final ITasksService tasksService;
    private final JsonConverter jsonConverter = DefaultJsonConverter.instance();
    private final SelfServiceClient selfServiceClient;
    private final MmRuleExecutorClient mmRuleExecutorClient;
    private final SendJpyDefaultHoldingLimitNotif sendJpyDefaultHoldingLimitNotif;
    private final AutoTransferRepository autoTransferRepository;
    private final IndiaInPersonKycDeferredTopupSetupService deferredTopupSetupService;

    // temporary endpoint added to retrigger processing a deposit event
    @PostMapping(path = "/auto-transfer-receive-only-deposit-event", consumes = "application/json")
    public ResponseEntity autoTransferReceiveOnlyDepositEvent(@RequestBody DepositEvent depositEvent) {
        var task =
            tasksService.addTask(
                new ITasksService.AddTaskRequest()
                    .setTaskId(UUID.randomUUID())
                    .setType(TaskType.RECEIVE_ONLY_DEPOSIT.name())
                    .setData(jsonConverter.fromObjectToBytes(depositEvent))
            );
        return ResponseEntity.ok(task.getTaskId());
    }

    @PostMapping(path = "/open-missing-payment-request", consumes = "application/json")
    public ResponseEntity<String> openMissingPaymentRequestSelfService(@RequestParam Long payoutTransferId, @RequestParam String depositChannelReference) {
        selfServiceClient.openSelfServiceCase(
            payoutTransferId,
            SelfServiceClient.Type.MISSING_PAYMENT_REQUEST,
            new IndiaReceiveOnlyProfileHandler.MissingPaymentRequestPayloadDto(depositChannelReference));
        return ResponseEntity.ok("DONE");
    }

    @PostMapping(path = "/replay-auto-transfer-event", consumes = "application/json")
    public ResponseEntity<List<UUID>> autoTransferReceiveOnlyDepositEvent(@RequestBody List<Long> transferIds) {
        var taskIds = transferIds.stream().map(id -> {
            var task =
                tasksService.addTask(
                    new ITasksService.AddTaskRequest()
                        .setTaskId(UUID.randomUUID())
                        .setType(TaskType.REPLAY_AUTO_TRANSFER_CREATED_EVENT.name())
                        .setSubType(id.toString())
                );
            return task.getTaskId();
        }).toList();
        return ResponseEntity.ok(taskIds);
    }

    @GetMapping(path = "/profileLimit/{profileId}/{limitKey}")
    @SecurityPolicy(anyOf = {
        @AllOf(SouthEastAsiaDevPolicy.class)
    })
    public ResponseEntity<ProfileLimit> getProfileLimit(@PathVariable Long profileId, @PathVariable String limitKey) {
        log.info("Getting profile limit for profileId: {} and limitKey: {}", profileId, limitKey);
        ProfileLimitQuery query = ProfileLimitQuery
            .builder()
            .profileId(profileId)
            .limitKey(LimitKey.valueOf(limitKey))
            .build();
        ProfileLimit profileLimit = mmRuleExecutorClient.getProfileLimit(query).block();
        log.info("Profile limit for profileId: {} and limitKey: {} is: {}", profileId, limitKey, profileLimit);
        return ResponseEntity.ok(profileLimit);
    }

    @PostMapping(path = "/jpy-limit-2-month-notification/{profileId}/send")
    @SecurityPolicy(anyOf = {
        @AllOf(SouthEastAsiaDevPolicy.class)
    })
    public ResponseEntity sendJpyDefaultHoldingLimitNotif(@PathVariable Long profileId, @RequestParam Instant expiryTime) {
        sendJpyDefaultHoldingLimitNotif.execute(profileId, expiryTime);
        return ResponseEntity.ok("Notification sent");
    }

    @GetMapping(path = "/auto-transfers")
    public ResponseEntity<Page<AutoTransfer>> getAutoTransfers(
        @RequestParam Long profileId,
        @RequestParam AutoTransfer.FlowType flowType,
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "50") int size
    ) {
        String caller = SecurityContextHolder.getContext().getAuthentication().getPrincipal().toString();
        log.info(
            "Getting auto-transfer records for profileId: {}, flowType: {}, page: {}, size: {}, caller: {}",
            profileId, flowType, page, size, caller
        );
        Page<AutoTransfer> result = autoTransferRepository.findByProfileIdAndFlowType(profileId, flowType.name(), PageRequest.of(page, size));
        log.info("Found {} auto-transfer records for profileId: {}, flowType: {}", result.getTotalElements(), profileId, flowType);
        return ResponseEntity.ok(result);
    }

    @DeleteMapping(path = "/auto-transfers/{id}")
    public ResponseEntity<String> deleteAutoTransfer(@PathVariable Long id) {
        String caller = SecurityContextHolder.getContext().getAuthentication().getPrincipal().toString();
        log.info("Deleting auto-transfer record with id: {}, caller: {}", id, caller);
        var autoTransfer = autoTransferRepository.findById(id);
        if (autoTransfer.isEmpty()) {
            log.info("Auto-transfer record with id: {} not found, caller: {}", id, caller);
            return ResponseEntity.notFound().build();
        }
        var record = autoTransfer.get();
        log.info(
            "Deleting auto-transfer record id: {}, profileId: {}, flowType: {}, transferId: {}, caller: {}",
            id, record.getProfileId(), record.getFlowType(), record.getTransferId(), caller
        );
        autoTransferRepository.deleteById(id);
        return ResponseEntity.ok("Deleted");
    }

    @PostMapping(path = "/india-in-person-kyc/deferred-topup-setup", consumes = "application/json")
    public ResponseEntity<Void> setupIndiaInPersonKycDeferredTopup(@Valid @RequestBody IndiaInPersonKycDeferredTopupSetupRequest request) {
        String caller = SecurityContextHolder.getContext().getAuthentication().getPrincipal().toString();
        log.info(
            "Creating INDIA_IN_PERSON_KYC_DEFERRED_TOPUP_SETUP task for profileId: {}, endToEndId: {}, caller: {}",
            request.getProfileId(), request.getEndToEndId(), caller
        );
        deferredTopupSetupService.createTask(request);
        return ResponseEntity.ok().build();
    }
}
