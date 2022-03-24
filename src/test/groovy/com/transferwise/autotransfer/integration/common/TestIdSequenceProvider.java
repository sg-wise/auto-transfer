package com.transferwise.autotransfer.integration.common;

import java.util.concurrent.atomic.AtomicLong;

/**
 * Use this to generate unique ids (transfer-id / profile-id etc..) to make sure different integration tests do not
 * conflict with each other.
 */
public class TestIdSequenceProvider {

    private static final AtomicLong idSequence = new AtomicLong(1);

    public static Long getNextId() {
        return idSequence.getAndIncrement();
    }
}
