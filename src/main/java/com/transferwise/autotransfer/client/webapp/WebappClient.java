package com.transferwise.autotransfer.client.webapp;

import org.springframework.stereotype.Service;

public interface WebappClient {
	Long getDefaultRecipientForUser(Long profileId);
}
