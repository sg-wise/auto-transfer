package com.transferwise.autotransfer.client.capability;

import com.transferwise.profile.interfaces.Profile;

public interface CapabilityClient {

    boolean isCapabilityPermittedDepositToBalance(Profile profile);

}
