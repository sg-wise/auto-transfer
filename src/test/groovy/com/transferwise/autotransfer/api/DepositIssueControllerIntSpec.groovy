package com.transferwise.autotransfer.api

import com.transferwise.account.interfaces.v2.Account
import com.transferwise.autotransfer.client.quote.QuoteClient
import com.transferwise.autotransfer.config.security.Roles
import com.transferwise.autotransfer.config.security.Services
import com.transferwise.autotransfer.factory.AddressFactory
import com.transferwise.autotransfer.factory.EventFactory
import com.transferwise.autotransfer.factory.ProfileFactory
import com.transferwise.autotransfer.integration.common.BaseControllerSpec
import com.transferwise.autotransfer.service.messaging.domain.actor.Actor
import com.transferwise.common.domain.Country
import com.transferwise.kycp.interfaces.DeactivationState
import com.transferwise.kycp.interfaces.DeactivationUserStateV2
import com.transferwise.ninjas.interfaces.TagDto
import com.transferwise.publictransfer.api.PublicTransferDto
import org.apache.commons.lang3.RandomStringUtils
import reactor.core.publisher.Mono
import spock.lang.Shared
import spock.lang.Unroll

import java.sql.Timestamp

import static org.mockito.ArgumentMatchers.any
import static org.mockito.ArgumentMatchers.anyLong
import static org.mockito.ArgumentMatchers.eq
import static org.mockito.Mockito.doNothing
import static org.mockito.Mockito.doReturn
import static org.mockito.Mockito.doThrow
import static org.mockito.Mockito.never
import static org.mockito.Mockito.times
import static org.mockito.Mockito.verify
import static org.springframework.http.HttpStatus.FORBIDDEN
import static org.springframework.http.HttpStatus.OK

class DepositIssueControllerIntSpec extends BaseControllerSpec {

    @Shared
    def depositIssueEvent = EventFactory.DepositIssueFoundEventBuilder.aDepositIssueFoundEventNoOrderManual().build()

    @Shared
    def depositIssueEventParams = EventFactory.DepositIssueFoundEventParamsFactory.create(depositIssueEvent, false)

    def "submitDepositIssue endpoint processes issue for actors with correct roles"() {
        given:
            def depositActor = new Actor(Actor.ActorType.BACKOFFICE_UUID, "foo", 1234L)
            doNothing().when(depositIssueTransferPipeline).process(any(), anyLong(), eq(depositActor))
        expect:
            webTestClient.post()
                .uri("/deposit-issues/").bodyValue(depositIssueEventParams)
                .headers(getBackofficeHeaders(Roles.ROLE_TRANSFER_DEPOSIT_ISSUE_EDIT))
                .exchange()
                .expectStatus().isOk()
                .expectBody(String.class).isEqualTo("Transfer created successfully")
            verify(depositIssueTransferPipeline, times(1)).process(any(), anyLong(), eq(depositActor))
    }

    def "submitDepositIssue endpoint processes issue for service actors with correct roles"() {
        given:
            doNothing().when(depositIssueTransferPipeline).process(any(), anyLong(), any())
        expect:
            webTestClient.post()
                .uri("/deposit-issues/").bodyValue(depositIssueEventParams)
                .headers(spiffeAuthMocking.headersFor(Services.SELF_SERVICE).rest())
                .exchange()
                .expectStatus().isOk()
                .expectBody(String.class).isEqualTo("Transfer created successfully")
            verify(depositIssueTransferPipeline, times(1)).process(any(), anyLong(), any())
    }

    def "submitDepositIssue endpoint does not process issue if profile has problematic tags"() {
        given:
            def profile = ProfileFactory.aProfileWithProperties([id: depositIssueEvent.getSenderProfileId(), address: AddressFactory.anAddress(Country.US)])
            def problematicTags = [ new TagDto(name: "problematic-ach-nsf-loss") ]
            doReturn(profile).when(profileClient).getProfileById(depositIssueEvent.getSenderProfileId())
            doReturn(problematicTags).when(ninjasClient).getUserTags(profile.getUserId())
        expect:
            webTestClient.post()
                .uri("/deposit-issues/").bodyValue(depositIssueEventParams)
                .headers(getBackofficeHeaders(Roles.ROLE_TRANSFER_DEPOSIT_ISSUE_EDIT))
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody().jsonPath('message').isEqualTo("This customer has problematic tags.")
            verify(depositIssueTransferPipeline, times(1)).process(any(), anyLong(), any())
    }

