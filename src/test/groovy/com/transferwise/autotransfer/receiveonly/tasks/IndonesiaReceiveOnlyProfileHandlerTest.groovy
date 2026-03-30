package com.transferwise.autotransfer.receiveonly.tasks

import com.transferwise.account.interfaces.v2.Account
import com.transferwise.autotransfer.client.accountdetails.AccountDetailsClient
import com.transferwise.autotransfer.util.BorderlessDepositUtil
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

class IndonesiaReceiveOnlyProfileHandlerTest extends Specification {

    ReceiveOnlyAccountService receiveOnlyAccountService = Mock()
    AccountDetailsClient accountDetailsClient = Mock()
    QuoteClient quoteClient = Mock()
    ProfileClient profileClient = Mock()

    IndonesiaReceiveOnlyProfileHandler handler

    def setup() {
        handler = new IndonesiaReceiveOnlyProfileHandler(receiveOnlyAccountService, accountDetailsClient, quoteClient, profileClient)
    }

    def "Handles Indonesia business registered with receiveOnlyAccountService"() {
        given:
            def profileId = RandomUtils.nextLong()
            def profile = BusinessProfile.builder().id(profileId).build()
            receiveOnlyAccountService.getReceiveOnlyBankAccountMappingForProfile(profileId) >> Optional.of(ProfileReceiveOnlyAccount.builder()
                .ccy(SiteCurrency.IDR.name())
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

    def "Does not handle non-IDR profiles"() {
        given:
            def profileId = RandomUtils.nextLong()
            def profile = BusinessProfile.builder().id(profileId).build()
            receiveOnlyAccountService.getReceiveOnlyBankAccountMappingForProfile(profileId) >> Optional.of(ProfileReceiveOnlyAccount.builder()
                .ccy(SiteCurrency.HKD.name())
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
                .ccy(SiteCurrency.IDR.name())
                .recipientId(recipientId)
                .build())

            accountDetailsClient.getAccount(recipientId) >> recipient

        expect:
            handler.getPayoutRecipient(profile) == recipient
    }

    def "getDepositAmountLimits ensures that the transfer can be funded by BALANCE and the customer will receive between 10000 and 10000000000 IDR"() {
        given:
            def profileId = RandomUtils.nextLong()
            def recipientId = RandomUtils.nextLong()

            def profile = BusinessProfile.builder().id(profileId).build()

            receiveOnlyAccountService.getReceiveOnlyBankAccountMappingForProfile(profileId) >> Optional.of(ProfileReceiveOnlyAccount.builder()
                .ccy(SiteCurrency.IDR.name())
                .recipientId(recipientId)
                .build())

            profileClient.getProfileById(profileId) >> profile

            quoteClient.newQuoteWithRecipient(
                    SiteCurrency.EUR,
                    SiteCurrency.IDR,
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
            paymentOptions                                                                                                || expectedLimits
            [new QuoteClient.PaymentOptionResponse(disabled: false, payIn: "BALANCE", targetAmount: 10000.0g)]            || new BorderlessDepositUtil.AmountLimit(0, Double.POSITIVE_INFINITY)
            [new QuoteClient.PaymentOptionResponse(disabled: false, payIn: "BALANCE", targetAmount: 10000000000.0g)]      || new BorderlessDepositUtil.AmountLimit(0, Double.POSITIVE_INFINITY)
            [new QuoteClient.PaymentOptionResponse(disabled: false, payIn: "BALANCE", targetAmount: 9999.99g)]            || new BorderlessDepositUtil.AmountLimit(0, 0)
            [new QuoteClient.PaymentOptionResponse(disabled: false, payIn: "BALANCE", targetAmount: 10000000001.0g)]      || new BorderlessDepositUtil.AmountLimit(0, 0)
            [new QuoteClient.PaymentOptionResponse(disabled: false, payIn: "BALANCE", targetAmount: 0.0g)]                || new BorderlessDepositUtil.AmountLimit(0, 0)
            [new QuoteClient.PaymentOptionResponse(disabled: true, payIn: "BALANCE", targetAmount: 10000.0g)]             || new BorderlessDepositUtil.AmountLimit(0, 0)
            []                                                                                                            || new BorderlessDepositUtil.AmountLimit(0, 0)
    }
}
