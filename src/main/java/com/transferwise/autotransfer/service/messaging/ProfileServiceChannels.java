package com.transferwise.autotransfer.service.messaging;

import org.springframework.cloud.stream.annotation.Input;
import org.springframework.messaging.SubscribableChannel;

public interface ProfileServiceChannels {

	String ADDRESS_CHANGE_EVENT = "ProfileAddressChangeEvent";

	@Input(ProfileServiceChannels.ADDRESS_CHANGE_EVENT)
	SubscribableChannel profileAddressChange();
}
