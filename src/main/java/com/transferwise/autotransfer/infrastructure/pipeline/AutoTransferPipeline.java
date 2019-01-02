package com.transferwise.autotransfer.infrastructure.pipeline;

import com.transferwise.balance.api.event.StepEvent;

import java.util.UUID;

public interface AutoTransferPipeline {
	void process(StepEvent event, UUID transferId);
}
