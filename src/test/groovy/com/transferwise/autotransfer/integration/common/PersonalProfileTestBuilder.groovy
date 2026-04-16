package com.transferwise.autotransfer.integration.common

import com.transferwise.profile.dtos.OccupationDto
import com.transferwise.profile.interfaces.Address
import com.transferwise.profile.interfaces.PersonalProfile
import com.transferwise.profile.interfaces.ProfileType
import com.transferwise.profile.interfaces.occupations.OccupationsFormat

import java.time.LocalDate
import java.time.LocalDateTime

class PersonalProfileTestBuilder {

    private PersonalProfile profile;

    public static PersonalProfileTestBuilder aPersonalProfile(Long id) {
        PersonalProfileTestBuilder builder = new PersonalProfileTestBuilder();
        builder.profile = new PersonalProfile();
        builder.profile.setType(ProfileType.PERSONAL);
        builder.profile.setId(id);
        builder.profile.setUserId(id + 100);
        builder.profile.setAddress(new Address());
        return builder;
    }

    public PersonalProfileTestBuilder ofIndianCustomer() {
        return this.withCountryIso2Code("IN")
            .withCountryIso3Code("ind")
            .withFirstName("Ram")
            .withLastName("Kumar")
            .withAddressFirstLine("123 Andheri East")
            .withCity("Mumbai")
            .withPostalCode("712402")
            .withDob(LocalDate.of(1990, 1, 1))
            .withOccupation("AutorickshawWala")
            .withPhone("+919830123456");
    }

    public PersonalProfileTestBuilder ofUsCustomer() {
        return this.withCountryIso2Code("US")
                .withCountryIso3Code("usa")
                .withFirstName("American")
                .withLastName("Name")
                .withAddressFirstLine("Surreal")
                .withCity("Surrey")
                .withPostalCode("712402")
                .withDob(LocalDate.of(1990, 1, 1))
                .withOccupation("NewsAnchor")
                .withPhone("+112344567");
    }

    public PersonalProfileTestBuilder withUserId(Long userId) {
        profile.setUserId(userId);
        return this;
    }

    public PersonalProfileTestBuilder withFirstName(String firstName) {
        profile.setFirstName(firstName);
        return this;
    }

    public PersonalProfileTestBuilder withLastName(String lastName) {
        profile.setLastName(lastName);
        return this;
    }

    public PersonalProfileTestBuilder withDob(LocalDate dob) {
        profile.setDateOfBirth(dob);
        return this;
    }

    public PersonalProfileTestBuilder withPhone(String phone) {
        profile.setPhoneNumber(phone);
        return this;
    }

    public PersonalProfileTestBuilder withOccupation(String occupation) {
        profile.setOccupation(occupation);
        return this;
    }

    public PersonalProfileTestBuilder withOccupations(String occupation) {
        profile.setOccupations([
            new OccupationDto(occupation, OccupationsFormat.FREE_FORM)
        ]);
        return this;
    }

    public PersonalProfileTestBuilder withAddressFirstLine(String addressFirstLine) {
        profile.getAddress().setAddressFirstLine(addressFirstLine);
        return this;
    }

    public PersonalProfileTestBuilder withCity(String city) {
        profile.getAddress().setCity(city);
        return this;
    }

    public PersonalProfileTestBuilder withStateCode(String stateCode) {
        profile.getAddress().setStateCode(stateCode);
        return this;
    }

    public PersonalProfileTestBuilder withPostalCode(String postCode) {
        profile.getAddress().setPostCode(postCode);
        return this;
    }

    public PersonalProfileTestBuilder withCountryIso2Code(String countryIso2Code) {
        profile.getAddress().setCountryIso2Code(countryIso2Code);
        return this;
    }

    public PersonalProfileTestBuilder withCountryIso3Code(String countryIso3Code) {
        profile.getAddress().setCountryIso3Code(countryIso3Code);
        return this;
    }

    public PersonalProfileTestBuilder withEmail(String email) {
        profile.setEmail(email);
        return this;
    }

    public PersonalProfileTestBuilder withCreatedAt(LocalDateTime createdAt) {
        profile.setCreatedAt(createdAt);
        return this;
    }

    public PersonalProfile build() {
        return profile;
    }

}
