package com.transferwise.autotransfer.client.ninjas;

import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.ninjas.interfaces.Recipient;
import com.transferwise.ninjas.interfaces.TagDto;

import java.util.List;

public interface NinjasClient {
	Recipient getDefaultRecipientForUser(Long userId, SiteCurrency currency);
	List<TagDto> getUserTags(long userId);
}
