package com.transferwise.autotransfer.client.webapp;

import org.springframework.stereotype.Service;

public interface WebappClient {
	Long getDefaultRecipientForProfile(Long profileId);
}
