package com.transferwise.autotransfer.service.messaging.domain.actor;

import com.fasterxml.jackson.annotation.JsonEnumDefaultValue;
import jakarta.annotation.Nonnull;

import java.util.Set;

public record Actor (
    @Nonnull ActorType actorType,
    @Nonnull String actorName,
    @Nonnull Long fxId
){
    public static final Set<Long> SERVICE_FX_IDS = Set.of(236988L, 61227L);
    public static final String AUTO_TRANSFER_SERVICE_NAME = "AUTO_TRANSFER";

    public Long getFxId() {
        return fxId;
    }

    public String getActorName() {
        return actorName;
    }

    public boolean isManualReview() {
        return actorType == ActorType.BACKOFFICE_UUID;
    }

    public Actor {
        if (actorType == ActorType.SERVICE && !SERVICE_FX_IDS.contains(fxId)) {
            throw new IllegalArgumentException("FX id for service actor must be one of " + SERVICE_FX_IDS);
        }
        if (actorType == ActorType.SERVICE && !actorName.equals(AUTO_TRANSFER_SERVICE_NAME)) {
            throw new IllegalArgumentException("Service actor must have the name " + AUTO_TRANSFER_SERVICE_NAME);
        }
        if (actorType == ActorType.BACKOFFICE_UUID && SERVICE_FX_IDS.contains(fxId)) {
            throw new IllegalArgumentException("Backoffice user must not have fx id same as service.");
        }
    }

    public enum ActorType {
        @JsonEnumDefaultValue UNKNOWN,
        BACKOFFICE_UUID,
        SERVICE
    }

    public static Actor createAutoTransferServiceActor() {
        return new Actor(ActorType.SERVICE, AUTO_TRANSFER_SERVICE_NAME, 61227L);
    }
}
