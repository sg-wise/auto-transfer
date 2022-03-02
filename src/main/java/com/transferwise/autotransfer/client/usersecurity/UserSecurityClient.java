package com.transferwise.autotransfer.client.usersecurity;

import com.transferwise.security.v1.model.DeactivationReason;
import com.transferwise.security.v1.response.DeactivationValue;

public interface UserSecurityClient {
	DeactivationValue addDeactivation(Long userId, DeactivationReason reason);
}
