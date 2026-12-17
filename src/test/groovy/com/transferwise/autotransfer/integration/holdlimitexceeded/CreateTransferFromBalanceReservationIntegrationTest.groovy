package com.transferwise.autotransfer.integration.holdlimitexceeded

import com.transferwise.autotransfer.client.transfer.TransferClientException
import com.transferwise.autotransfer.factory.AccountFactory
import com.transferwise.autotransfer.factory.BalanceTestFactory
import com.transferwise.autotransfer.factory.QuoteResponseFactory
import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.autotransfer.integration.common.PersonalProfileTestBuilder
import com.transferwise.autotransfer.model.TransferFromBalanceReservationCommand
import com.transferwise.autotransfer.tasks.TaskType
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.autotransfer.model.Transfer
import com.wise.balance.interfaces.vo.MoneyValue
import static org.mockito.ArgumentMatchers.any
import static org.mockito.ArgumentMatchers.eq
import static org.mockito.Mockito.doNothing
import static org.mockito.Mockito.doReturn
import static org.mockito.Mockito.doThrow
import static org.mockito.Mockito.never
import static org.mockito.Mockito.verify

class CreateTransferFromBalanceReservationIntegrationTest extends BaseIntegrationSpec {

    def "createTransferFromBalanceReservation task works correctly"() {
        given:
            def profileId = 11L
            def recipientId = 2L
            def reservationId = 3L
            def amount = BigDecimal.TEN
            def currency = SiteCurrency.MYR
            def profile = PersonalProfileTestBuilder
                .aPersonalProfile(profileId)
                .withCountryIso3Code("mys")
                .build()
            def account = AccountFactory.anAccount(profileId, currency)
            def quoteId = "quote-1"
            def quote = QuoteResponseFactory.aQuoteResponse(quoteId,
                profileId,
                new MoneyValue(BigDecimal.TEN, SiteCurrency.MYR),
                new MoneyValue(BigDecimal.TEN, SiteCurrency.MYR),
                BigDecimal.ZERO)
            def transferId = 1L
            def payinSessionId = "payinSessionId"
            def transfer = Transfer.builder().id(transferId).payinSessionId(payinSessionId).build()
            def withdrawalResponse = BalanceTestFactory.aWithdrawalResponse(amount, currency, reservationId)
        and:
            doReturn(withdrawalResponse).when(balanceClient).getBalanceReservation(eq(reservationId))
            doReturn(account).when(accountDetailsClient).getAccount(eq(recipientId))
            doReturn(profile).when(profileClient).getProfileById(eq(profileId))
            doReturn(quote).when(quoteClient).newQuote(any(), any(), any(), any(), any())
            doReturn(Transfer.builder().id(transferId).build()).when(publicTransferClient).createTransfer(any(), any(), any(), any(), any(), any(), any())
            doReturn(Optional.of(transfer)).when(transferClient).findForFunding(transferId)
            doNothing().when(payinServiceClient).processReservedBalancePayin(eq(profileId), any())
        when:
            testTaskHelper.submitTask(TaskType.TRANSFER_FROM_BALANCE_RESERVATION.name(),
                null,
                new TransferFromBalanceReservationCommand(profileId, recipientId, reservationId))
        and:
             testTaskHelper.waitForTaskToFinish(TaskType.TRANSFER_FROM_BALANCE_RESERVATION.name(), null)
        then:
            noExceptionThrown()
             verify(balanceClient).getBalanceReservation(eq(reservationId)) || true
             verify(accountDetailsClient).getAccount(eq(recipientId)) || true
             verify(profileClient).getProfileById(eq(profileId)) || true
             verify(quoteClient).newQuote(any(), any(), any(), any(), any()) || true
             verify(publicTransferClient).createTransfer(any(), any(), eq(profile.getUserId()), any(), any(), any(), any()) || true
             verify(transferClient).findForFunding(transferId) || true
             verify(payinServiceClient).processReservedBalancePayin(eq(profileId), any()) || true
    }

    def "createTransferFromBalanceReservation task retries correctly when an exception is thrown"() {
        given:
            def profileId = 11L
            def recipientId = 2L
            def reservationId = 3L
            def amount = BigDecimal.TEN
            def currency = SiteCurrency.MYR
            def profile = PersonalProfileTestBuilder
                    .aPersonalProfile(profileId)
                    .withCountryIso3Code("mys")
                    .build()
            def account = AccountFactory.anAccount(profileId, currency)
            def quoteId = "quote-1"
            def quote = QuoteResponseFactory.aQuoteResponse(quoteId,
                    profileId,
                    new MoneyValue(BigDecimal.TEN, SiteCurrency.MYR),
                    new MoneyValue(BigDecimal.TEN, SiteCurrency.MYR),
                    BigDecimal.ZERO)
            def transferId = 1L
            def withdrawalResponse = BalanceTestFactory.aWithdrawalResponse(amount, currency, reservationId)
        and:
            doReturn(withdrawalResponse).when(balanceClient).getBalanceReservation(eq(reservationId))
            doReturn(account).when(accountDetailsClient).getAccount(eq(recipientId))
            doReturn(profile).when(profileClient).getProfileById(eq(profileId))
            doReturn(quote).when(quoteClient).newQuote(any(), any(), any(), any(), any())
            doReturn(Transfer.builder().id(transferId).build()).when(publicTransferClient).createTransfer(any(), any(), any(), any(), any(), any(), any())
            doThrow(new TransferClientException(new RuntimeException("test exception"))).when(transferClient).findForFunding(transferId)
        when:
            testTaskHelper.submitTask(TaskType.TRANSFER_FROM_BALANCE_RESERVATION.name(),
                    null,
                    new TransferFromBalanceReservationCommand(profileId, recipientId, reservationId))
        and:
            testTaskHelper.waitForTaskToRetry(TaskType.TRANSFER_FROM_BALANCE_RESERVATION.name(), null, 5)
        then:
            verify(balanceClient).getBalanceReservation(eq(reservationId)) || true
            verify(accountDetailsClient).getAccount(eq(recipientId)) || true
            verify(profileClient).getProfileById(eq(profileId)) || true
            verify(quoteClient).newQuote(any(), any(), any(), any(), any()) || true
            verify(publicTransferClient).createTransfer(any(), any(), eq(profile.getUserId()), any(), any(), any(), any()) || true
            verify(transferClient).findForFunding(transferId) || true
            verify(payinServiceClient, never()).processReservedBalancePayin(eq(profileId), any()) || true
    }
}
