package com.transferwise.autotransfer.api;

import com.transferwise.autotransfer.client.selfservice.SelfServiceClient;
import com.transferwise.autotransfer.config.security.policy.backoffice.DebugDevPolicy;
import com.transferwise.autotransfer.config.security.policy.backoffice.SouthEastAsiaDevPolicy;
import com.transferwise.autotransfer.infrastructure.service.jpydefaultholdinglimitnotif.SendJpyDefaultHoldingLimitNotif;
import com.transferwise.autotransfer.model.CreateReceiveOnlyAccountError;
import com.transferwise.autotransfer.model.CreateReceiveOnlyAccountRequest;
import com.transferwise.autotransfer.model.CreateReceiveOnlyAccountResponse;
import com.transferwise.autotransfer.receiveonly.service.ReceiveOnlyAccountService;
import com.transferwise.autotransfer.receiveonly.service.ReceiveOnlyAccountValidationException;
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
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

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
    private final ReceiveOnlyAccountService receiveOnlyAccountService;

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

    @PostMapping(path = "/receive-only-account/{profileId}", consumes = "application/json")
    public ResponseEntity<CreateReceiveOnlyAccountResponse> submitReceiveOnlyAccount(
        @PathVariable Long profileId,
        @RequestBody CreateReceiveOnlyAccountRequest request
    ) {
        try {
            var account = receiveOnlyAccountService.setReceiveOnlyBankAccountForProfile(profileId, request);
            return ResponseEntity.ok(CreateReceiveOnlyAccountResponse.builder().account(account).build());
        } catch (ReceiveOnlyAccountValidationException e) {
            return ResponseEntity.unprocessableEntity()
                .body(CreateReceiveOnlyAccountResponse.builder().error(e.getError()).build());
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                .body(CreateReceiveOnlyAccountResponse.builder()
                    .error(CreateReceiveOnlyAccountError.builder().message(e.getMessage()).build())
                    .build());
        }
    }

    @PostMapping(path = "/jpy-limit-2-month-notification/{profileId}/send")
    @SecurityPolicy(anyOf = {
        @AllOf(SouthEastAsiaDevPolicy.class)
    })
    public ResponseEntity sendJpyDefaultHoldingLimitNotif(@PathVariable Long profileId, @RequestParam Instant expiryTime) {
        sendJpyDefaultHoldingLimitNotif.execute(profileId, expiryTime);
        return ResponseEntity.ok("Notification sent");
    }
}
