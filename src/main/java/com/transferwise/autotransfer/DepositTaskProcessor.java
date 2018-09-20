package com.transferwise.autotransfer;

import com.transferwise.autotransfer.infrastructure.pipeline.AutoTransferPipeline;
import com.transferwise.balance.api.event.DepositEvent;
import com.transferwise.common.mapper.JsonConverter;
import com.transferwise.tasks.domain.Task;
import com.transferwise.tasks.handler.interfaces.ISyncTaskProcessor;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;


@Slf4j
@Component
@RequiredArgsConstructor
public class DepositTaskProcessor implements ISyncTaskProcessor {

	@Autowired
	private JsonConverter jsonConverter;

	@Autowired
	@Qualifier("balance_deposit_pipeline")
	private AutoTransferPipeline pipelineProcessor;

    // TODO: Error Handling and Recovery mechanism using tw task
    @Override
    public ProcessResult process(Task task) {
	    // TODO: Metrics - timer for each call made to other services

	    log.info("*********** Processing deposit Event **************");


	    DepositEvent event = jsonConverter.toObject(task.getData(), DepositEvent.class);

		 pipelineProcessor.process(event);
		 return null;
    }

}
