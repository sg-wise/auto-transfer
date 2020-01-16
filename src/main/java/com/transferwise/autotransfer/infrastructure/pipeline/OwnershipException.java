package com.transferwise.autotransfer.infrastructure.pipeline;

import com.transferwise.ninjas.interfaces.Recipient;
import com.transferwise.profile.interfaces.Profile;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@AllArgsConstructor
public class OwnershipException extends RuntimeException {
	Long recipientId;
	Profile profile;

	public void print() {
		log.error("The recipient account with id:{} is not owned by user:{} and profile:{}", recipientId,
				profile.getUserId(), profile.getId());
	}
}
