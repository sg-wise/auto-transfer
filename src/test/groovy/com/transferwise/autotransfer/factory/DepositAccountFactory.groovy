package com.transferwise.autotransfer.factory

import com.transferwise.deposit.api.vo.AccountSettlementType
import com.transferwise.deposit.api.vo.Balance
import com.transferwise.deposit.api.vo.DepositAccount
import com.transferwise.deposit.api.vo.Group
import com.transferwise.fx.payment.SiteCurrency

import static com.transferwise.autotransfer.client.helper.TestConstantsHelper.TEST_PROFILE_ID
import static com.transferwise.autotransfer.client.helper.TestConstantsHelper.TEST_DEPOSIT_ACCOUNT_BALANCE_ID
import static com.transferwise.autotransfer.client.helper.TestConstantsHelper.TEST_DEPOSIT_ACCOUNT_ID

class DepositAccountFactory {

    static DepositAccount aDepositAccount(String accountNumber) {
        DepositAccount.builder()
                .id(TEST_DEPOSIT_ACCOUNT_ID)
                .profileId(TEST_PROFILE_ID)
                .group(aDepositAccountGroup())
                .settlementType(AccountSettlementType.BALANCE)
                .accountNumber(accountNumber)
                .active(true)
                .build()
    }

    static Group aDepositAccountGroup() {
        new Group(TEST_DEPOSIT_ACCOUNT_ID, List.of(aDepositAccountBalance()))
    }

    static Balance aDepositAccountBalance() {
        new Balance(TEST_DEPOSIT_ACCOUNT_BALANCE_ID, SiteCurrency.EUR)
    }
}