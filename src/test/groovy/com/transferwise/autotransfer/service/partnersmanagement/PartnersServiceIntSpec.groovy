package com.transferwise.autotransfer.service.partnersmanagement

import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.autotransfer.infrastructure.service.partnersmanagement.PartnersService
import com.transferwise.t4b.partnersmanagement.client.core.domain.ConfigItem
import com.transferwise.t4b.partnersmanagement.client.core.domain.Partner
import org.springframework.beans.factory.annotation.Autowired
import spock.lang.Unroll

import java.math.BigDecimal

import static com.transferwise.autotransfer.infrastructure.service.partnersmanagement.PartnersManagementKey.ITEM_KEY_BALANCE_ID_TO_AUTO_DEFUNDING_RECIPIENT_ID
import static com.transferwise.autotransfer.infrastructure.service.partnersmanagement.PartnersManagementKey.ITEM_KEY_BALANCE_ID_TO_AUTO_DEFUNDING_THRESHOLD
import static com.transferwise.autotransfer.infrastructure.service.partnersmanagement.PartnersManagementKey.ITEM_KEY_BALANCE_ID_TO_AUTO_DEFUNDING_CRON

class PartnersServiceIntSpec extends BaseIntegrationSpec {

    @Autowired
    PartnersService partnersService

    def "map extraction methods work with ObjectMapper"() {
        given:
            def partner = createPartner("test-partner", [
                (ITEM_KEY_BALANCE_ID_TO_AUTO_DEFUNDING_RECIPIENT_ID): '{"12345": 67890, "11111": 22222}',
                (ITEM_KEY_BALANCE_ID_TO_AUTO_DEFUNDING_THRESHOLD): '{"12345": 1500.75, "11111": 3000.25}',
                (ITEM_KEY_BALANCE_ID_TO_AUTO_DEFUNDING_CRON): '{"12345": "0 0 9 * * MON-FRI", "11111": "0 0 17 * * *"}'
            ])

        when:
            def recipientIdResult = partnersService.getBalanceIdToRecipientIdMap(partner, ITEM_KEY_BALANCE_ID_TO_AUTO_DEFUNDING_RECIPIENT_ID)
            def thresholdResult = partnersService.getBalanceIdToDefundThresholdMap(partner, ITEM_KEY_BALANCE_ID_TO_AUTO_DEFUNDING_THRESHOLD)
            def cronResult = partnersService.getBalanceIdToDefundCronMap(partner, ITEM_KEY_BALANCE_ID_TO_AUTO_DEFUNDING_CRON)

        then:
            recipientIdResult == [12345L: 67890L, 11111L: 22222L]
            thresholdResult == [12345L: new BigDecimal("1500.75"), 11111L: new BigDecimal("3000.25")]
            cronResult == [12345L: "0 0 9 * * MON-FRI", 11111L: "0 0 17 * * *"]
    }

    @Unroll
    def "map extraction handles edge cases with ObjectMapper"() {
        given:
            def partner = createPartner("edge-case-partner", [
                (ITEM_KEY_BALANCE_ID_TO_AUTO_DEFUNDING_RECIPIENT_ID): recipientIdJson,
                (ITEM_KEY_BALANCE_ID_TO_AUTO_DEFUNDING_THRESHOLD): thresholdJson,
                (ITEM_KEY_BALANCE_ID_TO_AUTO_DEFUNDING_CRON): cronJson
            ])

        when:
            def recipientIdResult = partnersService.getBalanceIdToRecipientIdMap(partner, ITEM_KEY_BALANCE_ID_TO_AUTO_DEFUNDING_RECIPIENT_ID)
            def thresholdResult = partnersService.getBalanceIdToDefundThresholdMap(partner, ITEM_KEY_BALANCE_ID_TO_AUTO_DEFUNDING_THRESHOLD)
            def cronResult = partnersService.getBalanceIdToDefundCronMap(partner, ITEM_KEY_BALANCE_ID_TO_AUTO_DEFUNDING_CRON)

        then:
            recipientIdResult == expectedRecipientIdResult
            thresholdResult == expectedThresholdResult
            cronResult == expectedCronResult

        where:
            recipientIdJson           | thresholdJson              | cronJson                           || expectedRecipientIdResult | expectedThresholdResult                    | expectedCronResult
            '{"999": 888}'           | '{"999": 0.01}'            | '{"999": "0 0 0 * * ?"}'          || [999L: 888L]              | [999L: new BigDecimal("0.01")]            | [999L: "0 0 0 * * ?"]
            '{}'                     | '{}'                       | '{}'                              || [:]                        | [:]                                        | [:]
            '{"1": 2, "3": 4}'       | '{"1": 100.5, "3": 200.5}' | '{"1": "0 0 12 * * ?", "3": "0 0 18 * * ?"}' || [1L: 2L, 3L: 4L]          | [1L: new BigDecimal("100.5"), 3L: new BigDecimal("200.5")] | [1L: "0 0 12 * * ?", 3L: "0 0 18 * * ?"]
    }

