package com.transferwise.autotransfer.client.ninjas

import com.transferwise.ninjas.interfaces.TagDto
import org.assertj.core.util.Lists

class FakeNinjasClient implements NinjasClient {

	@Override
	List<TagDto> getUserTags(long userId) {
		return Lists.emptyList();
	}

	@Override
	Optional<String> getSenderName(Long transferId) {
		return Optional.empty();
	}

	@Override
	Optional<String> addTransferTag(Long transferId, String tag) {
		return Optional.empty();
	}

	@Override
	Optional<AddBankTransactionTagResponse> addBankTransactionTag(Long transferId, String tag) {
		return Optional.empty();
	}
}
