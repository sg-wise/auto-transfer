package com.transferwise.autotransfer.client.bss;

import java.util.Optional;

public interface BssClient {

    Optional<String> getReference(Long bankTransactionId);
}