    def "error handling with ObjectMapper and logging"() {
        given:
            def partner = createPartner("error-partner", [
                (ITEM_KEY_BALANCE_ID_TO_AUTO_DEFUNDING_RECIPIENT_ID): 'invalid-json',
                (ITEM_KEY_BALANCE_ID_TO_AUTO_DEFUNDING_THRESHOLD): '{"invalid-key": "not-a-number"}',
                (ITEM_KEY_BALANCE_ID_TO_AUTO_DEFUNDING_CRON): '{"not-a-number": "0 0 12 * * ?"}'
            ])

        when:
            def recipientIdResult = partnersService.getBalanceIdToRecipientIdMap(partner, ITEM_KEY_BALANCE_ID_TO_AUTO_DEFUNDING_RECIPIENT_ID)
            def thresholdResult = partnersService.getBalanceIdToDefundThresholdMap(partner, ITEM_KEY_BALANCE_ID_TO_AUTO_DEFUNDING_THRESHOLD)
            def cronResult = partnersService.getBalanceIdToDefundCronMap(partner, ITEM_KEY_BALANCE_ID_TO_AUTO_DEFUNDING_CRON)

        then:
            recipientIdResult == [:]
            thresholdResult == [:]
            cronResult == [:]
    }

    def "complex JSON structures with ObjectMapper"() {
        given:
            def partner = createPartner("complex-partner", [
                (ITEM_KEY_BALANCE_ID_TO_AUTO_DEFUNDING_RECIPIENT_ID): '{"123456789": 987654321, "111": 222, "333": 444}',
                (ITEM_KEY_BALANCE_ID_TO_AUTO_DEFUNDING_THRESHOLD): '{"123456789": 99999.99, "111": 0.01, "333": 1234567.89}',
                (ITEM_KEY_BALANCE_ID_TO_AUTO_DEFUNDING_CRON): '{"123456789": "0 15 10 ? * MON-FRI", "111": "0 0/30 * * * ?", "333": "0 0 2 1 * ?"}'
            ])

        when:
            def recipientIdResult = partnersService.getBalanceIdToRecipientIdMap(partner, ITEM_KEY_BALANCE_ID_TO_AUTO_DEFUNDING_RECIPIENT_ID)
            def thresholdResult = partnersService.getBalanceIdToDefundThresholdMap(partner, ITEM_KEY_BALANCE_ID_TO_AUTO_DEFUNDING_THRESHOLD)
            def cronResult = partnersService.getBalanceIdToDefundCronMap(partner, ITEM_KEY_BALANCE_ID_TO_AUTO_DEFUNDING_CRON)

        then:
            recipientIdResult == [123456789L: 987654321L, 111L: 222L, 333L: 444L]
            thresholdResult == [123456789L: new BigDecimal("99999.99"), 111L: new BigDecimal("0.01"), 333L: new BigDecimal("1234567.89")]
            cronResult == [123456789L: "0 15 10 ? * MON-FRI", 111L: "0 0/30 * * * ?", 333L: "0 0 2 1 * ?"]
    }

    private Partner createPartner(String partnerId, Map<String, String> configItems) {
            def partner = Mock(Partner)
            partner.getPartnerId() >> partnerId
            
            def configItemsList = configItems.collect { key, value ->
                def configItem = Mock(ConfigItem)
                configItem.getKey() >> key
                configItem.getFirstValue() >> Optional.of(value)
                configItem.getValues() >> ([value] as Set<String>)
                return configItem
            }
            
            partner.getConfigItems() >> configItemsList
            return partner
        }  
}
