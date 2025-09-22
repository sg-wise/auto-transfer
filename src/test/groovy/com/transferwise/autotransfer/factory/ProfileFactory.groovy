package com.transferwise.autotransfer.factory

import com.transferwise.common.domain.Country
import com.transferwise.profile.interfaces.Address
import com.transferwise.profile.interfaces.BusinessProfile
import com.transferwise.profile.interfaces.PersonalProfile
import com.transferwise.profile.interfaces.Profile
import com.transferwise.profile.interfaces.ProfileType

import java.time.LocalDateTime

class ProfileFactory {

	static aProfileWithProperties(def props = [:]) {
		return new PersonalProfile.PersonalProfileBuilder()
				.id(props.id ?: 1L)
				.firstName(props.firstName ?: "Jane")
				.lastName(props.lastName ?: "Doe")
				.address(props.country ? AddressFactory.anAddress(props.country) : AddressFactory.anAddress(Country.SG))
				.userId(props.userId ?: 10L)
				.email(props.email ?: null)
				.createdAt(props.createdAt ?: LocalDateTime.now())
				.updatedAt(props.updatedAt ?: LocalDateTime.now())
				.creatorClientId(props.creatorClientId ?: null)
				.build()
	}

	static Profile aProfile(Long id = 1,
	                        ProfileType profileType = ProfileType.PERSONAL,
	                        Address address = AddressFactory.anAddress(),
	                        Long userId = 1,
	                        String email = null,
	                        LocalDateTime createdAt = LocalDateTime.now(),
	                        LocalDateTime updatedAt = LocalDateTime.now(),
	                        boolean refreshCycleRequired = false
	) {
		return new PersonalProfile(id, userId, profileType, address, email, createdAt, updatedAt, refreshCycleRequired)
	}

	static Profile anInProfile(Long id = 1,
	                           ProfileType profileType = ProfileType.PERSONAL,
	                           Long userId = 1,
	                           String email = null,
	                           LocalDateTime createdAt = LocalDateTime.now(),
	                           LocalDateTime updatedAt = LocalDateTime.now(),
	                           boolean refreshCycleRequired = false
	) {
		return new PersonalProfile(id, userId, profileType, AddressFactory.anInAddress(), email, createdAt, updatedAt, refreshCycleRequired)
	}

	static Profile aPartnerProfile(Long id,
                                   Long userId
	) {
		return new BusinessProfile.BusinessProfileBuilder()
				.id(id)
				.userId(userId)
				.address(AddressFactory.aSingaporeanAddress())
				.email("partner@wiseplatform.com")
				.registrationNumber("123456789")
				.createdAt(LocalDateTime.now())
				.updatedAt(LocalDateTime.now().plusMinutes(1))
				.build()
	}
}
