package com.transferwise.autotransfer.client.ninjas

import com.transferwise.common.domain.Country
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.ninjas.interfaces.Recipient
import com.transferwise.ninjas.interfaces.TagDto
import org.assertj.core.util.Lists

class FakeNinjasClient implements NinjasClient {

	@Override
	Recipient getDefaultRecipientForUser(Long userId, SiteCurrency currency) {
		Recipient recipient = new Recipient()
		recipient.setCountryIso2Code(Country.IN.countryISO2code())
		recipient.setOwnerProfileId(1000L)
		recipient.setOwnerUserId(1L)
		recipient.ownRecipient = true
		return recipient
	}

	@Override
	Recipient getRecipient(long recipientId) {
		Recipient recipient = new Recipient()
		recipient.id = recipientId
		recipient.setCountryIso2Code(Country.SG.countryISO2code())
		recipient.setOwnerProfileId(1000L)
		recipient.setOwnerUserId(1L)
		recipient.ownRecipient = true
		return recipient
	}

	@Override
	List<TagDto> getUserTags(long userId) {
		return Lists.emptyList();
	}

	@Override
	void addTransferTag(Long transferId, String tagName) {
	}
}