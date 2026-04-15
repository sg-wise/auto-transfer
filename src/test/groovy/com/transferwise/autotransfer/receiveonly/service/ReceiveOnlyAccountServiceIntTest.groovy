package com.transferwise.autotransfer.receiveonly.service

import com.transferwise.account.interfaces.ErrorResponse
import com.transferwise.account.interfaces.v2.Account
import com.transferwise.account.interfaces.v2.AccountDetailsType
import com.transferwise.accountdetails.client.v2.exceptions.AccountDetailsClientV2Exception
import com.transferwise.autotransfer.integration.TestFixtures
import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.autotransfer.integration.common.PersonalProfileTestBuilder
import com.transferwise.autotransfer.model.CreateReceiveOnlyAccountRequest
import com.transferwise.autotransfer.persistence.model.ProfileReceiveOnlyAccount
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.profile.interfaces.Profile
import org.apache.commons.lang.math.RandomUtils
import org.springframework.beans.factory.annotation.Autowired
import spock.lang.Unroll

import static org.mockito.ArgumentMatchers.any
import static org.mockito.Mockito.doReturn
import static org.mockito.Mockito.doThrow

class ReceiveOnlyAccountServiceIntTest  extends BaseIntegrationSpec {

    @Autowired
    ReceiveOnlyAccountService receiveOnlyAccountService;

    def "test saving an existing account"() {
        given:
            Long profileId = RandomUtils.nextLong()
            Long recipientId = RandomUtils.nextLong()
            def account = new Account(
                id: recipientId,
                profileId: profileId,
                type: AccountDetailsType.HongKongLocal.name(),
                currency: SiteCurrency.HKD.name(),
            )
            doReturn(account).when(accountDetailsClient).getAccount(account.id)
        when:
            def receiveOnlyAccount = receiveOnlyAccountService.setReceiveOnlyBankAccountForProfile(profileId, account.id)
        then:
            receiveOnlyAccount.profileId == profileId
            receiveOnlyAccount.recipientId == account.id
        when:
            def receiveOnlyAccountOptional = receiveOnlyAccountService.getReceiveOnlyBankAccountMappingForProfile(profileId)
        then:
            receiveOnlyAccountOptional.isPresent()
            receiveOnlyAccountOptional.get().profileId == profileId
            receiveOnlyAccountOptional.get().recipientId == account.id
        when: "saving again should fail"
            receiveOnlyAccountService.setReceiveOnlyBankAccountForProfile(profileId, account.id)
        then:
            IllegalArgumentException e = thrown(IllegalArgumentException)
            e.message == "Active receive only account already exists for profileId: $profileId with currency HKD and recipientId: $recipientId"
    }

    def "test saving an existing account belonging to another profile"() {
        given:
            Long profileId = RandomUtils.nextLong()
            Long recipientId = RandomUtils.nextLong()
            def account = new Account(
                id: recipientId,
                profileId: RandomUtils.nextLong(),
                type: AccountDetailsType.HongKongLocal.name(),
                currency: SiteCurrency.HKD.name(),
            )
            doReturn(account).when(accountDetailsClient).getAccount(account.id)
        when:
            receiveOnlyAccountService.setReceiveOnlyBankAccountForProfile(profileId, account.id)
        then:
            IllegalArgumentException e = thrown(IllegalArgumentException)
            e.message == "Account does not belong to profileId: $profileId"
    }

    def "test account can be saved"() {
        given:
            Long profileId = 1L
            Profile profile = PersonalProfileTestBuilder
                .aPersonalProfile(profileId)
                .withFirstName("first")
                .withLastName("last")
                .build();
            Account account = TestFixtures.anAccount()
            account.type = AccountDetailsType.HongKongLocal.name()
            account.currency = SiteCurrency.HKD.name()
            doReturn(account).when(accountDetailsClient).createAccount(any(), any())
            doReturn(account).when(accountDetailsClient).getAccount(account.id)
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

    def "test reviving an existing recipient"() {
        given:
            Long profileId = 1L
            Profile profile = PersonalProfileTestBuilder
                .aPersonalProfile(profileId)
                .withFirstName("first")
                .withLastName("last")
                .build();
            Account account = TestFixtures.anAccount()
            account.type = AccountDetailsType.HongKongLocal.name()
            account.currency = SiteCurrency.HKD.name()
            doReturn(account).when(accountDetailsClient).createAccount(any(), any())
            doReturn(account).when(accountDetailsClient).getAccount(account.id)
            doReturn(profile).when(profileClient).getProfileById(profileId)
            CreateReceiveOnlyAccountRequest request = TestFixtures.aReceiveOnlyAccountRequest("first last", SiteCurrency.HKD, AccountDetailsType.HongKongLocal)
        and: "account is saved successfully"
            receiveOnlyAccountService.setReceiveOnlyBankAccountForProfile(profile.getId(), request)
        when: "deactivate that account"
            receiveOnlyAccountService.deactivateReceiveOnlyBankAccountMappingForProfile(profileId, TestFixtures.TEST_RECIPIENT_ID)
        then: "the profile has no active recipient"
            receiveOnlyAccountService.getReceiveOnlyBankAccountMappingForProfile(profileId).isEmpty()
        when: "saving the same account again"
            def response = receiveOnlyAccountService.setReceiveOnlyBankAccountForProfile(profileId, request)
        then: "the account is saved successfully"
            response.recipientId == account.id
        and:
            receiveOnlyAccountService.getReceiveOnlyBankAccountMappingForProfile(profileId).isPresent()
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
            doReturn(TestFixtures.anAccount()).when(accountDetailsClient).createAccount(any(), any())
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
            "first last" | SiteCurrency.USD | AccountDetailsType.HongKongLocal | "Cannot handle currency: USD and accountDetailsType: HongKongLocal"
            "first last" | SiteCurrency.HKD | AccountDetailsType.HongKongFps   | "Cannot handle currency: HKD and accountDetailsType: HongKongFps"
    }

    def "ADS errors when creating account are re-surfaced"() {
        given:
            Long profileId = 1L
            Profile profile = PersonalProfileTestBuilder
                .aPersonalProfile(profileId)
                .withFirstName("first")
                .withLastName("last")
                .build()
            doReturn(profile).when(profileClient).getProfileById(profileId)
            CreateReceiveOnlyAccountRequest request = TestFixtures.aReceiveOnlyAccountRequest("first last", SiteCurrency.HKD, AccountDetailsType.HongKongLocal)
        and: "ADS returns an error"
            def errorResponse = new ErrorResponse(errors: [
                new ErrorResponse.Error(path: "some-path", code: "some-code"),
            ])
            doThrow(new AccountDetailsClientV2Exception(422, "POST", errorResponse)).when(accountDetailsClient).createAccount(any(), any())
        when:
            receiveOnlyAccountService.setReceiveOnlyBankAccountForProfile(profile.getId(), request);
        then:
            def e = thrown(ReceiveOnlyAccountValidationException)
            e.error.fieldValidationErrors[0].path == "some-path"
            e.error.fieldValidationErrors[0].code == "some-code"
    }

    def "two active receive only accounts are not allowed for the same profile"() {
        given:
            Long profileId = 1L
            Profile profile = PersonalProfileTestBuilder
                .aPersonalProfile(profileId)
                .withFirstName("first")
                .withLastName("last")
                .build();
            def account = TestFixtures.anAccount()
            account.currency = SiteCurrency.HKD.name()
            doReturn(account).when(accountDetailsClient).createAccount(any(), any())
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
