package com.transferwise.autotransfer.tasks.config;

import static com.transferwise.autotransfer.tasks.TaskType.RECEIVE_ONLY_COMPLIANCE_CHECK;

import com.transferwise.autotransfer.receiveonly.service.ReceiveOnlyComplianceCheckService;
import com.transferwise.autotransfer.tasks.TaskConfigurationHelper;
import com.transferwise.tasks.handler.ExponentialTaskRetryPolicy;
import com.transferwise.tasks.handler.interfaces.ISyncTaskProcessor.ProcessResult.ResultCode;
import com.transferwise.tasks.handler.interfaces.ITaskHandler;
import com.transferwise.tasks.handler.interfaces.ITaskRetryPolicy;
import java.time.Duration;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Slf4j
@RequiredArgsConstructor
@Configuration
public class ReceiveOnlyComplianceCheckTaskHandlingConfiguration {

	private final TaskConfigurationHelper taskConfigurationHelper;
	private final ReceiveOnlyComplianceCheckService receiveOnlyComplianceCheckService;

    private final Long MAX_TRIES = 20L;

	public final ITaskRetryPolicy taskRetryPolicy =
			new ExponentialTaskRetryPolicy()
					.setDelay(Duration.ofHours(12))
					.setMaxDelay(Duration.ofHours(24))
					.setMaxCount(MAX_TRIES);
	@Bean
	public ITaskHandler receiveInrComplianceCheckTaskHandler() {
		return taskConfigurationHelper.buildTaskHandler(
				task -> RECEIVE_ONLY_COMPLIANCE_CHECK.name().equals(task.getType()),
				taskConfigurationHelper.buildSyncTaskProcessor(Long.class, (task, profileId) -> {
					try {
						var result = receiveOnlyComplianceCheckService.runComplianceCheck(profileId, task.getSubType(), task.getProcessingTriesCount());
						if (result.isCheckSuccessful() || task.getProcessingTriesCount() >= MAX_TRIES) {
							return ResultCode.DONE;
						} else {
							return ResultCode.COMMIT_AND_RETRY;
						}
					} catch (Exception e) {
						log.error("Error occurred while trying to run compliance check for receive only profile with profileId={} and trigger={}", profileId, task.getSubType(), e);
						return ResultCode.COMMIT_AND_RETRY;
					}
				}),
        taskRetryPolicy
		);
	}
}
