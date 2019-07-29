package com.transferwise.autotransfer.client.identity;

public class FakeIdentityClient implements IdentityClient {
	@Override public Long getUserIdByEmail(String email) {
		return -1L;
	}
}
