package com.transferwise.autotransfer.receiveonly.service.idr

import com.transferwise.account.interfaces.v2.Account
import com.transferwise.account.interfaces.v2.AccountDetailsType
import com.transferwise.autotransfer.integration.TestFixtures
import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.autotransfer.model.CreateReceiveOnlyAccountRequest
import com.transferwise.autotransfer.persistence.model.ProfileReceiveOnlyAccount
import com.transferwise.autotransfer.receiveonly.service.PieceOfEvidenceStateChangePublisher
import com.transferwise.autotransfer.receiveonly.service.ReceiveOnlyAccountService
import com.transferwise.autotransfer.receiveonly.service.ReceiveOnlyAccountValidationException
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.profile.interfaces.BusinessProfile
import com.transferwise.profile.interfaces.PersonalProfile
import com.transferwise.profile.interfaces.Profile
import com.transferwise.verification.evidence.client.api.PieceOfEvidenceState
import com.transferwise.verification.evidence.client.api.PieceOfEvidenceType
import com.transferwise.verification.evidence.client.api.event.PieceOfEvidenceStateChangeEvent
import org.apache.commons.lang.math.RandomUtils
import org.springframework.beans.factory.annotation.Autowired

import static org.awaitility.Awaitility.await
import static org.mockito.ArgumentMatchers.any
import static org.mockito.Mockito.when

class IdrReceiveOnlyAccountServiceIntTest extends BaseIntegrationSpec {

    @Autowired
    ReceiveOnlyAccountService receiveOnlyAccountService;

    def "PieceOfEvidenceStateChange events published when account is created or deactivated"() {
        given: "Profile"
            Long profileId = RandomUtils.nextLong()
            Long userId = RandomUtils.nextLong()
            Profile profile = BusinessProfile.builder()
                .id(profileId)
                .userId(userId)
                .companyType("SOLE_TRADER")
                .build()
            when(profileClient.getProfileById(profileId)).thenReturn(profile)
            PersonalProfile personalProfile = PersonalProfile.builder()
                .userId(userId)
                .firstName("John")
                .lastName("Doe")
                .build()
            when(profileClient.getUserProfiles(userId)).thenReturn(List.of(personalProfile))

        and: "Recipient account"
            Long recipientId = RandomUtils.nextLong()
            Account account = new Account(id: recipientId, type: AccountDetailsType.IndonesianLocal.name(), currency: SiteCurrency.IDR.name())
            when(accountDetailsClient.createAccount(any(), any())).thenReturn(account)
            when(accountDetailsClient.getAccount(recipientId)).thenReturn(account)

        and: "Request object"
            CreateReceiveOnlyAccountRequest request = TestFixtures.aReceiveOnlyAccountRequest("John Doe", SiteCurrency.IDR, AccountDetailsType.IndonesianLocal)

        when: "Creating the bank account mapping"
            def response = receiveOnlyAccountService.setReceiveOnlyBankAccountForProfile(profileId, request);

        then: "PieceOfEvidenceStateChange event is published for INDONESIA_RECEIVE_BANK_ACCOUNT"
            await().until {
                def events = tkmsSentMessagesCollector.getSentJsonMessages(
                    PieceOfEvidenceStateChangePublisher.IN_PIECE_OF_EVIDENCE_STATE_CHANGE_TOPIC,
                    PieceOfEvidenceStateChangeEvent.class
                )
                return events.any { it.profileId == profileId && it.type == PieceOfEvidenceType.INDONESIA_RECEIVE_BANK_ACCOUNT && it.state == PieceOfEvidenceState.IDENTIFIED }
            }

        when: "Deactivating the bank account mapping"
            receiveOnlyAccountService.deactivateReceiveOnlyBankAccountMappingForProfile(profileId, response.getRecipientId())

        then: "PieceOfEvidenceStateChange event is published again"
            await().until {
                def events = tkmsSentMessagesCollector.getSentJsonMessages(
                    PieceOfEvidenceStateChangePublisher.IN_PIECE_OF_EVIDENCE_STATE_CHANGE_TOPIC,
                    PieceOfEvidenceStateChangeEvent.class
                )
                return events.any { it.profileId == profileId && it.type == PieceOfEvidenceType.INDONESIA_RECEIVE_BANK_ACCOUNT && it.state == PieceOfEvidenceState.NO_DATA }
            }
    }

