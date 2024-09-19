package com.transferwise.autotransfer.client.accountdetails

import com.transferwise.account.interfaces.ErrorResponse
import com.transferwise.account.interfaces.v2.Account
import com.transferwise.account.interfaces.v2.Name
import com.transferwise.account.interfaces.v2.default_account.DefaultAccountParams
import com.transferwise.accountdetails.client.v2.AccountDetailsClientV2
import com.transferwise.accountdetails.client.v2.exceptions.AccountDetailsClientV2Exception
import com.transferwise.fx.payment.SiteCurrency
import reactor.core.publisher.Mono
import spock.lang.Specification

class RestAccountDetailsClientSpec extends Specification {

    private RestAccountDetailsClient client
    private AccountDetailsClientV2 accountDetailsClientV2

    def setup() {
        accountDetailsClientV2 = Mock(AccountDetailsClientV2)
        client = new RestAccountDetailsClient(accountDetailsClientV2)
    }

    def "getAccount calls correct endpoint and returns correct response"() {
        given:
            def accountId = 1L
            def account = anAccount(accountId)
        when:
            def response = client.getAccount(accountId)
        then:
            response == account
            1 * accountDetailsClientV2.fetchByIdForInternalUse(accountId, null) >> Mono.just(account)
    }

    def "getAccount for 404 response"() {
        given:
            def accountId = 1L
        when:
            def response = client.getAccount(accountId)
        then:
            !response
            1 * accountDetailsClientV2.fetchByIdForInternalUse(accountId, null) >> Mono.empty()
    }

    def "create calls correct endpoint and returns correct response"() {
        given:
            def createRequest = aAccount()
            def account = anAccount(1L)
        when:
            def response = client.createAccount(createRequest)
        then:
            response.getId() == 1L
            1 * accountDetailsClientV2.createAccount(createRequest, null) >> Mono.just(account)
    }

    def "create throws illegal argument exception with error message if creation fails"() {
        given:
            def createRequest = aAccount()
            def errorResponse = anErrorResponse()
        when:
            client.createAccount(createRequest)
        then:
            def ex = thrown(AccountDetailsClientV2Exception)
            ex.response.errors.get(0).code == "some.error.code"
            1 * accountDetailsClientV2.createAccount(createRequest, null) >> Mono.error(new AccountDetailsClientV2Exception(422, "createAccount", errorResponse))
    }

    def "getDefaultAccount calls correct endpoint and returns correct response"() {
        given:
            def request = aDefaultAccountRequest()
            def account = anAccount(1L)
        when:
            def response = client.getDefaultAccount(request)
        then:
            response.get().getId() == 1L
            1 * accountDetailsClientV2.fetchByDefaultAccount(request, null) >> Mono.just(account)
    }

    def "getDefaultAccount returns null when account is not found"() {
        given:
            def request = aDefaultAccountRequest()
        when:
            def response = client.getDefaultAccount(request)
        then:
            response.empty
            1 * accountDetailsClientV2.fetchByDefaultAccount(request, null) >> Mono.empty()
    }

    private static anErrorResponse() {
        def response = new ErrorResponse()
        def error = new ErrorResponse.Error()
        error.setMessage("something went bad")
        error.setCode("some.error.code")
        response.errors = [error]
        return response
    }

    private static aDefaultAccountRequest() {
        DefaultAccountParams.builder().userId(1L).currency(SiteCurrency.INR).build()
    }

    private static aAccount() {
        new Account([
                creatorId: 1L,
                profileId: 2L,
                name: new Name([fullName: "flying lotus"]),
                currency: "INR",
                type: "IndianLocal",
                legalEntityType: "PERSON",
                ownedByCustomer: true,
                details: [accountNumber: "1111111111", ifscCode: "HDFC0000001"]
        ])
    }

    private static anAccount(id) {
        new Account(
                id: id
        )
    }
}
