package com.transferwise.autotransfer.integration

import com.transferwise.account.interfaces.v2.Account
import com.transferwise.account.interfaces.v2.AccountDetailsType
import com.transferwise.autotransfer.client.asiagateway.ExcessMoneyAccountModel
import com.transferwise.autotransfer.client.quote.QuoteClient
import com.transferwise.autotransfer.factory.AddressFactory
import com.transferwise.autotransfer.model.CreateReceiveOnlyAccountRequest
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.kycp.interfaces.DeactivationState
import com.transferwise.kycp.interfaces.DeactivationUserStateV2
import com.transferwise.profile.interfaces.PersonalProfile
import com.transferwise.publictransfer.api.PublicTransferDto
import com.transferwise.transfer.api.RequestStateName
import com.transferwise.transfer.api.TransferStateChangeEvent
import com.transferwise.transfer.api.entity.TransferAttributeDto
import com.transferwise.transfer.api.entity.TransferDto
import com.transferwise.transfer.api.entity.enums.TransferAttributeType
import com.transferwise.transfer.api.entity.enums.TransferAttributeValue
import com.wise.balance.interfaces.response.AccountResponse
import com.wise.balance.interfaces.vo.MoneyValue
import com.wise.balance.interfaces.vo.v2.BalanceWithBankDetailsValue
import reactor.core.publisher.Mono

import java.sql.Timestamp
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
                .build()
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

    def static aTransferDto(id, RequestStateName state = RequestStateName.NEW, transferAttributes = null, profileId = null,
                            targetValue = 123.45, targetCurrency = SiteCurrency.USD.name(), quoteId = "quote-1", externalReferences = null) {
        new TransferDto(
                id: id,
                sourceCurrency: SiteCurrency.USD.name(),
                targetCurrency: targetCurrency,
                invoiceValue: 123.45,
                targetValue: targetValue,
                state: state?.name(),
                profileId: profileId,
                attributes: transferAttributes,
                quoteUuid: quoteId,
                targetRecipientId: 2000L,
                externalReferences: externalReferences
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

    def static aTransferAttributeDto(TransferAttributeType transferAttributeType, TransferAttributeValue transferAttributeValue) {
        new TransferAttributeDto(type: transferAttributeType.name(), value: transferAttributeValue.name())
    }

    def static anAccount() {
        return new Account(id: TEST_RECIPIENT_ID)
    }

    def static aQuote(SiteCurrency sourceCurrency = SiteCurrency.EUR, SiteCurrency targetCurrency = SiteCurrency.EUR, BigDecimal amount = 1234.56) {
        QuoteClient.QuoteResponse response = new QuoteClient.QuoteResponse()
        response.id = new Random().nextInt(1000)
        response.rate = 80
        response.createdTime = Instant.now()
        response.paymentOptions = new ArrayList<>()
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

    def static aBorderlessAccountResponse(accountCurrency = SiteCurrency.EUR, amount = BigDecimal.ZERO) {
        AccountResponse.builder()
            .balances([
                    BalanceWithBankDetailsValue.builder()
                        .amount(new MoneyValue(amount, accountCurrency))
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

	def static aDeactivationUserState(DeactivationState state = DeactivationState.ACTIVE) {
        Mono.just(new DeactivationUserStateV2(
            134L,
            state,
            "decision",
            Timestamp.from(Instant.now()),
            false,
            null
        ))
	}

    def static aReceiveOnlyAccountRequest(String name, SiteCurrency currency, AccountDetailsType accountDetailsType) {
        return new CreateReceiveOnlyAccountRequest(name,
            currency.name(), accountDetailsType.name(), Map.of("accountNumber", "1234567890", "bankCode", "1234"))
    }

    def static aExcessMoneyRefundAccount(profileId) {
        new ExcessMoneyAccountModel(userProfileId: profileId, recipientId: TEST_RECIPIENT_ID)
    }
}
