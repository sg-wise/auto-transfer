package com.transferwise.autotransfer.client.identity;

import java.util.Optional;

public class FakeIdentityClient implements IdentityClient {
	@Override public Long getUserIdByEmail(String email) {
		return -1L;
	}

	@Override
	public Optional<UserDto> getUserByEmail(String email) {
		return Optional.empty();
	}
}
