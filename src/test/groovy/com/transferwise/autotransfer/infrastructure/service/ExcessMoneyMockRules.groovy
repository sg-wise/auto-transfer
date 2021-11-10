package com.transferwise.autotransfer.infrastructure.service

import com.transferwise.autotransfer.config.BalancesExcessMoneyConfiguration
import com.transferwise.common.domain.Country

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
}
