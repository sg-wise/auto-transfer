package com.transferwise.autotransfer.infrastructure.pipeline;

public interface AutoTransferPipeline<T> {

	void process(T event, long processingTriesCount, Long actorId);
}