    def "NO_DATA is published only when no active mapping in the same currency is left after deactivation"() {
        given: "Profile with an active IDR mapping and another active mapping"
            Long profileId = RandomUtils.nextLong()
            Long idrRecipientId = RandomUtils.nextLong()
            profileReceiveOnlyAccountRepository.save(ProfileReceiveOnlyAccount.builder()
                .profileId(profileId)
                .recipientId(idrRecipientId)
                .ccy(SiteCurrency.IDR.name())
                .active(true)
                .build())
            profileReceiveOnlyAccountRepository.save(ProfileReceiveOnlyAccount.builder()
                .profileId(profileId)
                .recipientId(RandomUtils.nextLong())
                .ccy(otherCcy.name())
                .active(true)
                .build())
            when(accountDetailsClient.getAccount(idrRecipientId)).thenReturn(
                new Account(id: idrRecipientId, type: AccountDetailsType.IndonesianLocal.name(), currency: SiteCurrency.IDR.name()))

        when: "Deactivating the IDR mapping"
            receiveOnlyAccountService.deactivateReceiveOnlyBankAccountMappingForProfile(profileId, idrRecipientId)

        then:
            tkmsRegisteredMessagesCollector.getRegisteredMessages(PieceOfEvidenceStateChangePublisher.IN_PIECE_OF_EVIDENCE_STATE_CHANGE_TOPIC).size() == noDataEvents

        where:
            otherCcy         | noDataEvents
            SiteCurrency.IDR | 0
            SiteCurrency.HKD | 1
    }

    def "sole trader name mismatch throws validation exception"() {
        given:
            Long profileId = RandomUtils.nextLong()
            Long userId = RandomUtils.nextLong()
            Profile profile = BusinessProfile.builder()
                .id(profileId)
                .userId(userId)
                .companyType("SOLE_TRADER")
                .build()
            when(profileClient.getProfileById(profileId)).thenReturn(profile)
            PersonalProfile personalProfile = PersonalProfile.builder()
                .userId(userId)
                .firstName("John")
                .lastName("Doe")
                .build()
            when(profileClient.getUserProfiles(userId)).thenReturn(List.of(personalProfile))
            when(accountDetailsClient.createAccount(any(), any())).thenReturn(TestFixtures.anAccount())
            CreateReceiveOnlyAccountRequest request = TestFixtures.aReceiveOnlyAccountRequest("Wrong Name", SiteCurrency.IDR, AccountDetailsType.IndonesianLocal)

        when:
            receiveOnlyAccountService.setReceiveOnlyBankAccountForProfile(profileId, request)

        then:
            def e = thrown(ReceiveOnlyAccountValidationException)
            e.error.fieldValidationErrors[0].path == ReceiveOnlyIdrAccountDetailsHandler.NAME_PATH
            e.error.fieldValidationErrors[0].code == ReceiveOnlyIdrAccountDetailsHandler.NAME_MISMATCH_CODE
    }

    def "sole trader name match passes validation"() {
        given:
            Long profileId = RandomUtils.nextLong()
            Long userId = RandomUtils.nextLong()
            Profile profile = BusinessProfile.builder()
                .id(profileId)
                .userId(userId)
                .companyType("SOLE_TRADER")
                .build()
            when(profileClient.getProfileById(profileId)).thenReturn(profile)
            PersonalProfile personalProfile = PersonalProfile.builder()
                .userId(userId)
                .firstName("John")
                .lastName("Doe")
                .build()
            when(profileClient.getUserProfiles(userId)).thenReturn(List.of(personalProfile))
            Long recipientId = RandomUtils.nextLong()
            Account account = new Account(id: recipientId, type: AccountDetailsType.IndonesianLocal.name(), currency: SiteCurrency.IDR.name())
            when(accountDetailsClient.createAccount(any(), any())).thenReturn(account)
            when(accountDetailsClient.getAccount(recipientId)).thenReturn(account)
            CreateReceiveOnlyAccountRequest request = TestFixtures.aReceiveOnlyAccountRequest("John Doe", SiteCurrency.IDR, AccountDetailsType.IndonesianLocal)

        when:
            def response = receiveOnlyAccountService.setReceiveOnlyBankAccountForProfile(profileId, request)

        then:
            noExceptionThrown()
            response.recipientId == recipientId
    }

    def "sole trader name match passes validation with last name first order"() {
        given:
            Long profileId = RandomUtils.nextLong()
            Long userId = RandomUtils.nextLong()
            Profile profile = BusinessProfile.builder()
                .id(profileId)
                .userId(userId)
                .companyType("SOLE_TRADER")
                .build()
            when(profileClient.getProfileById(profileId)).thenReturn(profile)
            PersonalProfile personalProfile = PersonalProfile.builder()
                .userId(userId)
                .firstName("John")
                .lastName("Doe")
                .build()
            when(profileClient.getUserProfiles(userId)).thenReturn(List.of(personalProfile))
            Long recipientId = RandomUtils.nextLong()
            Account account = new Account(id: recipientId, type: AccountDetailsType.IndonesianLocal.name(), currency: SiteCurrency.IDR.name())
            when(accountDetailsClient.createAccount(any(), any())).thenReturn(account)
            when(accountDetailsClient.getAccount(recipientId)).thenReturn(account)
            CreateReceiveOnlyAccountRequest request = TestFixtures.aReceiveOnlyAccountRequest("Doe John", SiteCurrency.IDR, AccountDetailsType.IndonesianLocal)

        when:
            def response = receiveOnlyAccountService.setReceiveOnlyBankAccountForProfile(profileId, request)

        then:
            noExceptionThrown()
            response.recipientId == recipientId
    }

