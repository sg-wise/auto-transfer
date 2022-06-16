package com.transferwise.autotransfer.integration

import com.transferwise.account.interfaces.v2.Account
import com.transferwise.autotransfer.client.quote.QuoteClient
import com.transferwise.autotransfer.factory.AddressFactory
import com.transferwise.balance.api.response.AccountResponse
import com.transferwise.balance.api.vo.MoneyValue
import com.transferwise.balance.api.vo.v2.BalanceWithBankDetailsValue
import com.transferwise.common.domain.Country
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.ninjas.interfaces.Recipient
import com.transferwise.profile.interfaces.PersonalProfile
import com.transferwise.publictransfer.api.PublicTransferDto
import com.transferwise.transfer.api.RequestStateName
import com.transferwise.transfer.api.TransferStateChangeEvent
import com.transferwise.transfer.api.entity.TransferDto

import java.time.Instant

class TestFixtures {

    public static Long TEST_TRANSFER_ID = 11L
    public static Long TEST_PROFILE_ID = 1000L
    public static Long TEST_RECIPIENT_ID = 2000L
    public static String TEST_SOURCE_CURRENCY = "SGD"
    public static String TEST_TARGET_CURRENCY = "INR"
    public static BigDecimal TEST_SOURCE_AMOUNT = 1000
    public static BigDecimal TEST_TARGET_AMOUNT = 55000

    def static aPersonalProfile() {
        return PersonalProfile.builder()
                .id(TEST_PROFILE_ID)
                .userId(1L)
                .address(AddressFactory.anInAddress())
                .email("jane.doe@example.com")
                .firstName("Jane")
                .lastName("Doe")
                .build();
    }

    def static aTransfer() {
        return PublicTransferDto.builder()
                .id(TEST_TRANSFER_ID)
                .sourceCurrency(TEST_SOURCE_CURRENCY)
                .targetCurrency(TEST_TARGET_CURRENCY)
                .sourceValue(TEST_SOURCE_AMOUNT)
                .targetValue(TEST_TARGET_AMOUNT)
                .build()
    }

    def static aTransferDto(id, RequestStateName state = RequestStateName.NEW) {
        new TransferDto(
                id: id,
                sourceCurrency: SiteCurrency.INR.name(),
                targetCurrency: SiteCurrency.USD.name(),
                invoiceValue: 123.45,
                state: state?.name()
        )
    }

    def static aTransferStateChangeEvent(TransferDto dto) {
        TransferStateChangeEvent.builder()
                .eventUuid(UUID.randomUUID().toString())
                .transferId(dto.getId())
                .transferSnapshot(dto)
                .newState(dto.getState())
                .build()
    }

    def static anAccount() {
        return new Account(id: TEST_RECIPIENT_ID)
    }

    def static aQuote(SiteCurrency sourceCurrency = SiteCurrency.EUR, SiteCurrency targetCurrency = SiteCurrency.EUR, BigDecimal amount = 1234.56) {
        QuoteClient.QuoteResponse response = new QuoteClient.QuoteResponse()
        response.id = new Random().nextInt(1000)
        response.rate = 80
        response.createdTime = Instant.now()
        response.paymentOptions = new ArrayList<>();
        response.paymentOptions.add(new QuoteClient.PaymentOptionResponse(
                sourceCurrency: sourceCurrency,
                targetCurrency: targetCurrency,
                sourceAmount: amount,
                targetAmount: amount * 80,
                fee: new QuoteClient.FeeResponse(new BigDecimal(1)),
                payIn: 'BANK_TRANSFER'
        ))
        return response
    }

    def static getDefaultRecipientForUser() {
        Recipient recipient = new Recipient(id: TEST_RECIPIENT_ID)
        recipient.setCountryIso2Code(Country.IN.countryISO2code())
        recipient.setOwnerProfileId(1000L)
        recipient.setOwnerUserId(1L)
        recipient.ownRecipient = true
        return recipient
    }

    def static aBorderlessAccountResponse(accountCurrency = SiteCurrency.EUR) {
        AccountResponse.builder()
            .balances([
                    BalanceWithBankDetailsValue.builder()
                        .amount(new MoneyValue(BigDecimal.ZERO, accountCurrency))
                        .visible(true)
                        .currency(accountCurrency)
                        .build()
            ])
            .recipientId(TEST_RECIPIENT_ID)
            .eligible(true)
            .active(true)
            .profileId(TEST_PROFILE_ID)
            .build()
    }
}
