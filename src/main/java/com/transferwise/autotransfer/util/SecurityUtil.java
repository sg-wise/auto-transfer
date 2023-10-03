package com.transferwise.autotransfer.util;

import com.wise.common.security.RequestContext;
import com.wise.common.security.oauth.backoffice.AuthenticatedBackofficeToken;
import lombok.experimental.UtilityClass;

@UtilityClass
public class SecurityUtil {
    public static Long getActorId(RequestContext context) {
        try {
            if (context.getCredentials() instanceof AuthenticatedBackofficeToken) {
                var token = context.getExpectedValue(AuthenticatedBackofficeToken.class);
                return token.getFxId().map(Long::valueOf).orElse(null);
            }
            return null;
        } catch (Exception e) {
            return null;
        }
    }
}
