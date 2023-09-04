package com.transferwise.autotransfer.tasks.config;

import com.transferwise.autotransfer.tasks.TaskConfigurationHelper;
import com.transferwise.autotransfer.tasks.processor.BackfillProfileIdTaskProcessor;
import com.transferwise.tasks.handler.interfaces.ITaskHandler;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import static com.transferwise.autotransfer.tasks.TaskType.BACKFILL_PROFILE_ID;

@Slf4j
@RequiredArgsConstructor
@Configuration
public class BackfillProfileIdTaskConfiguration {
	private final TaskConfigurationHelper taskConfigurationHelper;
	private final BackfillProfileIdTaskProcessor backfillProfileIdTaskProcessor;

	@Bean
	public ITaskHandler backfillProfileIdForAutoTransferTable() {
		return taskConfigurationHelper.buildTaskHandler(
				task -> BACKFILL_PROFILE_ID.name().equals(task.getType()),
				backfillProfileIdTaskProcessor);
	}
}
