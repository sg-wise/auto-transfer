package com.transferwise.autotransfer.client.transfer;

import com.transferwise.transfer.api.entity.TransferDto;

import java.util.Optional;

public interface TransferClient {
	void cancelTransfer(Long transferId);
	Optional<TransferDto> findById(Long id);
}
