package com.transferwise.autotransfer.infrastructure.pipeline;

import com.transferwise.autotransfer.service.messaging.domain.actor.Actor;

public interface AutoTransferPipeline<T> {

	void process(T event, long processingTriesCount, Actor actor);
}
