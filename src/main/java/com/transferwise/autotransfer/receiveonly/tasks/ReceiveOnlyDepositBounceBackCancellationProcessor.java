package com.transferwise.autotransfer.receiveonly.tasks;

import com.transferwise.autotransfer.client.transfer.TransferClient;
import com.transferwise.autotransfer.tasks.TaskConfigurationHelper;
import com.transferwise.autotransfer.util.DefaultJsonConverter;
import com.transferwise.common.baseutils.jackson.JsonConverter;
import com.transferwise.tasks.domain.ITask;
import com.transferwise.tasks.handler.interfaces.ISyncTaskProcessor;
import com.transferwise.transfer.api.TransferStateChangeEvent;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class ReceiveOnlyDepositBounceBackCancellationProcessor implements ISyncTaskProcessor {

	private final TransferClient transferClient;
	private final JsonConverter jsonConverter = DefaultJsonConverter.instance();
	private final MeterRegistry meterRegistry;
    private final TaskConfigurationHelper taskConfigurationHelper;

	@Override
	public ProcessResult process(ITask task) {
		var success = false;
		try {
            // Temporary logic to migrate to wkp
            if (taskConfigurationHelper.shouldSkipTaskProcessingForWkpMigration(task)) {
                jsonConverter.toObject(task.getData(), TransferStateChangeEvent.class);
                log.info("Successfully processed transfer state (bounce) change event with {}. Skip processing and mark task as done", task.getSubType());
                return new ProcessResult().setResultCode(ProcessResult.ResultCode.DONE);
            }
			var transferStateChangeEvent = jsonConverter.toObject(task.getData(), TransferStateChangeEvent.class);
			var transferId = transferStateChangeEvent.getTransferId();
			transferClient.cancelTransfer(transferId);
			success = true;
		} finally {
			meterRegistry.counter("cancelling_deposit_transfer", "success", String.valueOf(success)).increment();
		}
		return new ProcessResult().setResultCode(ProcessResult.ResultCode.DONE);
	}
}
