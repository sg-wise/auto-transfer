package com.transferwise.autotransfer.integration.common

import com.transferwise.account.interfaces.v2.Address

class AccountAddressTestBuilder {
    private Address address

    static AccountAddressTestBuilder anAddress() {
        AccountAddressTestBuilder builder = new AccountAddressTestBuilder()
        builder.address = new Address()
        builder.ofInRecipient()
        return builder
    }

    AccountAddressTestBuilder ofInRecipient() {
        return this.withAddressFirstLine("AA-11, Bidhannagar, Salt Lake")
                .withCity("Kolkata")
                .withCountry("IN")
                .withState("WB")
                .withPostCode("1700011")
    }

    AccountAddressTestBuilder ofUkRecipient() {
        return this.withAddressFirstLine("56 Shoreditch High St")
            .withCity("Hackney")
            .withCountry("GB")
            .withState("London")
            .withPostCode("E1 6JJ")
    }

    AccountAddressTestBuilder ofUsRecipient() {
        return this.withAddressFirstLine("The white house")
                .withCity("DC")
                .withCountry("US")
                .withState("Washington")
                .withPostCode("E1 6JJ")
    }

    AccountAddressTestBuilder withAddressFirstLine(String addressFirstLine) {
        this.address.setFirstLine(addressFirstLine)
        return this
    }

    AccountAddressTestBuilder withPostCode(String postCode) {
        this.address.setPostCode(postCode)
        return this
    }

    AccountAddressTestBuilder withCity(String city) {
        this.address.setCity(city)
        return this
    }

    AccountAddressTestBuilder withCountry(String country) {
        this.address.setCountry(country)
        return this
    }

    AccountAddressTestBuilder withState(String state) {
        this.address.setState(state)
        return this
    }

    Address build() {
        return address
    }
}
