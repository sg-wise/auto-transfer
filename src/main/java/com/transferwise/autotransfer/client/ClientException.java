package com.transferwise.autotransfer.client;

import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.lang.Nullable;
import org.springframework.web.reactive.function.client.WebClientResponseException;

@Slf4j
public class ClientException extends RuntimeException {

	protected String clientName = "EXTERNAL_CLIENT";
	protected Throwable originatorException;
	@Nullable
	protected String info;

	public ClientException(Throwable t) {
		super(t);
	}

	public ClientException(String message) {
		super(message);
	}

	public void print() {
		log.error("Error while calling client: {} \n With Exception: {} e:{}", clientName, originatorException.getMessage(), originatorException);
	}

	public String getClient() {
		return this.clientName;
	}

	@Override
	public String getLocalizedMessage() {
		return originatorException.getLocalizedMessage();
	}

    public final boolean isTransient() {
        if (!(originatorException instanceof WebClientResponseException ex)) {
            return false;
        }

        return ex.getStatusCode().is5xxServerError() || ex.getStatusCode().isSameCodeAs(HttpStatus.TOO_MANY_REQUESTS);
    }

    /**
     * Whether the client refused the request with a 4xx other than 429, so a retry gets the same answer.
     */
    public final boolean isRejected() {
        return originatorException instanceof WebClientResponseException ex
            && ex.getStatusCode().is4xxClientError()
            && !isTransient();
    }
}
