package com.transferwise.autotransfer.client.ninjas;

import com.transferwise.ninjas.interfaces.TagDto;

import java.util.List;

public interface NinjasClient {
	List<TagDto> getUserTags(long userId);
}
