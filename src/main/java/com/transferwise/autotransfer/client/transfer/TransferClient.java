package com.transferwise.autotransfer.client.transfer;

import com.transferwise.transfer.api.TransferStateChangeEvent;
import com.transferwise.transfer.api.entity.TransferDto;

import java.util.Optional;

public interface TransferClient {
	TransferStateChangeEvent cancelTransfer(Long transferId);
	Optional<TransferDto> findById(Long id);
}
