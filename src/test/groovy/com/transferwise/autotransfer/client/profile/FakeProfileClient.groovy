package com.transferwise.autotransfer.client.profile

import com.transferwise.autotransfer.factory.AddressFactory
import com.transferwise.profile.interfaces.AssociatedUser
import com.transferwise.profile.interfaces.PersonalProfile
import com.transferwise.profile.interfaces.Profile
import com.transferwise.profile.interfaces.ProfileType

import java.time.LocalDateTime

import static com.transferwise.autotransfer.client.helper.TestConstantsHelper.TEST_PROFILE_ID

class FakeProfileClient implements ProfileClient {

	@Override
	Profile getProfileById(Long profileId) {
		return PersonalProfile.builder()
				.id(TEST_PROFILE_ID)
				.userId(1L)
				.address(AddressFactory.anInAddress())
				.email("jane.doe@example.com")
				.firstName("Jane")
				.lastName("Doe")
				.build();
	}

	@Override
	List<Profile> getUserProfiles(Long userId) {
		return List.of()
	}

	@Override
	List<Profile> getDuplicatesForProfile(Long profileId) {
		return List.of(
				PersonalProfile.builder()
						.id(TEST_PROFILE_ID)
						.userId(1L)
						.address(AddressFactory.anInAddress())
						.email("jane.doe@example.com")
						.firstName("Jane")
						.lastName("Doe")
						.build(),
				PersonalProfile.builder()
						.id(TEST_PROFILE_ID)
						.userId(3L)
						.address(AddressFactory.anInAddress())
						.email("jane.doe@example.com")
						.firstName("Jane")
						.lastName("Doe")
						.build()
		)
	}

    @Override
    List<AssociatedUser> getAssociatedUsers(Long profileId) {
        return List.of(
            AssociatedUser.builder()
                .id(2L)
                .email("jane.doe@example.com")
                .dateCreated(LocalDateTime.now())
                .build()
        )
    }
}
