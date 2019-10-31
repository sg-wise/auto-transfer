package com.transferwise.autotransfer.client.profile

import com.transferwise.autotransfer.factory.AddressFactory
import com.transferwise.profile.interfaces.Profile
import com.transferwise.profile.interfaces.ProfileType

import java.time.LocalDateTime

import static com.transferwise.autotransfer.client.helper.TestConstantsHelper.TEST_PROFILE_ID

class FakeProfileClient implements ProfileClient {

	@Override
	Profile getProfileById(Long profileId) {
		return new Profile(TEST_PROFILE_ID, 1L, ProfileType.PERSONAL, AddressFactory.anInAddress(),
				"jane.doe@example.com", LocalDateTime.now(), LocalDateTime.now(), false
		)
	}
}
