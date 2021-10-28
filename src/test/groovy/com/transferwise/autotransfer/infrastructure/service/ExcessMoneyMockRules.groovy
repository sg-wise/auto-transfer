package com.transferwise.autotransfer.infrastructure.service

import com.transferwise.autotransfer.config.BalancesExcessMoneyConfiguration
import com.transferwise.common.domain.Country
import com.transferwise.common.systemoption.domain.ISystemOptionService

class ExcessMoneyMockRules {
    def static getDefaultTestRuleForSingapore(ISystemOptionService systemOptionService) {
        BalancesExcessMoneyConfiguration.getExcessMoneyLimitRules(systemOptionService).stream()
                .filter({ t -> t.profileCountry == Country.SG }).findFirst().get()
    }

    def static getDefaultTestRuleForMalaysia(ISystemOptionService systemOptionService) {
        BalancesExcessMoneyConfiguration.getExcessMoneyLimitRules(systemOptionService).stream()
                .filter({ t -> t.profileCountry == Country.MY }).findFirst().get()
    }

    def static getDefaultTestRuleForJapan(ISystemOptionService systemOptionService) {
        BalancesExcessMoneyConfiguration.getExcessMoneyLimitRules(systemOptionService).stream()
                .filter({ t -> t.profileCountry == Country.JP }).findFirst().get()
    }
}
