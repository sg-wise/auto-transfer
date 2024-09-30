package com.transferwise.autotransfer.tasks.processor;

import com.transferwise.autotransfer.tasks.TaskConfigurationHelper;
import com.transferwise.autotransfer.tasks.handler.ReceiveOnlyProfileAddressCountryUpdatedHandler;
import com.transferwise.autotransfer.util.DefaultJsonConverter;
import com.transferwise.common.baseutils.jackson.JsonConverter;
import com.transferwise.profile.interfaces.ProfileUpdatedEvent;
import com.transferwise.tasks.domain.ITask;
import com.transferwise.tasks.handler.interfaces.ISyncTaskProcessor;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@RequiredArgsConstructor
@Component
public class ReceiveOnlyProfileAddressCountryUpdatedTaskProcessor implements ISyncTaskProcessor {

	private final JsonConverter jsonConverter = DefaultJsonConverter.instance();
	private final ReceiveOnlyProfileAddressCountryUpdatedHandler handler;
    private final TaskConfigurationHelper taskConfigurationHelper;

	@Override
	public ProcessResult process(ITask task) {
        // Temporary logic to migrate to wkp
        if (taskConfigurationHelper.shouldSkipTaskProcessingForWkpMigration(task)) {
            jsonConverter.toObject(task.getData(), ProfileUpdatedEvent.class);
            log.info("Successfully processed profile updated event with {}. Skip processing and mark task as done", task.getSubType());
            return new ProcessResult().setResultCode(ProcessResult.ResultCode.DONE);
        }

		ProfileUpdatedEvent event = jsonConverter.toObject(task.getData(), ProfileUpdatedEvent.class);

		try {
			handler.handle(event, task.getProcessingTriesCount());
		} catch (Exception ex) {
			log.error("Error handling ProfileUpdatedEvent for profile={}, taskId={}", event.getAggregateId(), task.getVersionId().toString(), ex);
			return new ProcessResult().setResultCode(ProcessResult.ResultCode.COMMIT_AND_RETRY);
		}

		return new ProcessResult().setResultCode(ProcessResult.ResultCode.DONE);
	}

	@Override
	public boolean isTransactional(ITask task) {
		return false;
	}
}
