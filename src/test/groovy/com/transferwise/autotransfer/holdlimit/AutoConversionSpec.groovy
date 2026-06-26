package com.transferwise.autotransfer.holdlimit

import com.transferwise.autotransfer.client.balance.BalanceClient
import com.transferwise.autotransfer.client.quote.QuoteClient
import com.transferwise.autotransfer.holdlimit.model.HoldLimitAutoConversionCommand
import com.transferwise.fx.payment.SiteCurrency
import com.wise.balance.interfaces.command.MovementCommand
import com.wise.balance.interfaces.response.ConversionResponse
import spock.lang.Specification
import spock.lang.Unroll

class AutoConversionSpec extends Specification {

    AutoConversion autoConversion
    BalanceClient balanceClient = Mock()
    QuoteClient quoteClient = Mock()

    def setup() {
        autoConversion = new AutoConversion(balanceClient, quoteClient)
    }

    def "execute sends channel fields when transfer id is present"() {
        given:
            def profileId = 123L
            def userId = 456L
            def sourceBalanceId = 789L
            def amount = BigDecimal.TEN
            def sourceCurrency = SiteCurrency.USD
            def targetCurrency = SiteCurrency.EUR
            def transferId = "12345"
            def idempotencyUUID = UUID.randomUUID()
            def quoteId = "quote-123"
            def conversionId = 11111L
            def command = new HoldLimitAutoConversionCommand(profileId, userId, sourceBalanceId, amount, sourceCurrency, targetCurrency, transferId)
            def quoteResponse = Mock(QuoteClient.QuoteResponse) {
                getId() >> quoteId
            }
            def conversionResponse = Mock(ConversionResponse) {
                getId() >> conversionId
            }

        when:
            def result = autoConversion.execute(command, idempotencyUUID)

        then:
            1 * quoteClient.newQuoteForConversion(sourceCurrency, targetCurrency, amount, profileId, userId,
                QuoteClient.QuoteType.SPOT, _ as QuoteClient.ConfigurationOverrides) >> quoteResponse
            1 * balanceClient.moneyMovementForProfile(profileId, idempotencyUUID, { MovementCommand movementCommand ->
                movementCommand.quoteId == quoteId &&
                    movementCommand.sourceBalanceId == sourceBalanceId &&
                    movementCommand.channelName == "TRANSFER" &&
                    movementCommand.channelReferenceId == transferId
            }) >> conversionResponse
            result.quoteId() == quoteId
            result.conversionId() == conversionId
    }

    @Unroll
    def "execute omits channel fields when transfer id is #description"() {
        given:
            def profileId = 123L
            def userId = 456L
            def sourceBalanceId = 789L
            def amount = BigDecimal.TEN
            def sourceCurrency = SiteCurrency.USD
            def targetCurrency = SiteCurrency.EUR
            def idempotencyUUID = UUID.randomUUID()
            def quoteId = "quote-123"
            def conversionId = 11111L
            def command = new HoldLimitAutoConversionCommand(profileId, userId, sourceBalanceId, amount, sourceCurrency, targetCurrency, transferId)
            def quoteResponse = Mock(QuoteClient.QuoteResponse) {
                getId() >> quoteId
            }
            def conversionResponse = Mock(ConversionResponse) {
                getId() >> conversionId
            }

        when:
            def result = autoConversion.execute(command, idempotencyUUID)

        then:
            1 * quoteClient.newQuoteForConversion(sourceCurrency, targetCurrency, amount, profileId, userId,
                QuoteClient.QuoteType.SPOT, _ as QuoteClient.ConfigurationOverrides) >> quoteResponse
            1 * balanceClient.moneyMovementForProfile(profileId, idempotencyUUID, { MovementCommand movementCommand ->
                movementCommand.quoteId == quoteId &&
                    movementCommand.sourceBalanceId == sourceBalanceId &&
                    movementCommand.channelName == null &&
                    movementCommand.channelReferenceId == null
            }) >> conversionResponse
            result.quoteId() == quoteId
            result.conversionId() == conversionId

        where:
            transferId | description
            null       | "null"
            ""         | "blank"
    }
}
