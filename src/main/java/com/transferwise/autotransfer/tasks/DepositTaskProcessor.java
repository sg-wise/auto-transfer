package com.transferwise.autotransfer.tasks;

import com.transferwise.autotransfer.client.ClientException;
import com.transferwise.autotransfer.infrastructure.pipeline.AutoTransferPipeline;
import com.transferwise.autotransfer.infrastructure.pipeline.OwnershipException;
import com.transferwise.balance.api.event.DepositEvent;
import com.transferwise.common.mapper.JsonConverter;
import com.transferwise.tasks.domain.Task;
import com.transferwise.tasks.handler.interfaces.ISyncTaskProcessor;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

import java.util.UUID;


@Slf4j
@Component
@RequiredArgsConstructor
public class DepositTaskProcessor implements ISyncTaskProcessor {

	@Autowired
	private JsonConverter jsonConverter;

	@Autowired
	@Qualifier("balance_deposit_pipeline")
	private AutoTransferPipeline pipelineProcessor;

	@Autowired
	MeterRegistry meterRegistry;

    @Override
    public ProcessResult process(Task task) {

    	UUID transferId = getTransferIdFromTask(task);
	    DepositEvent event = jsonConverter.toObject(task.getData(), DepositEvent.class);
	    log.info("Processing a deposit task via Auto transfer pipeline with id:{} and accountId: {} ", task.getId(),  event.getAccountId());

	    ProcessResult.ResultCode processResultCode = ProcessResult.ResultCode.DONE;
	    try {
		    pipelineProcessor.process(event, transferId);
		    log.info("Completed task with id:{} and event for account:{}", task.getId(), event.getAccountId());
		    meterRegistry.counter("deposit.success", "success", "true").increment();
	    } catch (OwnershipException e) {
		    log.error("Error occurred while processing task:{} due to Ownership. Exception:{}", task.getId(), e);
		    e.print();
		    meterRegistry.counter("deposit.failed", "cause", "ownership").increment();
		    processResultCode = ProcessResult.ResultCode.DONE;
	    } catch (ClientException e) {
		    log.error("Error occurred while processing. Will commit and retry. Exception: {}", e);
		    meterRegistry.counter("deposit.failed", "client", e.getClient()).increment();
		    e.print();
		    processResultCode = ProcessResult.ResultCode.COMMIT_AND_RETRY;
	    } catch (Exception e) {
		    meterRegistry.counter("deposit.failed", "cause", "unknown").increment();
		    log.error("Error occurred while processing. Will commit and retry. Exception: {}", e);
			processResultCode = ProcessResult.ResultCode.COMMIT_AND_RETRY;
		}
	    return new ISyncTaskProcessor.ProcessResult().setResultCode(processResultCode);
    }

	private UUID getTransferIdFromTask(Task task) {
		return task.getId();
	}
}
