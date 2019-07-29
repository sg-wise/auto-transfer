package com.transferwise.autotransfer.infrastructure.service;

import com.transferwise.autotransfer.client.identity.IdentityClient;
import lombok.AllArgsConstructor;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import java.util.Optional;
import java.util.concurrent.Callable;

import static java.util.Optional.empty;
import static java.util.Optional.of;
import static org.apache.commons.lang3.math.NumberUtils.isDigits;

@AllArgsConstructor
@Service
public class AuthenticationService {

	private final IdentityClient identityClient;

	public Long currentUserId() {
		String principal = SecurityContextHolder.getContext().getAuthentication().getPrincipal().toString();
		if (isDigits(principal)) {
			return safeCall(() -> of(Long.valueOf(principal))).orElse(null);
		} else if (isEmail(principal)){
			return safeCall(() -> of(identityClient.getUserIdByEmail(principal))).orElse(null);
		} else {
			return null;
		}
	}

	private <T> Optional<T> safeCall(Callable<Optional<T>> callable) {
		try {
			return callable.call();
		} catch (Exception e) {
			return empty();
		}
	}

	private boolean isEmail(String plainText) {
		return plainText.contains("@");
	}
}
