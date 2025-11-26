package com.transferwise.autotransfer.client.depositaccount

import com.github.tomakehurst.wiremock.WireMockServer
import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.deposit.api.query.GetAccountsQuery
import com.transferwise.deposit.api.vo.AccountSettlementType
import com.transferwise.fx.payment.SiteCurrency
import org.springframework.beans.factory.annotation.Autowired

import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson
import static com.github.tomakehurst.wiremock.client.WireMock.noContent
import static com.github.tomakehurst.wiremock.client.WireMock.okForContentType
import static com.github.tomakehurst.wiremock.client.WireMock.post
import static com.github.tomakehurst.wiremock.client.WireMock.put
import static com.github.tomakehurst.wiremock.client.WireMock.putRequestedFor
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo
import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE

class RestDepositAccountClientIntSpec extends BaseIntegrationSpec {

    @Autowired
    private RestDepositAccountClient client

    @Autowired
    private WireMockServer wireMockServer

    private static final WIREMOCK_ENDPOINT_TEST_PREFIX = '/deposit-account'

    def cleanup() {
        wireMockServer.resetAll()
    }

    def "hasActiveAccountDetails calls correct endpoint and returns correct response"() {
        given:
            def profileId = 1L
            def currency = SiteCurrency.SGD
            def settlementType = AccountSettlementType.BALANCE
            def query = GetAccountsQuery.builder()
                .profileId(profileId)
                .currency(currency)
                .settlementType(settlementType)
                .build()

            wireMockServer
                    .stubFor(post(urlEqualTo(WIREMOCK_ENDPOINT_TEST_PREFIX + "/v4/accounts/query"))
                            .withRequestBody(equalToJson(jsonConverter.fromObject(query)))
                            .willReturn(okForContentType(APPLICATION_JSON_VALUE, """
                                [
                                   {
                                      "id":25975,
                                      "profileId":30490363,
                                      "accountHolderName":"Markus Klein",
                                      "ultimateAccountHolderName":"Markus Klein",
                                      "accountNumber":"9600006266608247",
                                      "settlementType":"BALANCE",
                                      "accountFormat":"ACCOUNT_NUMBER",
                                      "active":true,
                                      "bank":{
                                         "id":25,
                                         "bankCode":"084009519",
                                         "swiftCode":null,
                                         "country":"US",
                                         "currency":"USD",
                                         "supportedSchemes":[
                                            "ACH",
                                            "DOMESTIC_WIRE"
                                         ],
                                         "name":"Wise US Inc",
                                         "address":{
                                            "firstLine":"30 W. 26th Street, Sixth Floor",
                                            "postCode":"10010",
                                            "city":"New York",
                                            "country":"US",
                                            "stateCode":"NY"
                                         },
                                         "partner":{
                                            "name":"EVOLVE",
                                            "address":{
                                               "firstLine":"6070 Poplar Ave suite 200",
                                               "postCode":"38119",
                                               "city":"Memphis",
                                               "country":"US",
                                               "stateCode":"TN"
                                            }
                                         },
                                         "metadata":{

                                         },
                                         "features":[
                                            {
                                               "id":1,
                                               "key":"LOCAL_RECEIVE",
                                               "description":"Receive locally",
                                               "supported":true
                                            }
                                         ]
                                      },
                                      "limits":{
                                         "daily":{
                                            "currency":"USD",
                                            "value":null
                                         },
                                         "yearly":{
                                            "currency":"USD",
                                            "value":null
                                         }
                                      },
                                      "deprecated":false,
                                      "allocationTime":"2022-09-02T14:05:44.637Z",
                                      "modificationTime":"2022-09-02T14:05:44.637Z"
                                   }
                                ]
                                """.trim())))
        when:
            def response = client.hasActiveBalanceDetails(profileId, currency)
        then:
            response
    }

    def "activateAccount calls correct endpoint and returns correct response"() {
        given:
            def profileId = 1L
            def accountId = 12L
            def url = WIREMOCK_ENDPOINT_TEST_PREFIX + "/v3/profiles/${profileId}/accounts/${accountId}/activate"
        and:
            wireMockServer
                .stubFor(put(urlEqualTo(url))
                    .willReturn(noContent()))
        when:
            client.activateAccount(profileId, accountId)
        then:
            wireMockServer.verify(1, putRequestedFor(urlEqualTo(url)))

    }

    def "getAccounts calls correct endpoint and returns correct response"() {
        given:
            def profileId = 1L
            def query = GetAccountsQuery.builder().profileId(profileId).build()
            wireMockServer
                .stubFor(post(urlEqualTo(WIREMOCK_ENDPOINT_TEST_PREFIX + "/v4/accounts/query"))
                    .withRequestBody(equalToJson(jsonConverter.fromObject(query)))
                    .willReturn(okForContentType(APPLICATION_JSON_VALUE, """
                                [
                                   {
                                      "id":25975,
                                      "profileId":30490363,
                                      "accountHolderName":"Markus Klein",
                                      "ultimateAccountHolderName":"Markus Klein",
                                      "accountNumber":"9600006266608247",
                                      "settlementType":"BALANCE",
                                      "accountFormat":"ACCOUNT_NUMBER",
                                      "active":true,
                                      "bank":{
                                         "id":25,
                                         "bankCode":"084009519",
                                         "swiftCode":null,
                                         "country":"US",
                                         "currency":"USD",
                                         "supportedSchemes":[
                                            "ACH",
                                            "DOMESTIC_WIRE"
                                         ],
                                         "name":"Wise US Inc",
                                         "address":{
                                            "firstLine":"30 W. 26th Street, Sixth Floor",
                                            "postCode":"10010",
                                            "city":"New York",
                                            "country":"US",
                                            "stateCode":"NY"
                                         },
                                         "partner":{
                                            "name":"EVOLVE",
                                            "address":{
                                               "firstLine":"6070 Poplar Ave suite 200",
                                               "postCode":"38119",
                                               "city":"Memphis",
                                               "country":"US",
                                               "stateCode":"TN"
                                            }
                                         },
                                         "metadata":{

                                         },
                                         "features":[
                                            {
                                               "id":1,
                                               "key":"LOCAL_RECEIVE",
                                               "description":"Receive locally",
                                               "supported":true
                                            }
                                         ]
                                      },
                                      "limits":{
                                         "daily":{
                                            "currency":"USD",
                                            "value":null
                                         },
                                         "yearly":{
                                            "currency":"USD",
                                            "value":null
                                         }
                                      },
                                      "deprecated":false,
                                      "allocationTime":"2022-09-02T14:05:44.637Z",
                                      "modificationTime":"2022-09-02T14:05:44.637Z"
                                   }
                                ]
                                """.trim())))
        when:
            def response = client.getAccounts(profileId)
        then:
            response.size() == 1
            response[0].accountHolderName == "Markus Klein"
            response[0].accountNumber == "9600006266608247"
            response[0].active
    }
}
