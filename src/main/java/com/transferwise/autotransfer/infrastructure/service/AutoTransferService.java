package com.transferwise.autotransfer.infrastructure.service;

import static com.transferwise.autotransfer.tasks.TaskType.RESUME_TRANSFER;

import com.google.common.base.Preconditions;
import com.transferwise.autotransfer.client.payin.BalanceFundingRequest;
import com.transferwise.autotransfer.client.payin.PayinServiceClient;
import com.transferwise.autotransfer.client.payin.SessionBalanceFundingToggle;
import com.transferwise.autotransfer.client.transfer.TransferClient;
import com.transferwise.autotransfer.receiveonly.ReceiveOnlyComplianceCheckTrigger;
import com.transferwise.autotransfer.receiveonly.service.ReceiveOnlyComplianceCheckService;
import com.transferwise.autotransfer.util.DefaultJsonConverter;
import com.transferwise.common.baseutils.jackson.JsonConverter;
import com.transferwise.payin.interfaces.attempt.PaymentAttemptResponse;
import com.transferwise.payin.interfaces.attempt.ResponseStatus;
import com.transferwise.tasks.ITasksService;
import com.transferwise.transfer.api.RequestStateName;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class AutoTransferService {

    private final ITasksService tasksService;
    private static final JsonConverter jsonConverter = DefaultJsonConverter.instance();
    private final TransferClient transferClient;
    private final PayinServiceClient payinServiceClient;
    private final SessionBalanceFundingToggle sessionBalanceFundingToggle;
    private final ReceiveOnlyComplianceCheckService receiveOnlyComplianceCheckService;

    private static final String AUTO_TRANSFER_NAMESPACE_UUID = "d2bd06c9-8c9a-4ce4-95ac-6f8c826ccfeb";

    public void addResumeTransferTask(Long transferId) {
        ITasksService.AddTaskResponse addTaskResponse = tasksService.addTask(new ITasksService.AddTaskRequest()
            .setTaskId(UUID.nameUUIDFromBytes((AUTO_TRANSFER_NAMESPACE_UUID + transferId).getBytes())) // only 1 task per transferId should be created
            .setType(RESUME_TRANSFER.name())
            .setData(jsonConverter.fromObjectToBytes(transferId))
        );

        log.info("Added task with taskId={} to resume transfer for transferId={}", addTaskResponse.getTaskId(), transferId);
    }

    public void resumeTransfer(UUID taskId, Long transferId) {
        var transfer = transferClient.findForFunding(transferId)
            .orElseThrow(() -> new IllegalArgumentException("Unable to get transfer for transferId=" + transferId));

        // transfer should still be in NEW state when SS closes
        if (RequestStateName.NEW.name().equals(transfer.getState())) {
            try {
                payForTransferUsingBalance(BalanceFundingRequest.builder()
                    .transferId(transferId)
                    .profileId(transfer.getProfileId())
                    .payinSessionId(transfer.getPayinSessionId())
                    .build());
            } finally {
                receiveOnlyComplianceCheckService.addReceiveOnlyComplianceCheckTask(transfer.getProfileId(),
                    ReceiveOnlyComplianceCheckTrigger.BALANCE_DEPOSIT.name(), taskId, ReceiveOnlyComplianceCheckService.SCHEDULED_TASK_RUN_AFTER);
            }
        } else {
            // to remove log after rollout
            log.info("Transfer state is not NEW for transferId={} and state={}", transferId, transfer.getState());
        }
    }

    private void payForTransferUsingBalance(BalanceFundingRequest request) {
        if (sessionBalanceFundingToggle.isEnabled(request.getProfileId())) {
            payinServiceClient.processBalancePayin(request);
            return;
        }
        var result = payinServiceClient.makePayment(request);

        log.info("Payment attempt result for transferId={} is {} {}", request.getTransferId(), result.map(PaymentAttemptResponse::getStatus).orElse(null),
            result.map(PaymentAttemptResponse::getErrorCode).orElse(""));
        Preconditions.checkArgument(result.filter(r -> r.getStatus() != ResponseStatus.REJECTED).isPresent(),
            "Pay-in rejected for transferId=" + request.getTransferId());
    }
}
