package com.transferwise.autotransfer.infrastructure.pipeline;

import com.transferwise.autotransfer.infrastructure.pipeline.step.PipelineStep;
import com.transferwise.balance.api.event.StepEvent;

import java.util.List;

public interface AutoTransferPipeline {
	public List<PipelineStep> getProcessorList();

	public void process(StepEvent event);
}
