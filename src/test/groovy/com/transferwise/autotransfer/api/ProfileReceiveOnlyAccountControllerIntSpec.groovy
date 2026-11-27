package com.transferwise.autotransfer.api

import com.transferwise.account.interfaces.ErrorResponse
import com.transferwise.account.interfaces.v2.Account
import com.transferwise.account.interfaces.v2.AccountDetailsType
import com.transferwise.accountdetails.client.v2.exceptions.AccountDetailsClientV2Exception
import com.transferwise.autotransfer.client.accountdetails.ErrorResponseException
import com.transferwise.autotransfer.config.security.Roles
import com.transferwise.autotransfer.integration.TestFixtures
import com.transferwise.autotransfer.integration.common.BaseControllerSpec
import com.transferwise.autotransfer.integration.common.PersonalProfileTestBuilder
import com.transferwise.autotransfer.model.CreateReceiveOnlyAccountRequest
import com.transferwise.autotransfer.persistence.model.ProfileReceiveOnlyAccount
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.profile.interfaces.Profile
import org.apache.commons.lang.math.RandomUtils
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.test.json.JsonCompareMode

import static org.mockito.ArgumentMatchers.any
import static org.mockito.Mockito.doReturn
import static org.mockito.Mockito.doThrow

class ProfileReceiveOnlyAccountControllerIntSpec extends BaseControllerSpec {

    def "Receive Only Account for profile is set correct"() {
        given:
            def profileId = 1L
            Profile profile = PersonalProfileTestBuilder
                .aPersonalProfile(profileId)
                .withFirstName("first")
                .withLastName("last")
                .build();
            CreateReceiveOnlyAccountRequest request = TestFixtures.aReceiveOnlyAccountRequest("first last", SiteCurrency.HKD, AccountDetailsType.HongKongLocal)
            def account = TestFixtures.anAccount()
            account.currency = SiteCurrency.HKD.name()
            doReturn(account).when(accountDetailsClient).createAccount(any(), any())
            doReturn(profile).when(profileClient).getProfileById(profileId)
        expect:
            webTestClient.post()
                .uri("/v1/receive-only/${profileId}/account")
                .contentType(MediaType.APPLICATION_JSON).body(request)
                .headers(getBackofficeHeaders(Roles.ROLE_SOUTHEAST_ASIA_DEV))
                .exchange()
                .expectStatus().isCreated()
                .expectBody()
                .jsonPath('$.account').exists()
                .jsonPath('$.account.ccy').isEqualTo("HKD")
                .jsonPath('$.account.profileId').isEqualTo(profileId)
    }

    def "Receive Only Account for when ADS throws an error"() {
        given:
            def profileId = 1L
            Profile profile = PersonalProfileTestBuilder
                .aPersonalProfile(profileId)
                .withFirstName("first")
                .withLastName("last")
                .build();
            CreateReceiveOnlyAccountRequest request = TestFixtures.aReceiveOnlyAccountRequest("first last", SiteCurrency.HKD, AccountDetailsType.HongKongLocal)

            def errorResponse = new ErrorResponse(errors: [new ErrorResponse.Error(path: "some-path", code: "some-code")])
            doThrow(new AccountDetailsClientV2Exception(422, "POST", errorResponse)).when(accountDetailsClient).createAccount(any(), any())

            doReturn(profile).when(profileClient).getProfileById(profileId)
        expect:
            webTestClient.post()
                .uri("/v1/receive-only/${profileId}/account")
                .contentType(MediaType.APPLICATION_JSON).body(request)
                .headers(getBackofficeHeaders(Roles.ROLE_SOUTHEAST_ASIA_DEV))
                .exchange()
                .expectStatus().isEqualTo(HttpStatus.UNPROCESSABLE_CONTENT)
                .expectBody()
                .jsonPath('$.error').exists()
                .jsonPath('$.error.fieldValidationErrors[0].path').isEqualTo('some-path')
                .jsonPath('$.error.fieldValidationErrors[0].code').isEqualTo('some-code')
    }

    def "Receive Only Account for non supported currency throw exception"() {
        given:
            def profileId = 1L
            Profile profile = PersonalProfileTestBuilder
                .aPersonalProfile(profileId)
                .withFirstName("first")
                .withLastName("last")
                .build();
            CreateReceiveOnlyAccountRequest request = TestFixtures.aReceiveOnlyAccountRequest("first last", SiteCurrency.USD, AccountDetailsType.HongKongLocal)
            doReturn(TestFixtures.anAccount()).when(accountDetailsClient).createAccount(any(), any())
            doReturn(profile).when(profileClient).getProfileById(profileId)
        expect:
            webTestClient.post()
                .uri("/v1/receive-only/${profileId}/account")
                .contentType(MediaType.APPLICATION_JSON).body(request)
                .headers(getBackofficeHeaders(Roles.ROLE_SOUTHEAST_ASIA_DEV))
                .exchange()
                .expectStatus()
                .is4xxClientError()
                .expectBody()
                .jsonPath('$.error.message')
                .isEqualTo("Cannot handle currency: USD and accountDetailsType: HongKongLocal")
    }

    def "Receive Only Account saving existing recipient"() {
        given:
            def profileId = RandomUtils.nextLong()
            def recipientId = RandomUtils.nextLong()
            def account = new Account(id: recipientId, profileId: profileId, type: AccountDetailsType.HongKongLocal.name(), currency: SiteCurrency.HKD.name())
            doReturn(account).when(accountDetailsClient).getAccount(recipientId)
        expect:
            webTestClient.post()
                .uri("/v1/receive-only/$profileId/account/$recipientId")
                .headers(getBackofficeHeaders(Roles.ROLE_SOUTHEAST_ASIA_DEV))
                .exchange()
                .expectStatus()
                .is2xxSuccessful()
                .expectBody()
                .jsonPath('$.account.ccy').isEqualTo("HKD")
                .jsonPath('$.account.recipientId').isEqualTo(recipientId)
    }

