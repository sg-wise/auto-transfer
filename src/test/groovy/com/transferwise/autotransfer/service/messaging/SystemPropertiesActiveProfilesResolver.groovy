package com.transferwise.autotransfer.service.messaging

import lombok.NonNull
import org.springframework.test.context.ActiveProfilesResolver

abstract class SystemPropertiesActiveProfilesResolver implements ActiveProfilesResolver {
	private List<String> activeProfilesByDefault

	SystemPropertiesActiveProfilesResolver(@NonNull List<String> activeProfilesByDefault) {
		this.activeProfilesByDefault = activeProfilesByDefault
	}

	@Override
	String[] resolve(Class<?> testClass) {
		List<String> activeProfiles = []
		activeProfiles.addAll(activeProfilesByDefault)
		String activeProfilesProperty = System.getProperty("spring.profiles.active")
		if (activeProfilesProperty && !activeProfilesProperty.isEmpty()) {
			activeProfiles.addAll(activeProfilesProperty.split(","))
		}
		return activeProfiles
	}
}

