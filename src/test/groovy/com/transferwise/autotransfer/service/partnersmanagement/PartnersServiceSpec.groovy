package com.transferwise.autotransfer.service.partnersmanagement

import com.fasterxml.jackson.databind.ObjectMapper
import com.transferwise.autotransfer.infrastructure.service.partnerbalancedefunding.PartnersService
import com.transferwise.t4b.partnersmanagement.client.core.PartnersManagementConfigStore
import com.transferwise.t4b.partnersmanagement.client.core.domain.ConfigItem
import com.transferwise.t4b.partnersmanagement.client.core.domain.Partner
import spock.lang.Specification

import static com.transferwise.autotransfer.infrastructure.service.partnerbalancedefunding.PartnersManagementKey.*

class PartnersServiceSpec extends Specification {

    PartnersManagementConfigStore configStore = Mock()
    ObjectMapper objectMapper = new ObjectMapper()
    PartnersService partnersService = new PartnersService(configStore, objectMapper)

    def "getAutoDefundPartners returns list of configured partners"() {
        given:
            def partner1 = createPartner("partner-1", [
                (ITEM_KEY_BALANCE_ID_TO_AUTO_DEFUNDING_RECIPIENT_ID): '{"123": 456, "789": 101112}',
                (ITEM_KEY_BALANCE_ID_TO_AUTO_DEFUNDING_THRESHOLD): '{"123": 1000.50, "789": 2500.00}',
                (ITEM_KEY_BALANCE_ID_TO_AUTO_DEFUNDING_CRON): '{"123": "0 0 12 * * ?", "789": "0 0 18 * * ?"}',
                (ITEM_KEY_AUTO_DEFUNDING_PROFILE_ID): "123123"
            ])
            def partner2 = createPartner("partner-2", [
                (ITEM_KEY_BALANCE_ID_TO_AUTO_DEFUNDING_RECIPIENT_ID): '{"555": 777}',
                (ITEM_KEY_BALANCE_ID_TO_AUTO_DEFUNDING_THRESHOLD): '{"555": 5000.00}',
                (ITEM_KEY_BALANCE_ID_TO_AUTO_DEFUNDING_CRON): '{"555": "0 0 6 * * ?"}',
                (ITEM_KEY_AUTO_DEFUNDING_PROFILE_ID): "456456"

            ])
            configStore.getPartnersByConfigKeyAndValue(ITEM_KEY_AUTO_DEFUNDING_ENABLED, "true") >> [partner1, partner2]

        when:
            def result = partnersService.getAutoDefundPartners()

        then:
            result.size() == 2

            def autoDefundPartner1 = result.find { it.partnerId() == "partner-1" }
            autoDefundPartner1.balanceIdToRecipientId() == [123L: 456L, 789L: 101112L]
            autoDefundPartner1.balanceIdToDefundThreshold() == [123L: new BigDecimal("1000.50"), 789L: new BigDecimal("2500.00")]
            autoDefundPartner1.balanceIdToDefundCron() == [123L: "0 0 12 * * ?", 789L: "0 0 18 * * ?"]
            autoDefundPartner1.profileId() == 123123L

            def autoDefundPartner2 = result.find { it.partnerId() == "partner-2" }
            autoDefundPartner2.balanceIdToRecipientId() == [555L: 777L]
            autoDefundPartner2.balanceIdToDefundThreshold() == [555L: new BigDecimal("5000.00")]
            autoDefundPartner2.balanceIdToDefundCron() == [555L: "0 0 6 * * ?"]
            autoDefundPartner2.profileId() == 456456L
    }

    def "getAutoDefundPartners filters out partners with incomplete configuration"() {
        given:
            def validPartner = createPartner("valid-partner", [
                (ITEM_KEY_BALANCE_ID_TO_AUTO_DEFUNDING_RECIPIENT_ID): '{"123": 456}',
                (ITEM_KEY_BALANCE_ID_TO_AUTO_DEFUNDING_THRESHOLD): '{"123": 1000.50}',
                (ITEM_KEY_BALANCE_ID_TO_AUTO_DEFUNDING_CRON): '{"123": "0 0 12 * * ?"}',
                (ITEM_KEY_AUTO_DEFUNDING_PROFILE_ID): "123123"
            ])
            def incompletePartner1 = createPartner("incomplete-partner-1", [
                (ITEM_KEY_BALANCE_ID_TO_AUTO_DEFUNDING_RECIPIENT_ID): '{"123": 456}',
                // Missing threshold and cron
            ])
            def incompletePartner2 = createPartner("incomplete-partner-2", [
                (ITEM_KEY_BALANCE_ID_TO_AUTO_DEFUNDING_RECIPIENT_ID): '{"123": 456}',
                (ITEM_KEY_BALANCE_ID_TO_AUTO_DEFUNDING_THRESHOLD): '{"123": 1000.50}',
                // Missing cron
            ])
            configStore.getPartnersByConfigKeyAndValue(ITEM_KEY_AUTO_DEFUNDING_ENABLED, "true") >>
                [validPartner, incompletePartner1, incompletePartner2]

        when:
            def result = partnersService.getAutoDefundPartners()

        then:
            result.size() == 1
            result[0].partnerId() == "valid-partner"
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
