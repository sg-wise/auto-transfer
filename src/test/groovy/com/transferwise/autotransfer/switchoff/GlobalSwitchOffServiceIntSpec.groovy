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
            def autoTransferSwitchOffContext = new AutoTransferSwitchOffContext(sourceCurrency, bankAccountId, profileId)

        then:
            autoTransferGlobalSwitchOffService.isOff((AutoTransferSwitchOffContext) autoTransferSwitchOffContext) == isOffSwitchEnabled

        where:
            sourceCurrency    | bankAccountId | profileId  || isOffSwitchEnabled
            SiteCurrency.SGD  | 123L          | null       || true
            SiteCurrency.SGD  | 123L          | 1000L      || true
            SiteCurrency.SGD  | 123L          | 1001L      || true
            SiteCurrency.SGD  | 123L          | 1003L      || true
            SiteCurrency.SGD  | 456L          | null       || true
            SiteCurrency.USD  | 123L          | null       || true
            SiteCurrency.USD  | 123L          | 1000L      || true
            SiteCurrency.USD  | 456L          | null       || true
            SiteCurrency.USD  | 456L          | 1001L      || true
            SiteCurrency.USD  | 456L          | 1003L      || true
            SiteCurrency.GBP  | 123L          | null       || false
            SiteCurrency.GBP  | 123L          | 1000L      || true
            SiteCurrency.GBP  | 123L          | 1003L      || false
            SiteCurrency.SGD  | 999L          | null       || false
            null              | 999L          | null       || false
            null              | 999L          | 1000L      || true
            null              | 999L          | 1003L      || false
            SiteCurrency.SGD  | null          | null       || false
            SiteCurrency.SGD  | null          | 1001L      || true
            SiteCurrency.SGD  | null          | 1003L      || false
            null              | null          | null       || false
            null              | null          | 1001L      || true
            null              | null          | 1003L      || false
    }
}
