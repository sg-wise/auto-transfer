package com.transferwise.autotransfer.client.depositAccount;

import com.transferwise.deposit.api.vo.DepositAccount;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@NoArgsConstructor
public class DepositAccountList {
    private List<DepositAccount> accounts;

}
