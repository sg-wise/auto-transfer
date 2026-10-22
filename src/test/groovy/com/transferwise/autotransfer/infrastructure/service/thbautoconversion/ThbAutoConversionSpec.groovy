package com.transferwise.autotransfer.infrastructure.service.thbautoconversion

import com.transferwise.autotransfer.client.balance.BalanceClient
import com.transferwise.autotransfer.client.quote.QuoteClient
import com.transferwise.autotransfer.model.ThbAutoConversionCommand
import com.transferwise.fx.payment.SiteCurrency
import com.wise.balance.interfaces.command.MovementCommand
import com.wise.balance.interfaces.response.ConversionResponse
import com.wise.balance.interfaces.vo.MoneyValue
import spock.lang.Specification

class ThbAutoConversionSpec extends Specification {

    ThbAutoConversion thbAutoConversion
    BalanceClient balanceClient = Mock()
    QuoteClient quoteClient = Mock()

    def setup() {
        thbAutoConversion = new ThbAutoConversion(balanceClient, quoteClient)
    }

    def "execute successfully converts to THB"() {
        given:
            def profileId = 123L
            def userId = 456L
            def sourceBalanceId = 789L
            def amount = BigDecimal.TEN
            def currency = SiteCurrency.USD
            def idempotencyUUID = UUID.randomUUID()
            def quoteId = "54321"
            def conversionId = 11111L
            def convertedThbAmount = new BigDecimal("325.42")

            def transferId = "12345"
            def command = new ThbAutoConversionCommand(profileId, userId, sourceBalanceId, amount, currency, transferId)

            def quoteResponse = Mock(QuoteClient.QuoteResponse) {
                getId() >> quoteId
            }

            def conversionResponse = Mock(ConversionResponse) {
                getId() >> conversionId
                getTargetAmount() >> new MoneyValue(convertedThbAmount, SiteCurrency.THB)
            }
        when:
            def result = thbAutoConversion.execute(command, idempotencyUUID)
        then:
            1 * quoteClient.newQuoteForConversion(currency, SiteCurrency.THB, amount, profileId, userId,
                QuoteClient.QuoteType.SPOT, _ as QuoteClient.ConfigurationOverrides) >> quoteResponse
            1 * balanceClient.moneyMovementForProfile(profileId, idempotencyUUID, { MovementCommand cmd ->
                cmd.quoteId == quoteId &&
                cmd.sourceBalanceId == sourceBalanceId &&
                cmd.channelName == "TRANSFER" &&
                cmd.channelReferenceId == transferId
            }) >> conversionResponse
            result.conversionId() == conversionId
            result.convertedAmount() == convertedThbAmount
            result.convertedCurrency() == SiteCurrency.THB
    }

    def "execute throws exception when quote creation fails"() {
        given:
            def profileId = 123L
            def command = new ThbAutoConversionCommand(profileId, 456L, 789L, BigDecimal.TEN, SiteCurrency.USD, "12345")
        when:
            thbAutoConversion.execute(command, UUID.randomUUID())
        then:
            1 * quoteClient.newQuoteForConversion(*_) >> { throw new RuntimeException("Quote creation failed") }
            thrown(RuntimeException)
    }

    def "execute throws exception when money movement fails"() {
        given:
            def profileId = 123L
            def command = new ThbAutoConversionCommand(profileId, 456L, 789L, BigDecimal.TEN, SiteCurrency.USD, "12345")

            def quoteResponse = Mock(QuoteClient.QuoteResponse) {
                getId() >> "54321"
            }
        when:
            thbAutoConversion.execute(command, UUID.randomUUID())
        then:
            1 * quoteClient.newQuoteForConversion(*_) >> quoteResponse
            1 * balanceClient.moneyMovementForProfile(*_) >> { throw new RuntimeException("Money movement failed") }
            thrown(RuntimeException)
    }
}
