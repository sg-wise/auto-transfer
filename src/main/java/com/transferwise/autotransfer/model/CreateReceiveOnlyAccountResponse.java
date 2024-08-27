package com.transferwise.autotransfer.model;

import com.transferwise.autotransfer.persistence.model.ProfileReceiveOnlyAccount;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class CreateReceiveOnlyAccountResponse {
    private ProfileReceiveOnlyAccount account;
    private CreateReceiveOnlyAccountError error;
}
