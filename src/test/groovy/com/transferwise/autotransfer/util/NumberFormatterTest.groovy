package com.transferwise.autotransfer.util

import spock.lang.Specification
import spock.lang.Unroll

class NumberFormatterTest extends Specification {

    @Unroll
    def "twoDecimalPoint should behave as expected"() {
        given:
            def roundNumberFormatter = new NumberFormatter()
        expect:
            roundNumberFormatter.twoDecimalPoint(input) == expectedOutput
        where:
            input                        || expectedOutput
            BigDecimal.ONE               || "1"
            BigDecimal.valueOf(1.234)    || "1.24"
            BigDecimal.valueOf(-1)       || "-1"
            BigDecimal.valueOf(-1.234)   || "-1.24"
            BigDecimal.valueOf(1000.234) || "1,000.24"
    }

    @Unroll
    def "Thousands shouldn't be grouped when specified"() {
        given:
            def roundNumberFormatter = new NumberFormatter(false)
        expect:
            roundNumberFormatter.twoDecimalPoint(input) == expectedOutput
        where:
            input                           || expectedOutput
            BigDecimal.valueOf(1000.234)    || "1000.24"
            BigDecimal.valueOf(1000000.234) || "1000000.24"
    }
}
