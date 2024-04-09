package com.transferwise.autotransfer.client.sepa

import com.google.protobuf.ByteString
import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.bankstatements.client.TestBankTransactionsGrpcService
import com.transferwise.bss.grpc.transaction.BankTransactions
import com.transferwise.common.mapper.DefaultJsonConverter
import org.springframework.beans.factory.annotation.Autowired

class SepaClientIntSpec extends BaseIntegrationSpec {

    @Autowired
    private SepaClient sepaClient

    @Autowired
    private DefaultJsonConverter jsonConverter

    private static final TRX_ID = 123

    def cleanup() {
        wireMockServer.resetAll()
    }

    def "isAutomaticReturn should return true if expected metadata exist"() {
        given:
            def dataFields = Map.of("shouldAutoReturn", "true")
            def metadata = Map.of("data", dataFields)
            def metadataJson = jsonConverter.fromObjectToBytes(metadata)

            def transaction = BankTransactions.BankTransaction.newBuilder()
                    .setId(TRX_ID)
                    .setMetadata(ByteString.copyFrom(metadataJson))
                    .build()
            TestBankTransactionsGrpcService.mockFindByIds({ r -> List.of(transaction) })

        when:
            def result = sepaClient.isAutomaticReturn(TRX_ID)
        then:
            result
    }

    def "isAutomaticReturn should return false if expected metadata exist but null"() {
        given:
            def dataFields = Map.of("shouldAutoReturn", "null")
            def metadata = Map.of("data", dataFields)
            def metadataJson = jsonConverter.fromObjectToBytes(metadata)

            def transaction = BankTransactions.BankTransaction.newBuilder()
                    .setId(TRX_ID)
                    .setMetadata(ByteString.copyFrom(metadataJson))
                    .build()
            TestBankTransactionsGrpcService.mockFindByIds({ r -> List.of(transaction) })

        when:
            def result = sepaClient.isAutomaticReturn(TRX_ID)
        then:
            !result
    }

    def "isAutomaticReturn should return false if expected metadata field does not exist"() {
        given:
            def dataFields = Map.of("any", "true")
            def metadata = Map.of("data", dataFields)
            def metadataJson = jsonConverter.fromObjectToBytes(metadata)

            def transaction = BankTransactions.BankTransaction.newBuilder()
                    .setId(TRX_ID)
                    .setMetadata(ByteString.copyFrom(metadataJson))
                    .build()

            TestBankTransactionsGrpcService.mockFindByIds({ r -> List.of(transaction) })

        when:
            def result = sepaClient.isAutomaticReturn(TRX_ID)
        then:
            !result
    }

    def "isAutomaticReturn should return false if data metadata field is null"() {
        given:
            def metadata = new HashMap<>()
            metadata.put("data", null)
            def metadataJson = jsonConverter.fromObjectToBytes(metadata)

            def transaction = BankTransactions.BankTransaction.newBuilder()
                    .setId(TRX_ID)
                    .setMetadata(ByteString.copyFrom(metadataJson))
                    .build()

            TestBankTransactionsGrpcService.mockFindByIds({ r -> List.of(transaction) })

        when:
            def result = sepaClient.isAutomaticReturn(TRX_ID)
        then:
            !result
    }

    def "isAutomaticReturn should return false if metadata does not exist"() {
        given:
            def transaction = BankTransactions.BankTransaction.newBuilder()
                    .setId(TRX_ID)
                    .build()

            TestBankTransactionsGrpcService.mockFindByIds({ r -> List.of(transaction) })

        when:
           def result = sepaClient.isAutomaticReturn(TRX_ID)
        then:
            !result
    }
}
