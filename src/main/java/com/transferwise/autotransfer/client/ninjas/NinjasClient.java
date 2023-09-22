package com.transferwise.autotransfer.client.ninjas;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.transferwise.ninjas.interfaces.TagDto;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Optional;

public interface NinjasClient {
	List<TagDto> getUserTags(long userId);
	Optional<String> getSenderName(Long transferId);
    Optional<AddTransferTagResponse> addTransferTag(Long transferId, String tag);
	Optional<AddBankTransactionTagResponse> addBankTransactionTag(Long bankTransactionId, String tag);

	@Data
	@Builder
	@NoArgsConstructor
	@AllArgsConstructor
	@JsonIgnoreProperties(ignoreUnknown = true)
	class SenderNameResponse {
		String senderName;
	}

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonIgnoreProperties(ignoreUnknown = true)
    class AddTransferTagRequest {
        String name;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonIgnoreProperties(ignoreUnknown = true)
    class AddTransferTagResponse {
        Boolean success;
    }

	@Data
	@Builder
	@NoArgsConstructor
	@AllArgsConstructor
	@JsonIgnoreProperties(ignoreUnknown = true)
	class AddBankTransactionTagRequest {
		String name;
	}

	@Data
	@Builder
	@NoArgsConstructor
	@AllArgsConstructor
	@JsonIgnoreProperties(ignoreUnknown = true)
	class AddBankTransactionTagResponse {
		Boolean success;
	}
}
