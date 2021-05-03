package com.transferwise.autotransfer.tasks;

public class PipelineTaskScheduledRetryException extends RuntimeException {
	public PipelineTaskScheduledRetryException(String message) {
		super(message);
	}
}
