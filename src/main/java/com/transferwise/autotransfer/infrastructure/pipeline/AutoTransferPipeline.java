package com.transferwise.autotransfer.infrastructure.pipeline;

import java.util.UUID;

public interface AutoTransferPipeline<T> {

	void process(T event, UUID transferId, long processingTriesCount, Long actorId);

}
