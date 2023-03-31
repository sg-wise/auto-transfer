package com.transferwise.autotransfer.switchoff

import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.autotransfer.switchoff.condition.bankaccount.BankAccountMatchesConditionParameters
import com.transferwise.autotransfer.switchoff.condition.currency.SourceCurrencyMatchesConditionParameters
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.switchoff.condition.ConditionData
import com.transferwise.switchoff.domain.CreateSwitchOffRequest
import com.transferwise.switchoff.service.SwitchOffService
import org.springframework.beans.factory.annotation.Autowired
import spock.lang.Unroll

class GlobalSwitchOffServiceIntSpec extends BaseIntegrationSpec  {

    @Autowired
    SwitchOffService switchOffService;

    @Autowired
    GlobalSwitchOffService autoTransferGlobalSwitchOffService

    @Unroll
    def "Test global switch off"() {
        when:
            def sourceCurrencyMatches = ConditionData.builder()
                    .type("SOURCE_CURRENCY_MATCHES")
                    .parameters(new SourceCurrencyMatchesConditionParameters(Set.of("SGD", "USD")))
                    .build()

            def bankAccountIdMatches = ConditionData.builder()
                    .type("BANK_ACCOUNT_ID_MATCHES")
                    .parameters(new BankAccountMatchesConditionParameters(Set.of(123L, 456L)))
                    .build()

            def createSwitchOffRequest = CreateSwitchOffRequest.builder()
                    .comment("Test switch")
                    .conditions(List.of(sourceCurrencyMatches, bankAccountIdMatches))
                    .build()

            switchOffService.create(createSwitchOffRequest, "PrincipalName")

            def autoTransferSwitchOffContext = new AutoTransferSwitchOffContext(sourceCurrency, bankAccountId)

        then:
            autoTransferGlobalSwitchOffService.isOff((AutoTransferSwitchOffContext) autoTransferSwitchOffContext) == isOffSwitchEnabled

        where:
            sourceCurrency    | bankAccountId || isOffSwitchEnabled
            SiteCurrency.SGD  | 123L          || true
            SiteCurrency.SGD  | 456L          || true
            SiteCurrency.USD  | 123L          || true
            SiteCurrency.USD  | 456L          || true
            SiteCurrency.GBP  | 123L          || false
            SiteCurrency.SGD  | 999L          || false
            null              | 999L          || false
            SiteCurrency.SGD  | null          || false
    }
}
