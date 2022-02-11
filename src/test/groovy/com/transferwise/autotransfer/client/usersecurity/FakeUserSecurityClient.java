package com.transferwise.autotransfer.client.usersecurity;

import com.transferwise.security.v1.model.DeactivationReason;
import com.transferwise.security.v1.response.DeactivationValue;

public class FakeUserSecurityClient implements UserSecurityClient {
	public DeactivationValue addDeactivation(Long userId, DeactivationReason reason) {
		return DeactivationValue.builder().active(true).build();
	}
}
