package com.transferwise.autotransfer.integration.common

import com.transferwise.profile.interfaces.Address

class ProfileAddressTestBuilder {
    private Address address;

    public static ProfileAddressTestBuilder anAddress() {
        ProfileAddressTestBuilder builder = new ProfileAddressTestBuilder();
        builder.address = new Address();
        builder.address.setAddressFirstLine("AA-11, Bidhannagar, Salt Lake");
        builder.address.setCity("Kolkata");
        builder.address.setCountryIso2Code("IN");
        builder.address.setCountryIso3Code("ind");
        builder.address.setStateCode("WB");
        builder.address.setPostCode("1700011");
        return builder;
    }

    public ProfileAddressTestBuilder withAddressFirsLine(String addressFirsLine) {
        this.address.setAddressFirstLine(addressFirsLine);
        return this;
    }

    public ProfileAddressTestBuilder withPostCode(String postCode) {
        this.address.setPostCode(postCode);
        return this;
    }

    public ProfileAddressTestBuilder withCity(String city) {
        this.address.setCity(city);
        return this;
    }

    public ProfileAddressTestBuilder withCountryIso3Code(String countryIso3Code) {
        this.address.setCountryIso3Code(countryIso3Code);
        return this;
    }

    public ProfileAddressTestBuilder withCountryIso2Code(String countryIso2Code) {
        this.address.setCountryIso2Code(countryIso2Code);
        return this;
    }

    public ProfileAddressTestBuilder withStateCode(String stateCode) {
        this.address.setStateCode(stateCode);
        return this;
    }

    public Address build() {
        return address;
    }
}
