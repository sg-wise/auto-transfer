package com.transferwise.autotransfer.util;

import com.transferwise.autotransfer.service.messaging.domain.actor.Actor;
import com.wise.common.security.RequestContext;
import com.wise.common.security.oauth.backoffice.AuthenticatedBackofficeToken;
import lombok.experimental.UtilityClass;

@UtilityClass
public class SecurityUtil {
    public static Actor getActor(RequestContext context) throws RequestContext.MissingContextException {
        if (context.getCredentials() instanceof AuthenticatedBackofficeToken) {
            AuthenticatedBackofficeToken token = context.getExpectedValue(AuthenticatedBackofficeToken.class);
            Long fxId = token.getFxId().map(Long::valueOf).orElseThrow(() -> new IllegalArgumentException("Fx ID is missing in the backoffice token."));
            String boId = token.getBoId();
            if (boId == null || boId.isEmpty()) {
                throw new IllegalStateException("Backoffice UUID is missing in the backoffice token.");
            }
            return new Actor(Actor.ActorType.BACKOFFICE_UUID, boId, fxId);
        }
        return Actor.createAutoTransferServiceActor(); // Default service actor
    }
}
