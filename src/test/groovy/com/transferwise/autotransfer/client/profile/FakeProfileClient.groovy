package com.transferwise.autotransfer.client.profile

import com.transferwise.autotransfer.factory.AddressFactory
import com.transferwise.profile.interfaces.Profile
import com.transferwise.profile.interfaces.ProfileType

import java.time.LocalDateTime

class FakeProfileClient implements ProfileClient {

	@Override
	Profile getProfileById(Long profileId) {
		return new Profile(1000L, 1L, ProfileType.PERSONAL, AddressFactory.anInAddress(),
				"jane.doe@example.com", LocalDateTime.now(), LocalDateTime.now(), false
		)
	}
}
