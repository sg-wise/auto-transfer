package com.transferwise.autotransfer.client.selfservice;

import jakarta.annotation.Nullable;

public interface SelfServiceClient {

	void openSelfServiceCase(Long transferId, Type selfServiceType, @Nullable Object payload);

	enum Type {
		NAME_MISMATCH,
		MISSING_PAYMENT_REQUEST
	}
}
