package com.transferwise.autotransfer.tasks.processor;

import com.transferwise.autotransfer.tasks.handler.ReceiveOnlyProfileAddressCountryUpdatedHandler;
import com.transferwise.common.mapper.JsonConverter;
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

	private final JsonConverter jsonConverter;
	private final ReceiveOnlyProfileAddressCountryUpdatedHandler handler;

	@Override
	public ProcessResult process(ITask task) {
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
