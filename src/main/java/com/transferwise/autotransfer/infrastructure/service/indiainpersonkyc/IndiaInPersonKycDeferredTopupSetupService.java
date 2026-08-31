package com.transferwise.autotransfer.infrastructure.service.indiainpersonkyc;

import com.transferwise.autotransfer.api.indiainpersonkyc.IndiaInPersonKycDeferredTopupSetupRequest;
import com.transferwise.autotransfer.model.IndiaInPersonKycDeferredTopupSetupCommand;
import com.transferwise.autotransfer.tasks.TaskType;
import com.transferwise.autotransfer.util.DefaultJsonConverter;
import com.transferwise.common.baseutils.jackson.JsonConverter;
import com.transferwise.tasks.ITasksService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * Service responsible for creating a TW task to set up a deferred top-up auto-transfer
 * as part of the India in-person KYC flow.
 *
 * <p>The {@code endToEndId} from the request is used directly as the TW task ID, providing
 * request-level idempotency: if {@code inr-orchestrator} retries with the same {@code endToEndId},
 * no duplicate task is created and the API still returns successfully.
 *
 * <p>The actual transfer setup is handled asynchronously by
 * {@link com.transferwise.autotransfer.tasks.processor.IndiaInPersonKycDeferredTopupSetupTaskProcessor}.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class IndiaInPersonKycDeferredTopupSetupService {

    private final ITasksService tasksService;
    private static final JsonConverter jsonConverter = DefaultJsonConverter.instance();

    /**
     * Creates a TW task to set up the deferred top-up auto-transfer.
     *
     * @param request the setup request from inr-orchestrator
     */
    public void createTask(IndiaInPersonKycDeferredTopupSetupRequest request) {
        var command = IndiaInPersonKycDeferredTopupSetupCommand.builder()
            .profileId(request.getProfileId())
            .sourceCurrency(request.getSourceCurrency())
            .targetCurrency(request.getTargetCurrency())
            .targetAmount(request.getTargetAmount())
            .endToEndId(request.getEndToEndId())
            .build();

        var addTaskResponse = tasksService.addTask(
            new ITasksService.AddTaskRequest()
                .setTaskId(request.getEndToEndId())
                .setType(TaskType.INDIA_IN_PERSON_KYC_DEFERRED_TOPUP_SETUP.name())
                .setData(jsonConverter.fromObjectToBytes(command))
        );

        if (addTaskResponse.getResult() == ITasksService.AddTaskResponse.Result.ALREADY_EXISTS) {
            log.info(
                "Task={} already exists for endToEndId={}, profileId={}, returning success",
                TaskType.INDIA_IN_PERSON_KYC_DEFERRED_TOPUP_SETUP.name(), request.getEndToEndId(), request.getProfileId()
            );
        } else {
            log.info(
                "Created task={}, taskId={}, endToEndId={}, profileId={}",
                TaskType.INDIA_IN_PERSON_KYC_DEFERRED_TOPUP_SETUP.name(), addTaskResponse.getTaskId(), request.getEndToEndId(), request.getProfileId()
            );
        }
    }
}
