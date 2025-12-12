package com.transferwise.autotransfer.ineligibledeposit;

import com.transferwise.common.domain.Country;
import com.transferwise.profile.interfaces.Profile;
import com.transferwise.profile.interfaces.ProfileType;
import com.transferwise.transfer.api.entity.TransferDto;
import com.wise.balance.interfaces.event.v2.DepositEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class IndiaPersonalIneligibleDepositChecker implements IIneligibleDepositChecker {

    public boolean handles(Profile profile) {
        return Country.IN.countryISO3code().equals(profile.getAddress().getCountryIso3Code()) && ProfileType.PERSONAL.equals(profile.getType());
    }

    public boolean isIneligibleDeposit(DepositEvent depositEvent) {
        return true; // checking for ineligibility done in processor itself
    }

    public boolean isIneligibleDepositTransfer(DepositEvent depositEvent, TransferDto depositTransfer) {
        // Topups to MCA by non-owning profile is not allowed
        Long senderProfileId = depositTransfer.getProfileId();
        Long recipientProfileId = depositEvent.getProfileId();
        return !senderProfileId.equals(recipientProfileId);
    }
}
