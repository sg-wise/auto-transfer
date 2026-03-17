package com.transferwise.autotransfer.api.holdlimitexceeded

import com.transferwise.autotransfer.persistence.model.holdlimitexceeded.HoldLimitBreach
import com.transferwise.autotransfer.persistence.model.holdlimitexceeded.HoldLimitBreachClosingReason
import spock.lang.Specification
import spock.lang.Unroll

import java.time.Instant

class PublicHoldLimitBreachTransformerSpec extends Specification {

    PublicHoldLimitBreachTransformer transformer

    def setup() {
        transformer = new PublicHoldLimitBreachTransformer()
    }

    def "toPresentation transforms holdLimitBreach to PublicHoldLimitBreach correctly"() {
        given:
            def profileId = 123L
            def taskId = 456L
            def createdAt = Instant.now()
            def updatedAt = Instant.now()
            def amount = BigDecimal.valueOf(100.00)
            def currency = "GBP"
            def holdLimitBreach = HoldLimitBreach.builder()
                .id(taskId)
                .profileId(profileId)
                .amount(amount)
                .currency(currency)
                .createdAt(createdAt)
                .updatedAt(updatedAt)
                .closedAt(null)
                .closingReason(null)
                .build()
            def command = new HoldLimitBreachTransformCommand(holdLimitBreach)
        when:
            def result = transformer.toPresentation(command)
        then:
            result.id() == taskId
            result.profileId() == profileId
            result.amount() == amount
            result.currency() == currency
            result.createdAt() == createdAt
            result.updatedAt() == updatedAt
            result.closingReason() == null
            result.state() == PublicHoldLimitBreachState.OPEN
    }

    @Unroll
    def "toPresentation maps HoldLimitBreachClosingReason to PublicHoldLimitBreachClosingReason correctly"() {
        given:
            def holdLimitBreach = HoldLimitBreach.builder()
                .id(1L)
                .profileId(123L)
                .createdAt(Instant.now())
                .updatedAt(Instant.now())
                .closedAt(Instant.now())
                .closingReason(internalReason)
                .build()
            def command = new HoldLimitBreachTransformCommand(holdLimitBreach)
        when:
            def result = transformer.toPresentation(command)
        then:
            result.closingReason() == expectedPublicReason
            result.state() == PublicHoldLimitBreachState.CLOSED
        where:
            internalReason                                                      || expectedPublicReason
            HoldLimitBreachClosingReason.RESERVATION_RELEASED                   || PublicHoldLimitBreachClosingReason.AUTOMATICALLY_RESOLVED
            HoldLimitBreachClosingReason.ONE_TIME_REFUND_TO_SPECIFIED_RECIPIENT || PublicHoldLimitBreachClosingReason.MANUALLY_RESOLVED
    }

    def "toPresentation returns null for unmapped closing reasons"() {
        given:
            def holdLimitBreach = HoldLimitBreach.builder()
                .id(1L)
                .profileId(123L)
                .createdAt(Instant.now())
                .updatedAt(Instant.now())
                .closedAt(Instant.now())
                .closingReason(HoldLimitBreachClosingReason.REFUND_TO_SENDER)
                .build()
            def command = new HoldLimitBreachTransformCommand(holdLimitBreach)
        when:
            def result = transformer.toPresentation(command)
        then:
            result.closingReason() == null
            result.state() == PublicHoldLimitBreachState.CLOSED
    }

    @Unroll
    def "toPresentation maps state correctly based on closedAt"() {
        given:
            def holdLimitBreach = HoldLimitBreach.builder()
                .id(1L)
                .profileId(123L)
                .createdAt(Instant.now())
                .updatedAt(Instant.now())
                .closedAt(closedAt)
                .build()
            def command = new HoldLimitBreachTransformCommand(holdLimitBreach)
        when:
            def result = transformer.toPresentation(command)
        then:
            result.state() == expectedState
        where:
            closedAt         || expectedState
            null             || PublicHoldLimitBreachState.OPEN
            Instant.now()    || PublicHoldLimitBreachState.CLOSED
    }
}
