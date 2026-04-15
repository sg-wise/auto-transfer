package com.transferwise.autotransfer.receiveonly.service.hkd

import com.transferwise.account.interfaces.v2.Account
import com.transferwise.account.interfaces.v2.AccountDetailsType
import com.transferwise.autotransfer.integration.TestFixtures
import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.autotransfer.model.CreateReceiveOnlyAccountRequest
import com.transferwise.autotransfer.receiveonly.service.PieceOfEvidenceStateChangePublisher
import com.transferwise.autotransfer.receiveonly.service.ReceiveOnlyAccountService
import com.transferwise.autotransfer.receiveonly.service.ReceiveOnlyAccountValidationException
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.profile.interfaces.BusinessProfile
import com.transferwise.profile.interfaces.Profile
import com.transferwise.verification.evidence.client.api.PieceOfEvidenceState
import com.transferwise.verification.evidence.client.api.PieceOfEvidenceType
import com.transferwise.verification.evidence.client.api.event.PieceOfEvidenceStateChangeEvent
import org.apache.commons.lang.math.RandomUtils
import org.springframework.beans.factory.annotation.Autowired

import static org.awaitility.Awaitility.await
import static org.mockito.ArgumentMatchers.any
import static org.mockito.Mockito.when

class HkdReceiveOnlyAccountServiceIntTest extends BaseIntegrationSpec {

    @Autowired
    ReceiveOnlyAccountService receiveOnlyAccountService;

    def "PieceOfEvidenceStateChange events published when account is created or deactivated"() {
        given: "Profile"
            Long profileId = RandomUtils.nextLong()
            Profile profile = new BusinessProfile(id: profileId, businessName: "My Business")
            when(profileClient.getProfileById(profileId)).thenReturn(profile)

        and: "Recipient account"
            Long recipientId = RandomUtils.nextLong()
            Account account = new Account(id: recipientId, type: AccountDetailsType.HongKongLocal.name(), currency: SiteCurrency.HKD.name())
            when(accountDetailsClient.createAccount(any(), any())).thenReturn(account)
            when(accountDetailsClient.getAccount(recipientId)).thenReturn(account)

        and: "Request object"
            CreateReceiveOnlyAccountRequest request = TestFixtures.aReceiveOnlyAccountRequest("My Business", SiteCurrency.HKD, AccountDetailsType.HongKongLocal)

        when: "Creating the bank account mapping"
            def response = receiveOnlyAccountService.setReceiveOnlyBankAccountForProfile(profileId, request);

        then: "PieceOfEvidenceStateChange event is published for HONG_KONG_RECEIVE_BANK_ACCOUNT"
            await().until {
                def events = tkmsSentMessagesCollector.getSentJsonMessages(
                    PieceOfEvidenceStateChangePublisher.IN_PIECE_OF_EVIDENCE_STATE_CHANGE_TOPIC,
                    PieceOfEvidenceStateChangeEvent.class
                )
                return events.any { it.profileId == profileId && it.type == PieceOfEvidenceType.HONG_KONG_RECEIVE_BANK_ACCOUNT && it.state == PieceOfEvidenceState.VERIFIED }
            }

        when: "Deactivating the bank account mapping"
            receiveOnlyAccountService.deactivateReceiveOnlyBankAccountMappingForProfile(profileId, response.getRecipientId())

        then: "PieceOfEvidenceStateChange event is published again"
            await().until {
                def events = tkmsSentMessagesCollector.getSentJsonMessages(
                    PieceOfEvidenceStateChangePublisher.IN_PIECE_OF_EVIDENCE_STATE_CHANGE_TOPIC,
                    PieceOfEvidenceStateChangeEvent.class
                )
                return events.any { it.profileId == profileId && it.type == PieceOfEvidenceType.HONG_KONG_RECEIVE_BANK_ACCOUNT && it.state == PieceOfEvidenceState.NO_DATA }
            }
    }

    def "PieceOfEvidenceStateChange events published when an existing recipient is set"() {
        given: "Profile"
            Long profileId = RandomUtils.nextLong()
            Profile profile = new BusinessProfile(id: profileId, businessName: "My Business")
            when(profileClient.getProfileById(profileId)).thenReturn(profile)

        and: "Recipient account"
            Long recipientId = RandomUtils.nextLong()
            Account account = new Account(id: recipientId, profileId: profileId, type: AccountDetailsType.HongKongLocal.name(), currency: SiteCurrency.HKD.name())
            when(accountDetailsClient.getAccount(recipientId)).thenReturn(account)

        when: "Creating the bank account mapping"
            def response = receiveOnlyAccountService.setReceiveOnlyBankAccountForProfile(profileId, recipientId);

        then: "PieceOfEvidenceStateChange event is published for HONG_KONG_RECEIVE_BANK_ACCOUNT"
            await().until {
                def events = tkmsSentMessagesCollector.getSentJsonMessages(
                    PieceOfEvidenceStateChangePublisher.IN_PIECE_OF_EVIDENCE_STATE_CHANGE_TOPIC,
                    PieceOfEvidenceStateChangeEvent.class
                )
                return events.any { it.profileId == profileId && it.type == PieceOfEvidenceType.HONG_KONG_RECEIVE_BANK_ACCOUNT && it.state == PieceOfEvidenceState.VERIFIED }
            }

        when: "Deactivating the bank account mapping"
            receiveOnlyAccountService.deactivateReceiveOnlyBankAccountMappingForProfile(profileId, response.getRecipientId())

        then: "PieceOfEvidenceStateChange event is published again"
            await().until {
                def events = tkmsSentMessagesCollector.getSentJsonMessages(
                    PieceOfEvidenceStateChangePublisher.IN_PIECE_OF_EVIDENCE_STATE_CHANGE_TOPIC,
                    PieceOfEvidenceStateChangeEvent.class
                )
                return events.any { it.profileId == profileId && it.type == PieceOfEvidenceType.HONG_KONG_RECEIVE_BANK_ACCOUNT && it.state == PieceOfEvidenceState.NO_DATA }
            }
    }

    def "name mismatch"() {
        given:
            Long profileId = RandomUtils.nextLong()
            Profile profile = new BusinessProfile(id: profileId, businessName: "My Business")

            when(accountDetailsClient.createAccount(any(), any())).thenReturn(TestFixtures.anAccount())
            when(profileClient.getProfileById(profileId)).thenReturn(profile)
            CreateReceiveOnlyAccountRequest request = TestFixtures.aReceiveOnlyAccountRequest("Another Business", SiteCurrency.HKD, AccountDetailsType.HongKongLocal)
        when:
            receiveOnlyAccountService.setReceiveOnlyBankAccountForProfile(profileId, request);
        then:
            def e = thrown(ReceiveOnlyAccountValidationException)
        and:
            e.error.fieldValidationErrors[0].path == ReceiveOnlyHkdAccountDetailsHandler.NAME_PATH
            e.error.fieldValidationErrors[0].code == ReceiveOnlyHkdAccountDetailsHandler.NAME_MISMATCH_CODE
    }

}
