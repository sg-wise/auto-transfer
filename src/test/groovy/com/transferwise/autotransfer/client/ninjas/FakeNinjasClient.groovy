package com.transferwise.autotransfer.client.ninjas

import com.transferwise.common.domain.Country
import com.transferwise.ninjas.interfaces.Recipient
import com.transferwise.ninjas.interfaces.TagDto
import org.assertj.core.util.Lists

class FakeNinjasClient implements NinjasClient {

	@Override
	List<TagDto> getUserTags(long userId) {
		return Lists.emptyList();
	}
}
