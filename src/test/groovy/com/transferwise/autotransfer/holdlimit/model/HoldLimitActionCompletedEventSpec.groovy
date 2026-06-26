package com.transferwise.autotransfer.holdlimit.model

import com.transferwise.autotransfer.util.DefaultJsonConverter
import com.transferwise.common.baseutils.jackson.JsonConverter
import com.transferwise.fx.payment.SiteCurrency
import spock.lang.Specification

import java.time.Instant

class HoldLimitActionCompletedEventSpec extends Specification {

    JsonConverter jsonConverter = DefaultJsonConverter.instance()

    def "serializes common envelope with action-specific details"() {
        given:
            def eventId = UUID.fromString("11111111-1111-1111-1111-111111111111")
            def event = new HoldLimitActionCompletedEvent(
                eventId,
                123L,
                eventId,
                Instant.parse("2026-06-25T00:00:00Z"),
                HoldLimitActionCompletedEvent.Action.AUTO_CONVERSION,
                new HoldLimitActionCompletedEvent.AutoConversionCompletedDetails(
                    321L,
                    654L,
                    BigDecimal.valueOf(10.5),
                    SiteCurrency.USD,
                    SiteCurrency.EUR,
                    "quote-123",
                    111L,
                    "12345"
                )
            )

        when:
            def json = jsonConverter.fromObject(event)

        then:
            json.contains('"eventId":"11111111-1111-1111-1111-111111111111"')
            json.contains('"profileId":123')
            json.contains('"action":"AUTO_CONVERSION"')
            json.contains('"details":')
            json.contains('"sourceBalanceId":654')
            json.contains('"sourceCurrency":"USD"')
            json.contains('"targetCurrency":"EUR"')
            json.contains('"quoteId":"quote-123"')
            json.contains('"conversionId":111')
    }
}
