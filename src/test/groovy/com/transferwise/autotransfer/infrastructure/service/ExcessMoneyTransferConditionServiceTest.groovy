package com.transferwise.autotransfer.infrastructure.service

import com.transferwise.autotransfer.client.profile.FakeProfileClient
import com.transferwise.autotransfer.factory.AddressFactory
import com.transferwise.common.domain.Country;
import com.transferwise.profile.interfaces.Profile
import com.transferwise.profile.interfaces.ProfileType
import spock.lang.Specification

import java.time.LocalDateTime


class ExcessMoneyTransferConditionServiceTest extends Specification {

    ExcessMoneyConditionService excessMoneyConditionService;

    def setup() {
        excessMoneyConditionService = new ExcessMoneyConditionService(Mock(FakeProfileClient))
    }

    def "excess money condition service return true for Singapore profiles"() {
        given:
            excessMoneyConditionService.profileClient.getProfileById(10) >> new Profile(
                10,
                1L,
                ProfileType.PERSONAL,
                AddressFactory.anAddress(Country.SG),
                "jane.doe@example.com",
                LocalDateTime.now(),
                LocalDateTime.now(),
                false
        )
        when:
            boolean isSingaporeProfile = excessMoneyConditionService.isSingaporeProfile(10)
        then:
            isSingaporeProfile
    }

    def "excess money condition service return false for non-Singapore profiles"() {
        given:
            excessMoneyConditionService.profileClient.getProfileById(10) >> new Profile(
                10,
                1L,
                ProfileType.PERSONAL,
                AddressFactory.anAddress(Country.GB),
                "jane.doe@example.com",
                LocalDateTime.now(),
                LocalDateTime.now(),
                false
        )
        when:
            boolean isSingaporeProfile = excessMoneyConditionService.isSingaporeProfile(10)
        then:
            !isSingaporeProfile
    }
}
