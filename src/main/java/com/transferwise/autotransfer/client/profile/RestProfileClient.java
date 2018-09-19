package com.transferwise.autotransfer.client.profile;

import com.transferwise.autotransfer.config.security.ClientErrorException;
import com.transferwise.common.feign.RetryableOauthErrors;
import com.transferwise.profile.interfaces.Profile;
import lombok.extern.slf4j.Slf4j;
import com.transferwise.profile.interfaces.Profile;

@Slf4j
public class RestProfileClient implements ProfileClient {


	private FeignProfileClient feignProfileClient;

	public RestProfileClient(FeignProfileClient feignProfileClient) {
		this.feignProfileClient = feignProfileClient;
	}

	@Override
	@RetryableOauthErrors
	public Profile getProfileById(Long profileId) {
		try {
			Profile profile = feignProfileClient.getProfile(profileId);
			return profile;
		} catch (ClientErrorException e) {
			if (e.status() == 404) {
				log.error("Profile not founf for profileId : {}", profileId);
			}
			throw e;
		}
	}

	public long getUserIdForProfile(Long profileId) {
		Profile profile = getProfileById(profileId);
		return profile.getUserId();
	}
}
