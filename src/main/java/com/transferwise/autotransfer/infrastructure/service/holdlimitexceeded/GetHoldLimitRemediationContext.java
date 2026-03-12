package com.transferwise.autotransfer.infrastructure.service.holdlimitexceeded;

import com.transferwise.autotransfer.client.balance.BalanceClient;
import com.transferwise.autotransfer.infrastructure.service.common.ProfileService;
import com.transferwise.autotransfer.infrastructure.service.excessmoney.GetExcessMoneyRefundRule;
import com.transferwise.autotransfer.model.holdlimitexceeded.HoldLimitRemediationContextResponse;
import com.transferwise.autotransfer.persistence.model.holdlimitexceeded.HoldLimitBreach;
import com.wise.balance.interfaces.vo.MoneyValue;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

@Service
public class GetHoldLimitRemediationContext {
    private final BalanceClient balanceClient;
    private final GetExcessMoneyRefundRule getExcessMoneyRefundRule;
    private final ProfileService profileService;

    public GetHoldLimitRemediationContext(@Qualifier("cached") BalanceClient balanceClient, GetExcessMoneyRefundRule getExcessMoneyRefundRule, ProfileService profileService) {
        this.balanceClient = balanceClient;
        this.getExcessMoneyRefundRule = getExcessMoneyRefundRule;
        this.profileService = profileService;
    }

    public HoldLimitRemediationContextResponse get(HoldLimitBreach task, Long profileId) {
        var profile = profileService.getProfileById(profileId);
        var balanceReservation = balanceClient.getBalanceReservation(task.getBalanceReservationId());
        var limit = getExcessMoneyRefundRule.getApplicableRule(profile).map(rule -> new MoneyValue(rule.getLimitAmount(profile), rule.getLimitCurrency())).orElse(null);

        return HoldLimitRemediationContextResponse.from(
            task,
            balanceReservation.getAmount(),
            limit
        );
    }
}
