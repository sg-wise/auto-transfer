package com.transferwise.autotransfer.integration.common

import com.transferwise.account.interfaces.v2.Account
import com.transferwise.account.interfaces.v2.Address
import com.transferwise.account.interfaces.v2.CommonFieldMap
import com.transferwise.account.interfaces.v2.LegalEntityType
import com.transferwise.account.interfaces.v2.Name
import com.transferwise.account.interfaces.v2.bankdetails.BankDetails
import com.transferwise.fx.payment.SiteCurrency

class AccountTestBuilder {
    private Account account

    static AccountTestBuilder anAccount(Long id) {
        AccountTestBuilder builder = new AccountTestBuilder()
        builder.account = new Account()
        builder.account.setId(id)
        builder.account.setName(new Name())
        builder.account.setCommonFieldMap(new CommonFieldMap())
        builder.account.getCommonFieldMap().setAccountNumberField("accountNumber")
        builder.account.getCommonFieldMap().setBankCodeField("bankCode")
        builder.account.getCommonFieldMap().setBicField("bic")
        builder.account.setDetails(new HashMap<>())
        builder.account.setAddress(new Address())
        builder.account.setBankDetails(BankDetails.builder().build())
        return builder
    }

    AccountTestBuilder ofPrivateIndianRecipient() {
        return this.withFullName("Peter Hargin")
                .withLegalEntityType(LegalEntityType.PERSON)
                .withCountry("IN")
                .withBankCode("random-bank-code")
                .withAccountNumber("123456")
                .withBankDetails(BankDetails.builder().bankCode("random-bank-code").name("barclays bank plc.").country("GB").build())
                .withEmail("peterhargin@gmail.com")
                .withCurrency(SiteCurrency.INR)
                .withAddress(AccountAddressTestBuilder.anAddress().ofInRecipient().build())
    }

    AccountTestBuilder ofPrivateUsRecipient() {
        return this.withFullName("Peter Hargin")
                .withLegalEntityType(LegalEntityType.PERSON)
                .withCountry("US")
                .withBankCode("random-bank-code")
                .withAccountNumber("123456")
                .withBankDetails(BankDetails.builder().bankCode("random-bank-code").name("barclays bank plc.").country("GB").build())
                .withEmail("peterhargin@gmail.com")
                .withCurrency(SiteCurrency.USD)
                .withAddress(AccountAddressTestBuilder.anAddress().ofUkRecipient().build())
    }

    AccountTestBuilder ofPrivateUkRecipient() {
        return this.withFullName("Peter Hargin")
            .withLegalEntityType(LegalEntityType.PERSON)
            .withCountry("GB")
            .withBankCode("random-bank-code")
            .withAccountNumber("123456")
            .withBankDetails(BankDetails.builder().bankCode("random-bank-code").name("barclays bank plc.").country("GB").build())
            .withEmail("peterhargin@gmail.com")
            .withCurrency(SiteCurrency.GBP)
            .withAddress(AccountAddressTestBuilder.anAddress().ofUkRecipient().build())
    }

    AccountTestBuilder ofPrivateEstoniaRecipient() {
        return this.withFullName("Peter Hargin")
            .withLegalEntityType(LegalEntityType.PERSON)
            .withCountry("ES")
            .withBankCode("random-bank-code")
            .withAccountNumber("EE471000001020145685")
            .withBic("EEUHEE2X")
            .withBankDetails(BankDetails.builder().bankCode("random-bank-code").name("AS SEB Bank").country("ES").build())
            .withEmail("peterhargin@gmail.com")
            .withCurrency(SiteCurrency.EUR)
            .withAddress(AccountAddressTestBuilder.anAddress().ofUkRecipient().build())
    }

    AccountTestBuilder withFullName(String fullName) {
        account.getName().setFullName(fullName)
        return this
    }

    AccountTestBuilder withBic(String bic) {
        account.getDetails().put("bic", bic)
        return this
    }

    AccountTestBuilder withCurrency(SiteCurrency siteCurrency) {
        account.setCurrency(siteCurrency.getCode())
        return this
    }

    AccountTestBuilder withCountry(String country) {
        account.setCountry(country)
        return this
    }

    AccountTestBuilder withEmail(String email) {
        account.setEmail(email)
        return this
    }

    AccountTestBuilder withAccountNumber(String accountNumber) {
        account.getDetails().put("accountNumber", accountNumber)
        return this
    }

    AccountTestBuilder withBankCode(String bankCode) {
        account.getDetails().put("bankCode", bankCode)
        return this
    }

    AccountTestBuilder withIfscCode(String ifscCode) {
        account.getDetails().put("ifscCode", ifscCode)
        return this
    }

    AccountTestBuilder withBankDetails(BankDetails bankDetails) {
        account.setBankDetails(bankDetails)
        return this
    }

    AccountTestBuilder withLegalEntityType(LegalEntityType legalEntityType) {
        account.setLegalEntityType(legalEntityType)
        return this
    }

    AccountTestBuilder asPrivate() {
        account.setLegalEntityType(LegalEntityType.PERSON)
        return this
    }

    AccountTestBuilder asBusiness() {
        account.setLegalEntityType(LegalEntityType.INSTITUTION)
        return this
    }

    AccountTestBuilder withAddress(Address address) {
        account.setAddress(address)
        return this
    }

    AccountTestBuilder withType(String type) {
        account.setType(type)
        return this
    }

    AccountTestBuilder withProfileId(Long profileId) {
        account.setProfileId(profileId)
        return this
    }

    AccountTestBuilder withCreatorId(Long creatorId) {
        account.setCreatorId(creatorId)
        return this
    }

    AccountTestBuilder asDefault(Boolean isDefault) {
        account.setIsDefaultAccount(isDefault)
        return this
    }

    Account build() {
        return account
    }
}
