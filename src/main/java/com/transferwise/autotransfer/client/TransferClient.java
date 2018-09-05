package com.transferwise.autotransfer.client;

import com.transferwise.balance.api.event.DepositEvent;
import com.transferwise.profile.interfaces.Profile;
import lombok.Builder;
import lombok.NonNull;
import lombok.Value;

import java.util.UUID;

public interface TransferClient {
	UUID createTransfer(DepositEvent event);
}
