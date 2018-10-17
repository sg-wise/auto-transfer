package com.transferwise.autotransfer.client.profile

import com.transferwise.autotransfer.factory.AddressFactory
import com.transferwise.profile.interfaces.Profile
import com.transferwise.profile.interfaces.ProfileType

class FakeProfileClient implements ProfileClient {

	@Override
	Profile getProfileById(Long profileId) {
		return Profile.builder()
				.address(AddressFactory.anInAddress())
				.id(1000L)
				.email("fake@example.com")
				.firstName("Jane")
				.lastName("Doe")
				.type(ProfileType.PERSONAL)
				.userId(1L)
				.build();
	}
}
