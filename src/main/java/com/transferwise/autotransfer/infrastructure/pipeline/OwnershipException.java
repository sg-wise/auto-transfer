package com.transferwise.autotransfer.infrastructure.pipeline;

import com.transferwise.ninjas.interfaces.Recipient;
import com.transferwise.profile.interfaces.Profile;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@AllArgsConstructor
public class OwnershipException extends RuntimeException {
	Recipient recipient;
	Profile profile;

	public void print() {
		log.error("The recipient account with id:{} is not owned by user:{} and profile:{}", recipient.getId(),
				profile.getUserId(), profile.getId());
	}
}
