package com.transferwise.autotransfer.service.messaging.domain.actor;

import jakarta.annotation.Nonnull;

public sealed interface Actor {

    final class ServiceActor implements Actor {

        private static final ServiceActor INSTANCE = new ServiceActor();

        public static ServiceActor create() {
            return INSTANCE;
        }
    }

    record BackofficeActor(
        @Nonnull String backofficeId
    ) implements Actor {
    }
}
