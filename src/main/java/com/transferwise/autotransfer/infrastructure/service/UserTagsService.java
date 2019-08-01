package com.transferwise.autotransfer.infrastructure.service;

import com.google.common.collect.ImmutableList;
import com.transferwise.autotransfer.client.ninjas.NinjasClient;
import com.transferwise.ninjas.interfaces.TagDto;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

import static java.util.stream.Collectors.toList;

@Service
@RequiredArgsConstructor
public class UserTagsService {

	private static final List<String> PROBLEMATIC_LOSS_TAGS = ImmutableList.of(
			"problematic-ach-nsf-loss",
			"problematic-cb",
			"ops-oops");

	private final NinjasClient ninjasClient;

	public boolean hasUserAnyProblematicLossTag(long userId) {
		try {
			return getUserTags(userId).stream().anyMatch(PROBLEMATIC_LOSS_TAGS::contains);
		} catch (Exception e) {
			// we are not sure so answer yes
			return true;
		}
	}

	public List<String> getUserTags(long userId) {
		return ninjasClient.getUserTags(userId).stream().map(TagDto::getName).collect(toList());
	}
}
