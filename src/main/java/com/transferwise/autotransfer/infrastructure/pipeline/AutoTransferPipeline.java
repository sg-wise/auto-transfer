package com.transferwise.autotransfer.infrastructure.pipeline;

import com.transferwise.balance.api.event.StepEvent;

public interface AutoTransferPipeline {
	void process(StepEvent event);
}
