package com.transferwise.autotransfer.receiveonly.tasks

import com.transferwise.account.interfaces.v2.Account
import com.transferwise.autotransfer.client.accountdetails.AccountDetailsClient
import com.transferwise.autotransfer.client.profile.ProfileClient
import com.transferwise.autotransfer.client.quote.QuoteClient
import com.transferwise.autotransfer.persistence.model.ProfileReceiveOnlyAccount
import com.transferwise.autotransfer.receiveonly.service.ReceiveOnlyAccountService
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.profile.interfaces.BusinessProfile
import com.transferwise.transfer.api.entity.TransferDto
import com.wise.balance.interfaces.event.v2.DepositEvent
import com.wise.balance.interfaces.vo.ExternalLedgerEntryValue
import com.wise.balance.interfaces.vo.MoneyValue
import org.apache.commons.lang.math.RandomUtils
import spock.lang.Specification

import static com.transferwise.autotransfer.receiveonly.tasks.HongKongReceiveOnlyProfileHandler.AMOUNT_ALLOWED
import static com.transferwise.autotransfer.receiveonly.tasks.HongKongReceiveOnlyProfileHandler.AMOUNT_NOT_ALLOWED

class HongKongReceiveOnlyProfileHandlerTest extends Specification {

    ReceiveOnlyAccountService receiveOnlyAccountService = Mock()
    AccountDetailsClient accountDetailsClient = Mock()
    QuoteClient quoteClient = Mock()
    ProfileClient profileClient = Mock()

    HongKongReceiveOnlyProfileHandler handler

    def setup() {
        handler = new HongKongReceiveOnlyProfileHandler(receiveOnlyAccountService, accountDetailsClient, quoteClient, profileClient)
    }

    def "Handles Hong Kong business registered with receiveOnlyAccountService"() {
        given:
            def profileId = RandomUtils.nextLong()
            def profile = BusinessProfile.builder().id(profileId).build()
            receiveOnlyAccountService.getReceiveOnlyBankAccountMappingForProfile(profileId) >> Optional.of(ProfileReceiveOnlyAccount.builder()
                .ccy(SiteCurrency.HKD.name())
                .build())

        expect:
            handler.handlesProfile(profile)
    }

    def "Does not handle business not registered with receiveOnlyAccountService"() {
        given:
            def profileId = RandomUtils.nextLong()
            def profile = BusinessProfile.builder().id(profileId).build()
            receiveOnlyAccountService.getReceiveOnlyBankAccountMappingForProfile(profileId) >> Optional.empty()

        expect:
            !handler.handlesProfile(profile)
    }

    def "Does not handle non-HKD profiles"() {
        given:
            def profileId = RandomUtils.nextLong()
            def profile = BusinessProfile.builder().id(profileId).build()
            receiveOnlyAccountService.getReceiveOnlyBankAccountMappingForProfile(profileId) >> Optional.of(ProfileReceiveOnlyAccount.builder()
                .ccy(SiteCurrency.INR.name())
                .build())

        expect:
            !handler.handlesProfile(profile)
    }

    def "getPayoutRecipient queries ADS for recipient account"() {
        given:
            def profileId = RandomUtils.nextLong()
            def profile = BusinessProfile.builder().id(profileId).build()

            def recipientId = RandomUtils.nextLong()
            def recipient = new Account(id: recipientId)

            receiveOnlyAccountService.getReceiveOnlyBankAccountMappingForProfile(profileId) >> Optional.of(ProfileReceiveOnlyAccount.builder()
                .ccy(SiteCurrency.HKD.name())
                .recipientId(recipientId)
                .build())

            accountDetailsClient.getAccount(recipientId) >> recipient

        expect:
            handler.getPayoutRecipient(profile) == recipient
    }

    def "getDepositAmountLimits ensures that the transfer can be funded by BALANCE and the customer will receive at least 1 HKD"() {
        given:
            def profileId = RandomUtils.nextLong()
            def recipientId = RandomUtils.nextLong()

            def profile = BusinessProfile.builder().id(profileId).build()

            receiveOnlyAccountService.getReceiveOnlyBankAccountMappingForProfile(profileId) >> Optional.of(ProfileReceiveOnlyAccount.builder()
                .ccy(SiteCurrency.HKD.name())
                .recipientId(recipientId)
                .build())

            profileClient.getProfileById(profileId) >> profile

            quoteClient.newQuoteWithRecipient(
                    SiteCurrency.EUR,
                    SiteCurrency.HKD,
                    1000.0g,
                    profile,
                    recipientId,
                    *_
            ) >> new QuoteClient.QuoteResponse(paymentOptions: paymentOptions)

        and:
            def depositEvent = new DepositEvent(
                profileId: profileId,
                target: ExternalLedgerEntryValue.builder()
                    .amount(new MoneyValue(1000.0g, SiteCurrency.EUR))
                    .build()
            )

            def depositTransfer = new TransferDto()

        when:
            def limits = handler.getDepositAmountLimits(depositEvent, depositTransfer)

        then:
            limits.isPresent()
            limits.get() == expectedLimits

        where:
            paymentOptions                                                                                  || expectedLimits
            // Happy case
            [new QuoteClient.PaymentOptionResponse(disabled: false, payIn: "BALANCE", targetAmount: 1.0g)]  || AMOUNT_ALLOWED
            // Target amount too low
            [new QuoteClient.PaymentOptionResponse(disabled: false, payIn: "BALANCE", targetAmount: 0.99g)] || AMOUNT_NOT_ALLOWED
            // Deposit amount is below fees
            [new QuoteClient.PaymentOptionResponse(disabled: false, payIn: "BALANCE", targetAmount: 0.0g)]  || AMOUNT_NOT_ALLOWED
            // Balance is disabled
            [new QuoteClient.PaymentOptionResponse(disabled: true, payIn: "BALANCE", targetAmount: 1.0g)]   || AMOUNT_NOT_ALLOWED
            // Balance is not available
            []                                                                                              || AMOUNT_NOT_ALLOWED
    }
}