    def "non-sole-trader business profile is blocked"() {
        given:
            Long profileId = RandomUtils.nextLong()
            Profile profile = BusinessProfile.builder()
                .id(profileId)
                .companyType("LIMITED_BY_SHARES")
                .businessName("Acme Corp")
                .build()
            when(profileClient.getProfileById(profileId)).thenReturn(profile)
            CreateReceiveOnlyAccountRequest request = TestFixtures.aReceiveOnlyAccountRequest("Acme Corp", SiteCurrency.IDR, AccountDetailsType.IndonesianLocal)

        when:
            receiveOnlyAccountService.setReceiveOnlyBankAccountForProfile(profileId, request)

        then:
            def e = thrown(ReceiveOnlyAccountValidationException)
            e.error.fieldValidationErrors[0].path == "profile/type"
            e.error.fieldValidationErrors[0].code == "NOT_SUPPORTED"
    }

    def "personal profile is blocked"() {
        given:
            Long profileId = RandomUtils.nextLong()
            Profile profile = PersonalProfile.builder()
                .id(profileId)
                .firstName("Jane")
                .lastName("Doe")
                .build()
            when(profileClient.getProfileById(profileId)).thenReturn(profile)
            CreateReceiveOnlyAccountRequest request = TestFixtures.aReceiveOnlyAccountRequest("Jane Doe", SiteCurrency.IDR, AccountDetailsType.IndonesianLocal)

        when:
            receiveOnlyAccountService.setReceiveOnlyBankAccountForProfile(profileId, request)

        then:
            def e = thrown(ReceiveOnlyAccountValidationException)
            e.error.fieldValidationErrors[0].path == "profile/type"
            e.error.fieldValidationErrors[0].code == "NOT_SUPPORTED"
    }

    def "sole trader with no personal profile is blocked"() {
        given:
            Long profileId = RandomUtils.nextLong()
            Long userId = RandomUtils.nextLong()
            Profile profile = BusinessProfile.builder()
                .id(profileId)
                .userId(userId)
                .companyType("SOLE_TRADER")
                .build()
            when(profileClient.getProfileById(profileId)).thenReturn(profile)
            when(profileClient.getUserProfiles(userId)).thenReturn(List.of())
            CreateReceiveOnlyAccountRequest request = TestFixtures.aReceiveOnlyAccountRequest("Any Name", SiteCurrency.IDR, AccountDetailsType.IndonesianLocal)

        when:
            receiveOnlyAccountService.setReceiveOnlyBankAccountForProfile(profileId, request)

        then:
            def e = thrown(ReceiveOnlyAccountValidationException)
            e.error.fieldValidationErrors[0].path == "profile/data"
            e.error.fieldValidationErrors[0].code == "PROFILE_DATA_MISSING"
    }

    def "sole trader with incomplete personal profile name is blocked"() {
        given:
            Long profileId = RandomUtils.nextLong()
            Long userId = RandomUtils.nextLong()
            Profile profile = BusinessProfile.builder()
                .id(profileId)
                .userId(userId)
                .companyType("SOLE_TRADER")
                .build()
            when(profileClient.getProfileById(profileId)).thenReturn(profile)
            PersonalProfile personalProfile = PersonalProfile.builder()
                .userId(userId)
                .firstName(firstName)
                .lastName(lastName)
                .build()
            when(profileClient.getUserProfiles(userId)).thenReturn(List.of(personalProfile))
            CreateReceiveOnlyAccountRequest request = TestFixtures.aReceiveOnlyAccountRequest("Any Name", SiteCurrency.IDR, AccountDetailsType.IndonesianLocal)

        when:
            receiveOnlyAccountService.setReceiveOnlyBankAccountForProfile(profileId, request)

        then:
            def e = thrown(ReceiveOnlyAccountValidationException)
            e.error.fieldValidationErrors[0].path == "profile/data"
            e.error.fieldValidationErrors[0].code == "PROFILE_DATA_MISSING"

        where:
            firstName | lastName
            null      | "Doe"
            "John"    | null
            ""        | "Doe"
            "John"    | ""
    }

}
