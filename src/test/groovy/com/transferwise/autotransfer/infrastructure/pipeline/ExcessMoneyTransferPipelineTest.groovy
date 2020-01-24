package com.transferwise.autotransfer.infrastructure.pipeline

import com.transferwise.account.interfaces.v2.Account
import com.transferwise.autotransfer.client.accountDetails.RestAccountDetailsClient
import com.transferwise.autotransfer.client.asiagateway.ExcessMoneyAccountModel
import com.transferwise.autotransfer.client.payin.RestPayinServiceClient
import com.transferwise.autotransfer.client.profile.FakeProfileClient
import com.transferwise.autotransfer.client.quote.FakeQuoteClient
import com.transferwise.autotransfer.client.quote.QuoteClient
import com.transferwise.autotransfer.client.transfer.RestTransferClient
import com.transferwise.autotransfer.factory.EventFactory
import com.transferwise.autotransfer.infrastructure.service.ExcessMoneyTransferService
import com.transferwise.autotransfer.model.ExcessMoneyTransfer
import com.transferwise.autotransfer.service.messaging.notification.NotificationService
import com.transferwise.balance.api.event.DepositEvent
import com.transferwise.balance.api.vo.MoneyValue
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.profile.interfaces.Profile
import spock.lang.Specification

class ExcessMoneyTransferPipelineTest extends Specification {

    ExcessMoneyTransferPipeline excessMoneyTransferPipeline

    def setup() {
        excessMoneyTransferPipeline = new ExcessMoneyTransferPipeline()
        excessMoneyTransferPipeline.excessMoneyTransferService = Mock(ExcessMoneyTransferService)
        excessMoneyTransferPipeline.notificationService = Mock(NotificationService)
        excessMoneyTransferPipeline.accountDetailsClient = Mock(RestAccountDetailsClient)
        excessMoneyTransferPipeline.quoteClient = Mock(FakeQuoteClient)
        excessMoneyTransferPipeline.profileClient = Mock(FakeProfileClient)
        excessMoneyTransferPipeline.transferClient = Mock(RestTransferClient)
        excessMoneyTransferPipeline.payinServiceClient = Mock(RestPayinServiceClient)
    }

    def "excess money transfer pipeline skips profiles without excess money"() {
        given:
            DepositEvent depositEvent = EventFactory.aDepositEvent()
        when:
            excessMoneyTransferPipeline.process(depositEvent, UUID.randomUUID())
        then:
            1 * excessMoneyTransferPipeline.excessMoneyTransferService.getExcessMoneyTransfer(depositEvent) >> null
            0 * excessMoneyTransferPipeline.accountDetailsClient.getAccount(_)
    }

    def "excess money transfer pipeline creates the transfer when needed"() {
        given:
            DepositEvent depositEvent = EventFactory.aDepositEvent()
            UUID uniqueTransferId = UUID.randomUUID()
            Profile profile = new Profile(
                id: depositEvent.getProfileId(),
                userId: 2L
            )
            QuoteClient.QuoteResponse quote = new QuoteClient.QuoteResponse(
                    id: 1L,
                    sourceAmount: BigDecimal.TEN,
                    sourceCurrency: SiteCurrency.EUR,
                    targetAmount: BigDecimal.valueOf(11),
                    targetCurrency: SiteCurrency.USD
            )
            Long recipientId = 10L
            ExcessMoneyAccountModel excessMoneyAccountModel = new ExcessMoneyAccountModel(
                            userProfileId: depositEvent.getProfileId(),
                            recipientId: recipientId)
            ExcessMoneyTransfer excessMoneyTransfer = new ExcessMoneyTransfer(
                    new MoneyValue(BigDecimal.TEN, SiteCurrency.EUR),
                    excessMoneyAccountModel,
                    recipientId)
        when:
            excessMoneyTransferPipeline.process(depositEvent, uniqueTransferId)
        then:
            1 * excessMoneyTransferPipeline.excessMoneyTransferService.getExcessMoneyTransfer(depositEvent) >> excessMoneyTransfer
            1 * excessMoneyTransferPipeline.accountDetailsClient.getAccount(recipientId) >> new Account(
                    id: 1L,
                    creatorId: 2L,
                    currency: SiteCurrency.USD
            )
            1 * excessMoneyTransferPipeline.profileClient.getProfileById(depositEvent.getProfileId()) >> profile
            1 * excessMoneyTransferPipeline.quoteClient.newQuote(
                    SiteCurrency.EUR,
                    SiteCurrency.USD,
                    BigDecimal.TEN,
                    profile
            ) >> quote
            1 * excessMoneyTransferPipeline.transferClient.createTransfer(
                    quote,
                    recipientId,
                    profile.getUserId(),
                    _,
                    _,
                    uniqueTransferId
            ) >> 100L
            1 * excessMoneyTransferPipeline.payinServiceClient.makePayment(100L)
            1 * excessMoneyTransferPipeline.notificationService.notify(_)
    }
}
