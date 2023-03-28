package com.transferwise.autotransfer.util;

import com.transferwise.autotransfer.model.TotalCashBalanceProfile;

import java.util.Comparator;

public class TotalCashBalanceProfileComparator implements Comparator<TotalCashBalanceProfile> {

    /**
     * Compares in the priority of:
     * 1. Has an excess money account
     * 2. Is not a partner account
     * 3. Higher total balance amount
     */
    @Override
    public int compare(TotalCashBalanceProfile o1, TotalCashBalanceProfile o2) {
        if ((hasExcessMoneyAccount(o1) && hasExcessMoneyAccount(o2)) ||
            (!hasExcessMoneyAccount(o1) && !hasExcessMoneyAccount(o2))) {
                if (o1.isPartner() == o2.isPartner()) {
                    return o2.getBalance().getValue().compareTo(o1.getBalance().getValue());
                } else {
                    return Boolean.compare(o1.isPartner(), o2.isPartner());
                }
        } else if (hasExcessMoneyAccount(o1) && !hasExcessMoneyAccount(o2)) {
            return -1;
        } else {
            return 1;
        }
    }

    public boolean hasExcessMoneyAccount(TotalCashBalanceProfile o) {
        return o.getExcessMoneyAccountModel() != null;
    }
}