    def "submitDepositIssue endpoint processes issue if profile has problematic tags but the event has override tag"() {
        given:
            def profile = ProfileFactory.aProfileWithProperties([id: depositIssueEvent.getSenderProfileId(), address: AddressFactory.anAddress(Country.US)])
            def problematicTags = [ new TagDto(name: "problematic-ach-nsf-loss") ]
            def deactivationUserState = Mono.just(new DeactivationUserStateV2(
                134L,
                DeactivationState.ACTIVE,
                "decision",
                new Timestamp(new Date().time),
                false,
                null
            ))
            def recipient = new Account(id: RandomStringUtils.randomNumeric(10).toLong(), profileId: profile.getId())
            def quote = new QuoteClient.QuoteResponse(id: RandomStringUtils.randomNumeric(10), profile: profile.getId())
            def publicTransferDto = new PublicTransferDto(id: RandomStringUtils.randomNumeric(10).toLong())
            depositIssueEventParams.setLinkAsLossRefund(true)
            doReturn(profile).when(profileClient).getProfileById(depositIssueEvent.getSenderProfileId())
            doReturn(problematicTags).when(ninjasClient).getUserTags(profile.getUserId())
            doReturn(deactivationUserState).when(deactivationClient).getUserStateV2(profile.getUserId())
            doReturn(recipient).when(accountDetailsClient).createEmptyAccount(any())
            doReturn(quote).when(quoteClient).newQuoteWithRecipient(any(), any(), any(), eq(profile), any(), any(), any())
            doReturn(publicTransferDto).when(publicTransferClient).createTransfer(any(), any())
        expect:
            webTestClient.post()
                .uri("/deposit-issues/").bodyValue(depositIssueEventParams)
                .headers(getBackofficeHeaders(Roles.ROLE_TRANSFER_DEPOSIT_ISSUE_EDIT))
                .exchange()
                .expectStatus().isOk()
                .expectBody(String.class).isEqualTo("Transfer created successfully")
            verify(depositIssueTransferPipeline, times(1)).process(any(), anyLong(), any())
    }

    def "submitDepositIssue endpoint does not process issue for user with incorrect role"() {
        expect:
            webTestClient.post()
                .uri("/deposit-issues/").bodyValue(depositIssueEventParams)
                .headers(getBackofficeHeaders(Roles.ROLE_SOUTH_ASIA_DEV))
                .exchange()
                .expectStatus().isForbidden()
            verify(depositIssueTransferPipeline, never()).process(any(), anyLong(), any())
    }

    def "submitDepositIssue endpoint includes error message"() {
        given:
            doThrow(new RuntimeException("Oh noes")).when(depositIssueTransferPipeline).process(any(), anyLong(), any())

        expect:
            webTestClient.post()
                .uri("/deposit-issues/").bodyValue(depositIssueEventParams)
                .headers(getBackofficeHeaders(Roles.ROLE_TRANSFER_DEPOSIT_ISSUE_EDIT))
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody().jsonPath('message').isEqualTo("Oh noes")
    }

    def "eligibility check on DepositIssue endpoint processes issue for actors with correct roles"() {
        given:
            doNothing().when(depositIssueTransferPipeline).eligibleBalanceRecipientForAutoTransfer(any())
        expect:
            webTestClient.post()
                    .uri("/deposit-issues/eligible").bodyValue(depositIssueEventParams)
                    .headers(spiffeAuthMocking.headersFor(Services.SELF_SERVICE).rest())
                    .exchange()
                    .expectStatus().isOk()
                    .expectBody(String.class).isEqualTo("Profile is eligible for auto transfer with balance")
    }

    def "eligibility check  endpoint includes error message"() {
        given:
            doThrow(new RuntimeException("no active balance for this profile and currency")).when(depositIssueTransferPipeline).eligibleBalanceRecipientForAutoTransfer(any())

        expect:
            webTestClient.post()
                    .uri("/deposit-issues/eligible").bodyValue(depositIssueEventParams)
                    .headers(spiffeAuthMocking.headersFor(Services.LINKING).rest())
                    .exchange()
                    .expectStatus().isBadRequest()
                    .expectBody().jsonPath('message').isEqualTo("no active balance for this profile and currency")
    }

    @Unroll
    def "/deposit-issues/eligible auth works as expected"() {
        given:
            doNothing().when(depositIssueTransferPipeline).eligibleBalanceRecipientForAutoTransfer(any())
            def auth
            if (role) {
                auth = getBackofficeHeaders(role)
            } else if (spiffeService) {
                auth = spiffeAuthMocking.headersFor(spiffeService).rest()
            } else {
                auth = spiffeAuthMocking.headersFor(Services.LINKING).rest()
            }
        expect:
            webTestClient.post()
                    .uri("/deposit-issues/eligible").bodyValue(depositIssueEvent)
                    .headers(auth)
                    .exchange()
                    .expectStatus()
                    .isEqualTo(expectedStatusCode)
        where:
            role                  |     spiffeService           | expectedStatusCode
            "ROLE_BACS_OPS"       |     null                    | FORBIDDEN
            null                  |     Services.LINKING        | OK
            null                  |     Services.SELF_SERVICE   | OK
            null                  |     Services.ASIA_GATEWAY   | FORBIDDEN
    }
}
