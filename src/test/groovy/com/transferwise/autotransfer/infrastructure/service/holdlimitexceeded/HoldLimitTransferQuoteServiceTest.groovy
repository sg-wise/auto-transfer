package com.transferwise.autotransfer.infrastructure.service.holdlimitexceeded

import com.transferwise.autotransfer.client.quote.QuoteClient
import com.transferwise.autotransfer.factory.QuoteResponseFactory
import com.transferwise.autotransfer.integration.common.PersonalProfileTestBuilder
import com.transferwise.autotransfer.util.SystemOptions
import com.transferwise.common.systemoption.domain.ISystemOptionService
import com.transferwise.fx.payment.SiteCurrency
import com.wise.balance.interfaces.vo.MoneyValue
import spock.lang.Specification

class HoldLimitTransferQuoteServiceTest extends Specification {

    QuoteClient quoteClient = Mock()
    ISystemOptionService systemOptionService = Mock()
    HoldLimitTransferQuoteService service = new HoldLimitTransferQuoteService(quoteClient, systemOptionService)

    def "caps MYR target with a target-amount quote when the full reservation exceeds the cap"() {
        given:
            def profile = PersonalProfileTestBuilder.aPersonalProfile(1L).build()
            profile.address.countryIso3Code = 'MYS'
            def fullQuote = quote(20000, 80000)
            def cappedQuote = quote(2500, 10000)

        when:
            def result = service.getQuote(20000, SiteCurrency.USD, SiteCurrency.MYR, profile)

        then:
            1 * quoteClient.newQuote(SiteCurrency.USD, SiteCurrency.MYR, 20000, profile, _) >> fullQuote
            1 * systemOptionService.getBooleanValue(SystemOptions.ENABLE_MY_HOLD_LIMIT_TRANSFER_CAP, false) >> true
            1 * quoteClient.newQuoteWithTargetAmount(SiteCurrency.USD, SiteCurrency.MYR, 10000, profile, null, null, _) >> cappedQuote
            result == cappedQuote
    }

    def "keeps the full quote when the cap does not apply"() {
        given:
            def profile = PersonalProfileTestBuilder.aPersonalProfile(1L).build()
            if (missingAddress) {
                profile.address = null
            } else {
                profile.address.countryIso3Code = country
            }
            def fullQuote = quote(2000, targetAmount)

        when:
            def result = service.getQuote(2000, SiteCurrency.USD, targetCurrency, profile)

        then:
            1 * quoteClient.newQuote(_, _, _, _, _) >> fullQuote
            1 * systemOptionService.getBooleanValue(SystemOptions.ENABLE_MY_HOLD_LIMIT_TRANSFER_CAP, false) >> enabled
            0 * quoteClient.newQuoteWithTargetAmount(_, _, _, _, _, _, _)
            result == fullQuote

        where:
            enabled | country | missingAddress | targetCurrency   | targetAmount
            false   | 'MYS'   | false          | SiteCurrency.MYR | 20000
            true    | 'MYS'   | false          | SiteCurrency.MYR | 10000
            true    | 'SGP'   | false          | SiteCurrency.MYR | 20000
            true    | null    | false          | SiteCurrency.MYR | 20000
            true    | null    | true           | SiteCurrency.MYR | 20000
            true    | 'MYS'   | false          | SiteCurrency.SGD | 20000
    }

    def "rejects a capped quote that exceeds the reserved source amount"() {
        given:
            def profile = PersonalProfileTestBuilder.aPersonalProfile(1L).build()
            profile.address.countryIso3Code = 'MYS'

        when:
            service.getQuote(2000, SiteCurrency.USD, SiteCurrency.MYR, profile)

        then:
            1 * quoteClient.newQuote(_, _, _, _, _) >> quote(2000, 12000)
            1 * systemOptionService.getBooleanValue(SystemOptions.ENABLE_MY_HOLD_LIMIT_TRANSFER_CAP, false) >> true
            1 * quoteClient.newQuoteWithTargetAmount(_, _, _, _, _, _, _) >> quote(2001, 10000)
            def error = thrown(IllegalStateException)
            error.message == 'Capped quote source amount exceeds the balance reservation'
    }

    def "rejects a capped quote whose target amount exceeds the cap"() {
        given:
            def profile = PersonalProfileTestBuilder.aPersonalProfile(1L).build()
            profile.address.countryIso3Code = 'MYS'

        when:
            service.getQuote(2000, SiteCurrency.USD, SiteCurrency.MYR, profile)

        then:
            1 * quoteClient.newQuote(_, _, _, _, _) >> quote(2000, 12000)
            1 * systemOptionService.getBooleanValue(SystemOptions.ENABLE_MY_HOLD_LIMIT_TRANSFER_CAP, false) >> true
            1 * quoteClient.newQuoteWithTargetAmount(_, _, _, _, _, _, _) >> quote(1900, 10001)
            def error = thrown(IllegalStateException)
            error.message == 'Capped quote target amount exceeds the MY hold limit transfer cap'
    }

    private static QuoteClient.QuoteResponse quote(BigDecimal source, BigDecimal target) {
        QuoteResponseFactory.aQuoteResponse('quote', 1L, new MoneyValue(source, SiteCurrency.USD), new MoneyValue(target, SiteCurrency.MYR), 0)
    }
}
