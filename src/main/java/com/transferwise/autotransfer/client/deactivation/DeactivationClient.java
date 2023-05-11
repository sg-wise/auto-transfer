package com.transferwise.autotransfer.client.deactivation;

import com.transferwise.autotransfer.client.deactivation.model.DeactivationUserState;

public interface DeactivationClient {
    DeactivationUserState getUserState(Long userId);
}
