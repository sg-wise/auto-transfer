package com.transferwise.autotransfer.client.bss;

import com.fasterxml.jackson.databind.JsonNode;
import com.transferwise.autotransfer.util.DefaultJsonConverter;
import com.transferwise.bss.grpc.transaction.BankTransactions;
import com.transferwise.common.baseutils.jackson.JsonConverter;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Optional;

@Component
@RequiredArgsConstructor
public class BssTransactionHelper {

    private static final String DATA_METADATA_KEY = "data";

    private final JsonConverter jsonConverter = DefaultJsonConverter.instance();

    public Optional<JsonNode> parseMetadataDataField(BankTransactions.BankTransaction transaction) {
        String metadata = transaction.getMetadata().toStringUtf8();
        if (metadata.isBlank()) {
            return Optional.empty();
        }

        var metadataJson = jsonConverter.toObject(metadata, JsonNode.class);
        if (metadataJson == null || metadataJson.isNull()) {
            return Optional.empty();
        }

        return Optional.ofNullable(metadataJson.get(DATA_METADATA_KEY))
            .filter(dataField -> !dataField.isNull() && !dataField.isEmpty());
    }
}
