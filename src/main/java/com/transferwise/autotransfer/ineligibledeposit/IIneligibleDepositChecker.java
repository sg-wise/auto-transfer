package com.transferwise.autotransfer.ineligibledeposit;

import com.transferwise.profile.interfaces.Profile;
import com.transferwise.transfer.api.entity.TransferDto;
import com.wise.balance.interfaces.event.v2.DepositEvent;

public interface IIneligibleDepositChecker {

    boolean handles(Profile profile);

    boolean isIneligibleDeposit(DepositEvent depositEvent);

    boolean isIneligibleDepositTransfer(DepositEvent depositEvent, TransferDto depositTransfer);
}
