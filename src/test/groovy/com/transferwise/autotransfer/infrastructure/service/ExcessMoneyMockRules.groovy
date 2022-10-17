package com.transferwise.autotransfer.infrastructure.service

import com.transferwise.autotransfer.config.BalancesExcessMoneyConfiguration
import com.transferwise.common.domain.Country
import com.transferwise.fx.payment.SiteCurrency

class ExcessMoneyMockRules {
    def static getDefaultTestRuleForSingapore() {
        BalancesExcessMoneyConfiguration.getExcessMoneyLimitRules().stream()
                .filter({ t -> t.profileCountry == Country.SG }).findFirst().get()
    }

    def static getDefaultTestRuleForMalaysia() {
        BalancesExcessMoneyConfiguration.getExcessMoneyLimitRules().stream()
                .filter({ t -> t.profileCountry == Country.MY }).findFirst().get()
    }

    def static getDefaultTestRuleForJapan() {
        BalancesExcessMoneyConfiguration.getExcessMoneyLimitRules().stream()
                .filter({ t -> t.profileCountry == Country.JP }).findFirst().get()
    }

    def static getDefaultTestRuleGivenCurrency(SiteCurrency siteCurrency) {
        BalancesExcessMoneyConfiguration.getExcessMoneyLimitRules().stream()
                .filter({ t -> t.limitCurrency == siteCurrency }).findFirst().get()
    }

}
