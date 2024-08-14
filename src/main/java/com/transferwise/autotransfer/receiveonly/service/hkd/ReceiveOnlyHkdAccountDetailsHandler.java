package com.transferwise.autotransfer.receiveonly.service.hkd;

import com.transferwise.account.interfaces.v2.AccountDetailsType;
import com.transferwise.autotransfer.model.CreateReceiveOnlyAccountRequest;
import com.transferwise.autotransfer.receiveonly.service.ReceiveOnlyAccountDetailsHandler;
import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.profile.interfaces.Profile;
import org.springframework.stereotype.Component;

@Component
public class ReceiveOnlyHkdAccountDetailsHandler extends ReceiveOnlyAccountDetailsHandler {

    // TODO: add another class for supporting FPS ID too
    private static final AccountDetailsType SUPPORTED_ACCOUNT_TYPE = AccountDetailsType.HongKongLocal;

    @Override
    public boolean canHandle(SiteCurrency currency, String accountDetailsType) {
        return currency == SiteCurrency.HKD && accountDetailsType.equals(SUPPORTED_ACCOUNT_TYPE.name());
    }

    @Override
    public void validateAccountDetails(CreateReceiveOnlyAccountRequest createReceiveOnlyAccountRequest, Profile profile) {
        if (createReceiveOnlyAccountRequest.getDetails().get("accountNumber") == null) {
            throw new IllegalArgumentException("Account number is required for HongKongLocal");
        }

        if(createReceiveOnlyAccountRequest.getDetails().get("bankCode") == null) {
            throw new IllegalArgumentException("Bank code is required for HongKongLocal");
        }

        if (!profile.getFullName().equalsIgnoreCase(createReceiveOnlyAccountRequest.getName())) {
            throw new IllegalArgumentException("Name does not match profile name");
        }
    }
}
