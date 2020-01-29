package com.transferwise.autotransfer.infrastructure.pipeline

import com.transferwise.account.interfaces.v2.Account
import com.transferwise.autotransfer.client.accountDetails.RestAccountDetailsClient
import com.transferwise.autotransfer.client.asiagateway.ExcessMoneyAccountModel
import com.transferwise.autotransfer.client.balance.BalanceClient
import com.transferwise.autotransfer.client.payin.RestPayinServiceClient
import com.transferwise.autotransfer.client.profile.FakeProfileClient
import com.transferwise.autotransfer.client.quote.FakeQuoteClient
import com.transferwise.autotransfer.client.quote.QuoteClient
import com.transferwise.autotransfer.client.transfer.RestTransferClient
import com.transferwise.autotransfer.factory.EventFactory
import com.transferwise.autotransfer.infrastructure.service.ExcessMoneyTransferService
import com.transferwise.autotransfer.model.ExcessMoneyTransfer
import com.transferwise.autotransfer.service.messaging.notification.NotificationService
import com.transferwise.autotransfer.utils.SimpleRateImpl
import com.transferwise.balance.api.event.DepositEvent
import com.transferwise.balance.api.response.AccountResponse
import com.transferwise.balance.api.vo.BalanceWithBankDetailsValue
import com.transferwise.balance.api.vo.MoneyValue
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.profile.interfaces.Profile
import ee.tw.rate.api.SimpleRateClient
import spock.lang.Specification

class ExcessMoneyTransferPipelineTest extends Specification {

    ExcessMoneyTransferPipeline excessMoneyTransferPipeline

    def setup() {
        excessMoneyTransferPipeline = new ExcessMoneyTransferPipeline()
        excessMoneyTransferPipeline.excessMoneyTransferService = Mock(ExcessMoneyTransferService)
        excessMoneyTransferPipeline.notificationService = Mock(NotificationService)
        excessMoneyTransferPipeline.accountDetailsClient = Mock(RestAccountDetailsClient)
        excessMoneyTransferPipeline.balanceClient = Mock(BalanceClient)
        excessMoneyTransferPipeline.rateClient = Mock(SimpleRateClient)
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
                    profile: depositEvent.getProfileId(),
                    paymentOptions: [
                            new QuoteClient.PaymentOptionResponse(
                                    disabled: false,
                                    payIn: "BALANCE",
                                    payOut: "BANK_TRANSFER",
                                    sourceAmount: BigDecimal.TEN,
                                    sourceCurrency: SiteCurrency.EUR,
                                    targetAmount: BigDecimal.valueOf(11),
                                    targetCurrency: SiteCurrency.USD,
                                    fee: new QuoteClient.FeeResponse(BigDecimal.ONE)
                            )
                    ]
            )
            Long recipientId = 10L
            ExcessMoneyAccountModel excessMoneyAccountModel = new ExcessMoneyAccountModel(
                            userProfileId: depositEvent.getProfileId(),
                            recipientId: recipientId)
            ExcessMoneyTransfer excessMoneyTransfer = new ExcessMoneyTransfer(
                    new MoneyValue(BigDecimal.TEN, SiteCurrency.EUR),
                    excessMoneyAccountModel,
                    recipientId)
            List<MoneyValue> balanceList = [ new MoneyValue(BigDecimal.valueOf(4000), SiteCurrency.EUR),
                                         new MoneyValue(BigDecimal.valueOf(3000), SiteCurrency.USD) ]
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
            1 * excessMoneyTransferPipeline.balanceClient.getActiveAccount(
                    depositEvent.getProfileId()
            ) >> getAccount(depositEvent.getProfileId(), balanceList)
            1 * excessMoneyTransferPipeline.rateClient.getRate(SiteCurrency.EUR, SiteCurrency.SGD) >> new SimpleRateImpl(1.0)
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

    def "excess money transfer pipeline doesn't use more than the available balance"() {
        given:
            DepositEvent depositEvent = EventFactory.aDepositEvent()
            UUID uniqueTransferId = UUID.randomUUID()
            Profile profile = new Profile(
                    id: depositEvent.getProfileId(),
                    userId: 2L
            )
            Long recipientId = 10L
            ExcessMoneyAccountModel excessMoneyAccountModel = new ExcessMoneyAccountModel(
                    userProfileId: depositEvent.getProfileId(),
                    recipientId: recipientId)
            ExcessMoneyTransfer excessMoneyTransfer = new ExcessMoneyTransfer(
                    new MoneyValue(BigDecimal.valueOf(1000), SiteCurrency.EUR),
                    excessMoneyAccountModel,
                    recipientId)
            QuoteClient.QuoteResponse quote = new QuoteClient.QuoteResponse(
                    id: 1L,
                    profile: depositEvent.getProfileId(),
                    paymentOptions: [
                            new QuoteClient.PaymentOptionResponse(
                                    disabled: false,
                                    payIn: "BALANCE",
                                    payOut: "BANK_TRANSFER",
                                    sourceAmount: excessMoneyTransfer.getExcessMoney().getValue(),
                                    sourceCurrency: excessMoneyTransfer.getExcessMoney().getCurrency(),
                                    targetAmount: BigDecimal.valueOf(1100),
                                    targetCurrency: SiteCurrency.USD,
                                    fee: new QuoteClient.FeeResponse(BigDecimal.TEN)
                            )
                    ]
            )
            List<MoneyValue> balanceList = [ new MoneyValue(BigDecimal.valueOf(100), SiteCurrency.EUR),
                                             new MoneyValue(BigDecimal.valueOf(5000), SiteCurrency.USD) ]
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
                    excessMoneyTransfer.getExcessMoney().getCurrency(),
                    SiteCurrency.USD,
                    excessMoneyTransfer.getExcessMoney().getValue(),
                    profile
            ) >> quote
            1 * excessMoneyTransferPipeline.balanceClient.getActiveAccount(
                    depositEvent.getProfileId()
            ) >> getAccount(depositEvent.getProfileId(), balanceList)
            1 * excessMoneyTransferPipeline.rateClient.getRate(SiteCurrency.EUR, SiteCurrency.SGD) >> new SimpleRateImpl(1.0)
            1 * excessMoneyTransferPipeline.quoteClient.newQuote(
                    excessMoneyTransfer.getExcessMoney().getCurrency(),
                    SiteCurrency.USD,
                    BigDecimal.valueOf(90),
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

    Optional<AccountResponse> getAccount(Long profileId, List<MoneyValue> balanceList) {
        List<BalanceWithBankDetailsValue> balances = balanceList.collect { it -> new BalanceWithBankDetailsValue(amount: it) }
        return Optional.of(new AccountResponse(
                id: 1L,
                profileId: profileId,
                balances: balances))
    }
}