    def "Receive Only Account saving existing recipient belonging to another profile"() {
        given:
            def profileId = RandomUtils.nextLong()
            def recipientId = RandomUtils.nextLong()
            def account = new Account(id: recipientId, profileId: RandomUtils.nextLong(), type: AccountDetailsType.HongKongLocal.name(), currency: SiteCurrency.HKD.name())
            doReturn(account).when(accountDetailsClient).getAccount(recipientId)
        expect:
            webTestClient.post()
                .uri("/v1/receive-only/$profileId/account/$recipientId")
                .headers(getBackofficeHeaders(Roles.ROLE_SOUTHEAST_ASIA_DEV))
                .exchange()
                .expectStatus()
                .is4xxClientError()
    }

    def "Receive only account can be deactivated for profile"() {
        given:
            def profileId = 1L
            def recipientId = 2L
            def account = new Account(id: recipientId, type: AccountDetailsType.HongKongLocal.name())
            doReturn(account).when(accountDetailsClient).getAccount(recipientId)
            profileReceiveOnlyAccountRepository.save(ProfileReceiveOnlyAccount.builder()
                .profileId(profileId)
                .recipientId(recipientId)
                .ccy("HKD")
                .active(true)
                .build())
        expect:
            webTestClient.post()
                .uri("/v1/receive-only/${profileId}/${recipientId}/deactivate")
                .contentType(MediaType.APPLICATION_JSON)
                .headers(getBackofficeHeaders(Roles.ROLE_SOUTHEAST_ASIA_DEV))
                .exchange()
                .expectStatus().isAccepted().expectBody().json("""{
                    "ccy":"HKD",
                    "profileId":1,
                    "recipientId":2,
                    "active":false}""", JsonCompareMode.LENIENT)
    }

    def "Receive only account cannot be found for profile"() {
        given:
            def profileId = 1L
            def recipientId = 2L
            ProfileReceiveOnlyAccount account = profileReceiveOnlyAccountRepository.save(ProfileReceiveOnlyAccount.builder()
                .profileId(profileId)
                .recipientId(1L)
                .ccy("HKD")
                .active(true)
                .build())
        expect:
            webTestClient.post()
                .uri("/v1/receive-only/${profileId}/${recipientId}/deactivate")
                .contentType(MediaType.APPLICATION_JSON)
                .headers(getBackofficeHeaders(Roles.ROLE_SOUTHEAST_ASIA_DEV))
                .exchange()
                .expectStatus()
                .is4xxClientError()
                .expectBody(String.class)
                .isEqualTo("No receive only account found for profileId: 1 and recipientId: 2")
    }

    def "It can get Receive Only Account for profile and currency"() {
        given:
            def profileId = 1L
            def recipientId = 2L
            ProfileReceiveOnlyAccount account = profileReceiveOnlyAccountRepository.save(ProfileReceiveOnlyAccount.builder()
                .profileId(profileId)
                .recipientId(recipientId)
                .ccy("HKD")
                .active(true)
                .build())
        expect:
            webTestClient.get()
                .uri("/v1/receive-only/${profileId}/account").accept(MediaType.APPLICATION_JSON)
                .headers(getBackofficeHeaders(Roles.ROLE_SOUTHEAST_ASIA_DEV))
                .exchange()
                .expectStatus().isOk().expectBody().json("""{
                    "ccy":"HKD",
                    "profileId":1,
                    "recipientId":2,
                    "active":true}""", JsonCompareMode.LENIENT)
    }

    def "It can list all Receive Only Accounts for profile regardless of activeness"() {
        given:
            def profileId = 1L
            [[2L, true], [3L, false], [4L, true]].each { recipientId, active ->
                profileReceiveOnlyAccountRepository.save(ProfileReceiveOnlyAccount.builder()
                    .profileId(profileId)
                    .recipientId(recipientId)
                    .ccy("IDR")
                    .active(active)
                    .build())
            }
            profileReceiveOnlyAccountRepository.save(ProfileReceiveOnlyAccount.builder()
                .profileId(99L)
                .recipientId(5L)
                .ccy("IDR")
                .active(true)
                .build())
        expect:
            webTestClient.get()
                .uri("/v1/receive-only/${profileId}/accounts").accept(MediaType.APPLICATION_JSON)
                .headers(getBackofficeHeaders(Roles.ROLE_SOUTHEAST_ASIA_DEV))
                .exchange()
                .expectStatus().isOk().expectBody().json("""[
                    {"recipientId":2,"active":true},
                    {"recipientId":3,"active":false},
                    {"recipientId":4,"active":true}]""", JsonCompareMode.LENIENT)
    }

    def "It cannot get receive Only active account for profile"() {
        given:
            def profileId = 1L
            def recipientId = 2L
            ProfileReceiveOnlyAccount account = profileReceiveOnlyAccountRepository.save(ProfileReceiveOnlyAccount.builder()
                .profileId(profileId)
                .recipientId(recipientId)
                .ccy("HKD")
                .active(false)
                .build())
        expect:
            webTestClient.get()
                .uri("/v1/receive-only/${profileId}/account").accept(MediaType.APPLICATION_JSON)
                .headers(getBackofficeHeaders(Roles.ROLE_SOUTHEAST_ASIA_DEV))
                .exchange()
                .expectStatus().isNotFound()
    }
}
