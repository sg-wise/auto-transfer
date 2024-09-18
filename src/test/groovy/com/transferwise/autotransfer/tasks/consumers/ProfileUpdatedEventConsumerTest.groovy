package com.transferwise.autotransfer.tasks.consumers

import com.transferwise.autotransfer.factory.ProfileFactory
import com.transferwise.common.domain.Country
import com.transferwise.profile.interfaces.Profile
import com.transferwise.profile.interfaces.ProfileUpdatedEvent
import spock.lang.Specification

class ProfileUpdatedEventConsumerTest extends Specification {

    def "test filterAndTransform works correctly"() {
        given:
            Profile oldProfile = ProfileFactory.aProfileWithProperties([country: oldCountry])
            Profile newProfile = ProfileFactory.aProfileWithProperties([country: newCountry])
        expect:
            ProfileUpdatedEvent event = new ProfileUpdatedEvent()
            event.setOldProfile(oldProfile)
            event.setNewProfile(newProfile)
            event.setUpdatedPropertyNames(updateProperty as List<String>)

            ProfileUpdatedEventConsumer consumer = new ProfileUpdatedEventConsumer()
            consumer.isAddressChangeRelevant(event) == result
        where:
            newCountry | oldCountry | updateProperty             | result
            Country.SG | Country.US | List.of("address.country") | true
            Country.MY | Country.US | List.of("address.country") | true
            Country.JP | Country.US | List.of("address.country") | true
            Country.SG | Country.SG | List.of("address.country") | false
            Country.IN | Country.US | List.of("address.country") | false
            Country.US | Country.SG | List.of("address.country") | false
            Country.US | Country.MY | List.of("address.country") | false
            Country.US | Country.JP | List.of("address.country") | false
            Country.US | Country.US | List.of("profile.name")    | false
            Country.US | Country.US | List.of()                  | false
    }
}
