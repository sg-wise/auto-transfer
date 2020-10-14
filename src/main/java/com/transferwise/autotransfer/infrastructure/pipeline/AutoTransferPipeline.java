package com.transferwise.autotransfer.infrastructure.pipeline;

import com.transferwise.balance.api.event.StepEvent;


import java.util.UUID;

public interface AutoTransferPipeline<T> {

	void process(T event, UUID transferId, Long processingTriesCount);

}
