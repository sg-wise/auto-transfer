package com.transferwise.autotransfer.factory

import com.transferwise.profile.interfaces.Address
import com.transferwise.profile.interfaces.PersonalProfile
import com.transferwise.profile.interfaces.Profile
import com.transferwise.profile.interfaces.ProfileType

import java.time.LocalDateTime

class ProfileFactory {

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
}
