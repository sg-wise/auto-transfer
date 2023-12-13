package com.transferwise.autotransfer.util

import spock.lang.Specification
import spock.lang.Unroll

class RoundNumberFormatterTest extends Specification {

    @Unroll
    def "should behave as expected"() {
        given:
            def roundNumberFormatter = new RoundNumberFormatter()
        expect:
            roundNumberFormatter.format(input) == expectedOutput
        where:
            input                      || expectedOutput
            BigDecimal.ONE             || "1"
            BigDecimal.valueOf(1.234)  || "2"
            BigDecimal.valueOf(-1)     || "-1"
            BigDecimal.valueOf(-1.234) || "-2"
    }
}
