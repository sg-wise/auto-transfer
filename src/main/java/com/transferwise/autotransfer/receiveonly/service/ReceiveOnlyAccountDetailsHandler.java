package com.transferwise.autotransfer.receiveonly.service;

import com.transferwise.account.interfaces.v2.Account;
import com.transferwise.account.interfaces.v2.LegalEntityType;
import com.transferwise.account.interfaces.v2.Name;
import com.transferwise.account.interfaces.v2.parameters.create.CreateAccountRequestConfiguration;
import com.transferwise.autotransfer.model.CreateReceiveOnlyAccountRequest;
import javax.annotation.Nullable;
import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.profile.interfaces.Profile;
import com.transferwise.profile.interfaces.ProfileType;

public abstract class ReceiveOnlyAccountDetailsHandler {

    public abstract boolean canHandle(SiteCurrency currency, String accountDetailsType);

    public abstract void validateAccountDetails(CreateReceiveOnlyAccountRequest createReceiveOnlyAccountRequest, Profile profile);

    public Account generateAccountDetails(CreateReceiveOnlyAccountRequest createReceiveOnlyAccountRequest, Profile profile) {
        Account account = new Account();
        account.setCurrency(createReceiveOnlyAccountRequest.getCurrency());
        account.setLegalEntityType(profile.getType() == ProfileType.BUSINESS ? LegalEntityType.INSTITUTION : LegalEntityType.PERSON);
        account.setOwnedByCustomer(true);
        account.setProfileId(profile.getId());
        account.setCreatorId(profile.getUserId());
        account.setIsInternal(true);
        account.setType(createReceiveOnlyAccountRequest.getAccountDetailsType());
        account.setDetails(createReceiveOnlyAccountRequest.getDetails());
        account.setTwAccount(true);
        account.setName(new Name(createReceiveOnlyAccountRequest.getName(), null, null, null, null, null));
        return account;
    }

    @Nullable
    public CreateAccountRequestConfiguration getCreateAccountRequestConfiguration() {
        return null;
    }

    public abstract void postCreateAccount(Long profileId);

    public abstract void postDeactivateAccount(Long profileId);
}
