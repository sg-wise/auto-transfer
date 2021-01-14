package com.transferwise.autotransfer.tasks.processor;

import com.transferwise.autotransfer.client.ClientException;
import com.transferwise.autotransfer.infrastructure.pipeline.AutoTransferPipeline;
import com.transferwise.autotransfer.infrastructure.pipeline.OwnershipException;
import com.transferwise.autotransfer.service.messaging.notification.NotificationService;
import com.transferwise.balance.api.event.v2.DepositEvent;
import com.transferwise.common.mapper.JsonConverter;
import com.transferwise.tasks.domain.ITask;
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

	@Autowired
	NotificationService notificationService;

    @Override
    public ProcessResult process(ITask iTask) {

    	Task task = (Task)iTask;

    	UUID transferId = getTransferIdFromTask(task);
	    DepositEvent event = jsonConverter.toObject(task.getData(), DepositEvent.class);
	    log.info("Processing a deposit task via Auto transfer pipeline with id:{} and accountId: {} ", task.getId(),  event.getAccountId());

	    ProcessResult.ResultCode processResultCode = ProcessResult.ResultCode.DONE;
	    try {
		    pipelineProcessor.process(event, transferId, task.getProcessingTriesCount());
		    log.info("Completed task with id:{} and event for account:{}", task.getId(), event.getAccountId());
		    meterRegistry.counter("deposit.success", "success", "true").increment();
	    } catch (OwnershipException e) {
		    log.error("Error occurred while processing task:{} due to Ownership. Exception:{}", task.getId(), e);
		    e.print();
		    meterRegistry.counter("deposit.failed", "cause", "ownership").increment();
		    notificationService.notify(String.format("Ownership error occurred in task %s and for user profile %s", transferId, event.getProfileId()));
		    processResultCode = ProcessResult.ResultCode.COMMIT_AND_RETRY;
	    } catch (ClientException e) {
		    log.error("Error occurred while processing. Will commit and retry. Exception: {}", e);
		    meterRegistry.counter("deposit.failed", "client", e.getClient()).increment();
		    notificationService.notify(String.format("Client error occurred in task %s and for user profile %s Client %s", transferId, event.getProfileId(), e.getClient()));
		    e.print();
		    processResultCode = ProcessResult.ResultCode.COMMIT_AND_RETRY;
	    } catch (Exception e) {
		    meterRegistry.counter("deposit.failed", "cause", "unknown").increment();
		    log.error("Error occurred while processing. Will commit and retry. Exception: {}", e);
		    notificationService.notify(String.format("Unknown Error occurred in task %s and for user profile %s", transferId, event.getProfileId()));
		    processResultCode = ProcessResult.ResultCode.COMMIT_AND_RETRY;
		}
	    return new ISyncTaskProcessor.ProcessResult().setResultCode(processResultCode);
    }

	private UUID getTransferIdFromTask(Task task) { return task.getId(); }
}
