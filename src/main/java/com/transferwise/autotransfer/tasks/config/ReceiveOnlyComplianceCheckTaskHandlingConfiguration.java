package com.transferwise.autotransfer.tasks.config;

import com.transferwise.autotransfer.receiveonly.service.ReceiveOnlyComplianceCheckService;
import com.transferwise.autotransfer.tasks.TaskConfigurationHelper;
import com.transferwise.tasks.handler.interfaces.ISyncTaskProcessor;
import com.transferwise.tasks.handler.interfaces.ITaskHandler;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import static com.transferwise.autotransfer.tasks.TaskType.RECEIVE_ONLY_COMPLIANCE_CHECK;

@Slf4j
@RequiredArgsConstructor
@Configuration
public class ReceiveOnlyComplianceCheckTaskHandlingConfiguration {

	private final TaskConfigurationHelper taskConfigurationHelper;
	private final ReceiveOnlyComplianceCheckService receiveOnlyComplianceCheckService;

	@Bean
	public ITaskHandler receiveInrComplianceCheckTaskHandler() {
		return taskConfigurationHelper.buildTaskHandler(
				task -> RECEIVE_ONLY_COMPLIANCE_CHECK.name().equals(task.getType()),
				taskConfigurationHelper.buildSyncTaskProcessor(Long.class, (task, profileId) -> {
					try {
						receiveOnlyComplianceCheckService.runComplianceCheck(profileId, task.getSubType());
						return ISyncTaskProcessor.ProcessResult.ResultCode.DONE;
					} catch (Exception e) {
						log.error("Error occurred while trying to run compliance check for receive only profile with profileId={} and trigger={}", profileId, task.getSubType(), e);
						return ISyncTaskProcessor.ProcessResult.ResultCode.COMMIT_AND_RETRY;
					}
				})
		);
	}
}
