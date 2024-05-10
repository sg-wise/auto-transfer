package com.transferwise.autotransfer.tasks.processor;

import com.transferwise.autotransfer.tasks.handler.TransactionCreatedV2EventHandler;
import com.transferwise.autotransfer.util.DefaultJsonConverter;
import com.transferwise.bankstatements.events.TransactionCreatedV2;
import com.transferwise.common.baseutils.jackson.JsonConverter;
import com.transferwise.tasks.domain.ITask;
import com.transferwise.tasks.handler.interfaces.ISyncTaskProcessor;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class TransactionCreatedV2EventTaskProcessor implements ISyncTaskProcessor {

	private final JsonConverter jsonConverter = DefaultJsonConverter.instance();
	private final TransactionCreatedV2EventHandler handler;

	@Override
	public ProcessResult process(ITask task) {
		TransactionCreatedV2 event = jsonConverter.toObject(task.getData(), TransactionCreatedV2.class);

		try {
			handler.handle(event);
		} catch (Exception e) {
			log.error("Error handling TransactionCreatedV2 event of id={}, taskId={}", event.getId(), task.getVersionId().toString(), e);
			return new ProcessResult().setResultCode(ProcessResult.ResultCode.COMMIT_AND_RETRY);
		}

		return new ProcessResult().setResultCode(ProcessResult.ResultCode.DONE);
	}

	@Override
	public boolean isTransactional(ITask task) {
		return false;
	}
}
