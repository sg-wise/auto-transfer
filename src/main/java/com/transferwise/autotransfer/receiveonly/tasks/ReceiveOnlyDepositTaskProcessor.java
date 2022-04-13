package com.transferwise.autotransfer.receiveonly.tasks;

import com.transferwise.balance.api.event.v2.DepositEvent;
import com.transferwise.common.mapper.JsonConverter;
import com.transferwise.tasks.domain.ITask;
import com.transferwise.tasks.handler.interfaces.ISyncTaskProcessor;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;


@Slf4j
@Component
@RequiredArgsConstructor
public class ReceiveOnlyDepositTaskProcessor implements ISyncTaskProcessor {

	private final JsonConverter jsonConverter;
	private final ReceiveOnlyDepositProcessor receiveOnlyDepositProcessor;
	private final MeterRegistry meterRegistry;

	@Override
	public ProcessResult process(ITask task) {
		var idempotenceId = task.getId();
		var depositEvent = jsonConverter.toObject(task.getData(), DepositEvent.class);
		var success = false;

		try {
			// TODO: temporarily disable this until CSTs from previous r.INR feature have been removed
//			receiveOnlyDepositProcessor.autoTransfer(depositEvent, idempotenceId);
			success = true;
		} finally {
			meterRegistry.counter("process_receive_only_deposit", "success", String.valueOf(success)).increment();
		}

		return new ISyncTaskProcessor.ProcessResult().setResultCode(ProcessResult.ResultCode.DONE);
	}
}
