package com.transferwise.autotransfer.switchoff

import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.switchoff.service.SwitchOffService
import org.springframework.beans.factory.annotation.Autowired
import spock.lang.Unroll

class GlobalSwitchOffServiceIntSpec extends BaseIntegrationSpec  {

    @Autowired
    SwitchOffService switchOffService

    @Autowired
    GlobalSwitchOffService autoTransferGlobalSwitchOffService

    @Unroll
    def "Test global switch off"() {
        when:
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
