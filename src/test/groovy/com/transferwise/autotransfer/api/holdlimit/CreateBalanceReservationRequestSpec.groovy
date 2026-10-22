package com.transferwise.autotransfer.api.holdlimit

import com.transferwise.fx.payment.SiteCurrency
import jakarta.validation.Validation
import spock.lang.Specification

class CreateBalanceReservationRequestSpec extends Specification {

    def "validates balance source identifiers for balanceId #balanceId and allowedBalanceIds #allowedBalanceIds"() {
        given:
            def request = new CreateBalanceReservationRequest(balanceId, null, allowedBalanceIds, SiteCurrency.SGD, BigDecimal.TEN, "reservation-1")
            def validatorFactory = Validation.buildDefaultValidatorFactory()

        expect:
            validatorFactory.validator.validate(request).isEmpty() == valid

        cleanup:
            validatorFactory.close()

        where:
            balanceId | allowedBalanceIds | valid
            111L      | null              | true
            null      | [333L, 444L]      | true
            111L      | [333L, 444L]      | true
            111L      | []                | true
            null      | null              | false
            null      | []                | false
    }
}
