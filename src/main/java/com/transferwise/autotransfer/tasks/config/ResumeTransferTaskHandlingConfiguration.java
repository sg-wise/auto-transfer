package com.transferwise.autotransfer.tasks.config;

import static com.transferwise.autotransfer.tasks.TaskType.RESUME_TRANSFER;

import com.transferwise.autotransfer.infrastructure.service.AutoTransferService;
import com.transferwise.autotransfer.tasks.TaskConfigurationHelper;
import com.transferwise.tasks.handler.interfaces.ISyncTaskProcessor;
import com.transferwise.tasks.handler.interfaces.ITaskHandler;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Slf4j
@RequiredArgsConstructor
@Configuration
public class ResumeTransferTaskHandlingConfiguration {

    private final TaskConfigurationHelper taskConfigurationHelper;
    private final AutoTransferService autoTransferService;

    @Bean
    public ITaskHandler resumeTransferTaskHandler() {
        return taskConfigurationHelper.buildTaskHandler(
            task -> RESUME_TRANSFER.name().equals(task.getType()),
            taskConfigurationHelper.buildSyncTaskProcessor(Long.class, (task, transferId) -> {
                try {
                    autoTransferService.resumeTransfer(task.getId(), transferId);
                    return ISyncTaskProcessor.ProcessResult.ResultCode.DONE;
                } catch (Exception e) {
                    log.error("Error occurred while processing resume transfer task for transferId={}", transferId, e);
                    return ISyncTaskProcessor.ProcessResult.ResultCode.COMMIT_AND_RETRY;
                }
            })
        );
    }
}
