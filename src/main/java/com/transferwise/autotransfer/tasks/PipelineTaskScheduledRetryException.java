package com.transferwise.autotransfer.tasks;

public class PipelineTaskScheduledRetryException extends RuntimeException {
	public PipelineTaskScheduledRetryException() {
	}

	public PipelineTaskScheduledRetryException(String message) {
		super(message);
	}

	public PipelineTaskScheduledRetryException(String message, Throwable cause) {
		super(message, cause);
	}

	public PipelineTaskScheduledRetryException(Throwable cause) {
		super(cause);
	}

	public PipelineTaskScheduledRetryException(String message, Throwable cause, boolean enableSuppression, boolean writableStackTrace) {
		super(message, cause, enableSuppression, writableStackTrace);
	}
}
