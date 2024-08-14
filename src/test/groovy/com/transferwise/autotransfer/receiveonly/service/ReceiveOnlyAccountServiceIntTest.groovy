package com.transferwise.autotransfer.receiveonly.service

import com.transferwise.account.interfaces.v2.AccountDetailsType
import com.transferwise.autotransfer.integration.TestFixtures
import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.autotransfer.integration.common.PersonalProfileTestBuilder
import com.transferwise.autotransfer.model.CreateReceiveOnlyAccountRequest
import com.transferwise.autotransfer.persistence.model.ProfileReceiveOnlyAccount
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.profile.interfaces.Profile
import org.springframework.beans.factory.annotation.Autowired
import spock.lang.Unroll

import static org.mockito.ArgumentMatchers.any
import static org.mockito.Mockito.doReturn

class ReceiveOnlyAccountServiceIntTest  extends BaseIntegrationSpec {

    @Autowired
    ReceiveOnlyAccountService receiveOnlyAccountService;

    def "test account can be saved"() {
        given:
            Long profileId = 1L
            Profile profile = PersonalProfileTestBuilder
                .aPersonalProfile(profileId)
                .withFirstName("first")
                .withLastName("last")
                .build();
            doReturn(TestFixtures.anAccount()).when(accountDetailsClient).createAccount(any())
            doReturn(profile).when(profileClient).getProfileById(profileId)
            CreateReceiveOnlyAccountRequest request = TestFixtures.aReceiveOnlyAccountRequest("first last", SiteCurrency.HKD, AccountDetailsType.HongKongLocal)
        when: "account is saved successfully"
            ProfileReceiveOnlyAccount receiveOnlyAccount = receiveOnlyAccountService
                .setReceiveOnlyBankAccountForProfile(profile.getId(), request)
        then:
            receiveOnlyAccount != null
            receiveOnlyAccount.getActive() == true
            receiveOnlyAccount.getRecipientId() == TestFixtures.TEST_RECIPIENT_ID
            receiveOnlyAccount.getProfileId() == profileId
            receiveOnlyAccount.getCcy() == SiteCurrency.HKD.name()
        when: "active account for profile and currency is retrieved successfully"
            receiveOnlyAccount = receiveOnlyAccountService.getReceiveOnlyBankAccountMappingForProfile(profileId).orElse(null)
        then:
            receiveOnlyAccount != null
            receiveOnlyAccount.getActive() == true
            receiveOnlyAccount.getRecipientId() == TestFixtures.TEST_RECIPIENT_ID
        when: "account is deactivated successfully"
            receiveOnlyAccount = receiveOnlyAccountService.deactivateReceiveOnlyBankAccountMappingForProfile(profileId, TestFixtures.TEST_RECIPIENT_ID)
        then:
            receiveOnlyAccount != null
            receiveOnlyAccount.getActive() == false
            receiveOnlyAccount.getRecipientId() == TestFixtures.TEST_RECIPIENT_ID
            receiveOnlyAccount.getProfileId() == profileId
        when: "not account for profile and currency is present"
            receiveOnlyAccount = receiveOnlyAccountService.getReceiveOnlyBankAccountMappingForProfile(profileId).orElse(null)
        then:
            receiveOnlyAccount == null
    }

    @Unroll
    def "test account cannot be saved"() {
        given:
            Long profileId = 1L
            Profile profile = PersonalProfileTestBuilder
                .aPersonalProfile(profileId)
                .withFirstName("first")
                .withLastName("last")
                .build();
            doReturn(TestFixtures.anAccount()).when(accountDetailsClient).createAccount(any())
            doReturn(profile).when(profileClient).getProfileById(profileId)
            CreateReceiveOnlyAccountRequest request = TestFixtures.aReceiveOnlyAccountRequest(name, currency, accountDetailsType)
        when:
            ProfileReceiveOnlyAccount receiveOnlyAccount = receiveOnlyAccountService
                .setReceiveOnlyBankAccountForProfile(profile.getId(), request);
        then:
            IllegalArgumentException e = thrown(IllegalArgumentException)
            e.message == errorMessage
        where:
            name         | currency         | accountDetailsType               | errorMessage
            "some name"  | SiteCurrency.HKD | AccountDetailsType.HongKongLocal | "Name does not match profile name"
            "first last" | SiteCurrency.USD | AccountDetailsType.HongKongLocal | "Cannot handle currency: USD and accountDetailsType: HongKongLocal"
            "first last" | SiteCurrency.HKD | AccountDetailsType.HongKongFps   | "Cannot handle currency: HKD and accountDetailsType: HongKongFps"
    }

    @Unroll
    def "test account cannot be saved for hdk with missing bankCode or accountNumber"() {
        given:
            Long profileId = 1L
            Profile profile = PersonalProfileTestBuilder
                .aPersonalProfile(profileId)
                .withFirstName("first")
                .withLastName("last")
                .build();
            doReturn(TestFixtures.anAccount()).when(accountDetailsClient).createAccount(any())
            doReturn(profile).when(profileClient).getProfileById(profileId)
            CreateReceiveOnlyAccountRequest request = TestFixtures.aReceiveOnlyAccountRequest("first last", SiteCurrency.HKD, AccountDetailsType.HongKongLocal)
            request.setDetails(details)
        when:
            ProfileReceiveOnlyAccount receiveOnlyAccount = receiveOnlyAccountService
                .setReceiveOnlyBankAccountForProfile(profile.getId(), request);
        then:
            IllegalArgumentException e = thrown(IllegalArgumentException)
            e.message == errorMessage
        where:
            details                              | errorMessage
            Map.of("accountNumber", "123456789") | "Bank code is required for HongKongLocal"
            Map.of("bankCode", "1234")           | "Account number is required for HongKongLocal"
    }

    def "two active receive only accounts are not allowed for the same profile"() {
        given:
            Long profileId = 1L
            Profile profile = PersonalProfileTestBuilder
                .aPersonalProfile(profileId)
                .withFirstName("first")
                .withLastName("last")
                .build();
            doReturn(TestFixtures.anAccount()).when(accountDetailsClient).createAccount(any())
            doReturn(profile).when(profileClient).getProfileById(profileId)
            CreateReceiveOnlyAccountRequest request = TestFixtures.aReceiveOnlyAccountRequest("first last", SiteCurrency.HKD, AccountDetailsType.HongKongLocal)
        when: "first attempt is save successfully"
            ProfileReceiveOnlyAccount receiveOnlyAccount = receiveOnlyAccountService
                .setReceiveOnlyBankAccountForProfile(profile.getId(), request);
        then:
            receiveOnlyAccount != null
            receiveOnlyAccount.getActive() == true
            receiveOnlyAccount.getRecipientId() == TestFixtures.TEST_RECIPIENT_ID
            receiveOnlyAccount.getProfileId() == profileId
            receiveOnlyAccount.getCcy() == SiteCurrency.HKD.name()
        when:
            receiveOnlyAccountService.setReceiveOnlyBankAccountForProfile(profile.getId(), request);
        then: "exception is thrown for second one"
            IllegalArgumentException e = thrown(IllegalArgumentException)
            e.message == "Active receive only account already exists for profileId: 1 with currency HKD and recipientId: 2000"
    }
}
