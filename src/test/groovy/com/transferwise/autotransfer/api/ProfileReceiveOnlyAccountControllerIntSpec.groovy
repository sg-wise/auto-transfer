package com.transferwise.autotransfer.api

import com.transferwise.account.interfaces.v2.AccountDetailsType
import com.transferwise.autotransfer.config.security.Roles
import com.transferwise.autotransfer.integration.TestFixtures
import com.transferwise.autotransfer.integration.common.BaseControllerSpec
import com.transferwise.autotransfer.integration.common.PersonalProfileTestBuilder
import com.transferwise.autotransfer.model.CreateReceiveOnlyAccountRequest
import com.transferwise.autotransfer.persistence.model.ProfileReceiveOnlyAccount
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.profile.interfaces.Profile
import org.springframework.http.MediaType

import static org.mockito.ArgumentMatchers.any
import static org.mockito.Mockito.doReturn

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
            doReturn(TestFixtures.anAccount()).when(accountDetailsClient).createAccount(any())
            doReturn(profile).when(profileClient).getProfileById(profileId)
        expect:
            webTestClient.post()
                .uri("/v1/receive-only/${profileId}/account")
                .contentType(MediaType.APPLICATION_JSON).bodyValue(request)
                .headers(getBackofficeHeaders(Roles.ROLE_SOUTHEAST_ASIA_DEV))
                .exchange()
                .expectStatus().isCreated()
    }

    def "Receive Only Account for non supported currency throw exception "() {
        given:
            def profileId = 1L
            Profile profile = PersonalProfileTestBuilder
                .aPersonalProfile(profileId)
                .withFirstName("first")
                .withLastName("last")
                .build();
            CreateReceiveOnlyAccountRequest request = TestFixtures.aReceiveOnlyAccountRequest("first last", SiteCurrency.USD, AccountDetailsType.HongKongLocal)
            doReturn(TestFixtures.anAccount()).when(accountDetailsClient).createAccount(any())
            doReturn(profile).when(profileClient).getProfileById(profileId)
        expect:
            webTestClient.post()
                .uri("/v1/receive-only/${profileId}/account")
                .contentType(MediaType.APPLICATION_JSON).bodyValue(request)
                .headers(getBackofficeHeaders(Roles.ROLE_SOUTHEAST_ASIA_DEV))
                .exchange()
                .expectStatus()
                .is4xxClientError()
                .expectBody(String.class)
                .isEqualTo("Cannot handle currency: USD and accountDetailsType: HongKongLocal")
    }

    def "Receive only account can be deactivated for profile"() {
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
            webTestClient.post()
                .uri("/v1/receive-only/${profileId}/${recipientId}/deactivate")
                .contentType(MediaType.APPLICATION_JSON)
                .headers(getBackofficeHeaders(Roles.ROLE_SOUTHEAST_ASIA_DEV))
                .exchange()
                .expectStatus().isAccepted().expectBody().json("""{
                    "ccy":"HKD",
                    "profileId":1,
                    "recipientId":2,
                    "active":false}""", false)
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
                    "active":true}""", false)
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
