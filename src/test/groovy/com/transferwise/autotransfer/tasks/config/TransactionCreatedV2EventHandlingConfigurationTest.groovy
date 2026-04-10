package com.transferwise.autotransfer.tasks.config

import com.transferwise.autotransfer.tasks.TaskConfigurationHelper
import com.transferwise.autotransfer.tasks.processor.AlipayPlusRefundLinkingTaskProcessor
import com.transferwise.autotransfer.tasks.processor.TransactionCreatedV2EventTaskProcessor
import com.transferwise.bankstatements.events.TransactionCreatedV2
import com.transferwise.fx.payment.SiteCurrency
import spock.lang.Specification
import spock.lang.Unroll

class TransactionCreatedV2EventHandlingConfigurationTest extends Specification {

    TransactionCreatedV2EventHandlingConfiguration configuration

    def setup() {
        configuration = new TransactionCreatedV2EventHandlingConfiguration(
            Mock(TaskConfigurationHelper),
            Mock(TransactionCreatedV2EventTaskProcessor),
            Mock(AlipayPlusRefundLinkingTaskProcessor)
        )
    }

    def "isAlipayPlusPartialRefundEvent returns true for valid Alipay+ partial refund event"() {
        given:
            def event = TransactionCreatedV2.builder()
                .id(1L)
                .eventUuid(UUID.randomUUID())
                .state("ACTIVE")
                .source("ALIPAY_PLUS_JSON")
                .currency(SiteCurrency.USD.getAlpha3Code())
                .amount(BigDecimal.valueOf(100))
                .externalReference("REF123_PARTIAL_REFUND")
                .build()
        expect:
            configuration.isAlipayPlusPartialRefundEvent(event)
    }

    def "isInterestedInEvent returns true for valid Alipay+ partial refund event"() {
        given:
            def event = TransactionCreatedV2.builder()
                .id(1L)
                .eventUuid(UUID.randomUUID())
                .state("ACTIVE")
                .source("ALIPAY_PLUS_JSON")
                .currency(SiteCurrency.USD.getAlpha3Code())
                .amount(BigDecimal.valueOf(100))
                .externalReference("REF123_PARTIAL_REFUND")
                .build()
        expect:
            configuration.isInterestedInEvent(event)
    }

    def "isInterestedInEvent returns true for valid balance deposit event"() {
        given:
            def event = TransactionCreatedV2.builder()
                .id(1L)
                .eventUuid(UUID.randomUUID())
                .state("ACTIVE")
                .source("Balance")
                .currency(SiteCurrency.USD.name())
                .amount(BigDecimal.valueOf(500))
                .linkingObjectType("PSP_REF")
                .linkingObjectId("123456789")
                .externalReference("TRANSFER-123456789")
                .build()
        expect:
            configuration.isInterestedInEvent(event)
    }

    @Unroll
    def "isAlipayPlusPartialRefundEvent returns false when #reason"() {
        given:
            def event = TransactionCreatedV2.builder()
                .id(1L)
                .eventUuid(UUID.randomUUID())
                .state(state)
                .source(source)
                .currency(currency)
                .amount(amount)
                .externalReference(externalReference)
                .build()
        expect:
            !configuration.isAlipayPlusPartialRefundEvent(event)
        where:
            state      | source            | currency                          | amount                  | externalReference          | reason
            "INACTIVE" | "ALIPAY_PLUS_JSON"| SiteCurrency.USD.getAlpha3Code()  | BigDecimal.valueOf(100) | "REF123_PARTIAL_REFUND"    | "state is not ACTIVE"
            "ACTIVE"   | "Balance"         | SiteCurrency.USD.getAlpha3Code()  | BigDecimal.valueOf(100) | "REF123_PARTIAL_REFUND"    | "source is not ALIPAY_PLUS_JSON"
            "ACTIVE"   | "ALIPAY_PLUS_JSON"| SiteCurrency.SGD.getAlpha3Code()  | BigDecimal.valueOf(100) | "REF123_PARTIAL_REFUND"    | "currency is not USD"
            "ACTIVE"   | "ALIPAY_PLUS_JSON"| SiteCurrency.USD.getAlpha3Code()  | BigDecimal.ZERO         | "REF123_PARTIAL_REFUND"    | "amount is zero"
            "ACTIVE"   | "ALIPAY_PLUS_JSON"| SiteCurrency.USD.getAlpha3Code()  | BigDecimal.valueOf(-10) | "REF123_PARTIAL_REFUND"    | "amount is negative"
            "ACTIVE"   | "ALIPAY_PLUS_JSON"| SiteCurrency.USD.getAlpha3Code()  | BigDecimal.valueOf(100) | "REF123"                   | "externalReference missing suffix"
            "ACTIVE"   | "ALIPAY_PLUS_JSON"| SiteCurrency.USD.getAlpha3Code()  | BigDecimal.valueOf(100) | ""                         | "externalReference is blank"
            "ACTIVE"   | "ALIPAY_PLUS_JSON"| SiteCurrency.USD.getAlpha3Code()  | BigDecimal.valueOf(100) | null                       | "externalReference is null"
    }
}
