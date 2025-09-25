package com.transferwise.autotransfer.service.messaging.domain.actor;

import jakarta.annotation.Nonnull;

import java.util.Optional;

public sealed interface Actor {

    @Deprecated(forRemoval = true)
    Optional<Long> getFxId();

    final class ServiceActor implements Actor {

        private static final ServiceActor INSTANCE = new ServiceActor();

        public static ServiceActor create() {
            return INSTANCE;
        }

        @Override
        public Optional<Long> getFxId() {
            return Optional.empty();
        }
    }

    record BackofficeActor(
        @Nonnull String backofficeId,
        @Nonnull Long fxId
    ) implements Actor {

        @Override
        public Optional<Long> getFxId() {
            return Optional.of(fxId);
        }
    }
}
