package com.transferwise.autotransfer.receiveonly.tasks;

import com.transferwise.autotransfer.client.transfer.TransferClient;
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

	@Override
	public ProcessResult process(ITask task) {
		var success = false;
		try {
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
