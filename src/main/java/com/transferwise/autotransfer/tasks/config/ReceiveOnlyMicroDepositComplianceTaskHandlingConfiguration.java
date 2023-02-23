package com.transferwise.autotransfer.tasks.config;

import com.transferwise.autotransfer.receiveonly.service.ReceiveOnlyComplianceCheckService;
import com.transferwise.autotransfer.tasks.TaskConfigurationHelper;
import com.transferwise.tasks.handler.ExponentialTaskRetryPolicy;
import com.transferwise.tasks.handler.interfaces.ISyncTaskProcessor;
import com.transferwise.tasks.handler.interfaces.ITaskHandler;
import com.transferwise.tasks.handler.interfaces.ITaskRetryPolicy;
import com.wise.balance.interfaces.event.v2.DepositEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

import static com.transferwise.autotransfer.tasks.TaskType.RECEIVE_ONLY_MICRO_DEPOSIT_COMPLIANCE_CHECK;

@Slf4j
@RequiredArgsConstructor
@Configuration
public class ReceiveOnlyMicroDepositComplianceTaskHandlingConfiguration {
    private final TaskConfigurationHelper taskConfigurationHelper;
    private final ReceiveOnlyComplianceCheckService receiveOnlyComplianceCheckService;

    private static final Long MAX_TRIES = 20L;

    public final ITaskRetryPolicy taskRetryPolicy =
        new ExponentialTaskRetryPolicy()
            .setDelay(Duration.ofHours(12))
            .setMaxDelay(Duration.ofHours(24))
            .setMaxCount(MAX_TRIES);
    @Bean
    public ITaskHandler receiveInrMicroDepositComplianceCheckTaskHandler() {
        return taskConfigurationHelper.buildTaskHandler(
            task -> RECEIVE_ONLY_MICRO_DEPOSIT_COMPLIANCE_CHECK.name().equals(task.getType()),
            taskConfigurationHelper.buildSyncTaskProcessor(DepositEvent.class, (task, depositEvent) -> {
                try {
                    var result = receiveOnlyComplianceCheckService.checkAndExecuteMicroDepositRefund(task.getId(), depositEvent, task.getSubType());
                    if (result.isCheckSuccessful() || task.getProcessingTriesCount() >= MAX_TRIES) {
                        return ISyncTaskProcessor.ProcessResult.ResultCode.DONE;
                    } else {
                        return ISyncTaskProcessor.ProcessResult.ResultCode.COMMIT_AND_RETRY;
                    }
                } catch (Exception e) {
                    log.error("Error occurred while trying to run micro deposit compliance check for receive only profile with profileId={} and trigger={}", depositEvent.getProfileId(), task.getSubType(), e);
                    return ISyncTaskProcessor.ProcessResult.ResultCode.COMMIT_AND_RETRY;
                }
            }),
            taskRetryPolicy
        );
    }
}
