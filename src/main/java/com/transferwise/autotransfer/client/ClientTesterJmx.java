package com.transferwise.autotransfer.client;

import com.transferwise.autotransfer.client.profile.ProfileClient;
import com.transferwise.autotransfer.infrastructure.service.AuthenticationService;
import com.transferwise.autotransfer.infrastructure.service.UserTagsService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jmx.export.annotation.ManagedOperation;
import org.springframework.jmx.export.annotation.ManagedResource;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Controller;

import static java.util.stream.Collectors.joining;

@Controller
@ManagedResource("com.transferwise.autotransfer:name=ClientTester")
public class ClientTesterJmx {

	@Autowired
	@Qualifier("cached")
	ProfileClient profileClient;

	@Autowired
	AuthenticationService authenticationService;

	@Autowired
	UserTagsService userTagsService;

	@ManagedOperation
	public String getUserIdByProfile(long profileId) {
		return "UserId: " + profileClient.getProfileById(profileId).getUserId();
	}

	@ManagedOperation
	public String getMyPrincipal() {
		return SecurityContextHolder.getContext().getAuthentication().getPrincipal().toString();
	}

	@ManagedOperation
	public String getMyUserId() {
		return String.valueOf(authenticationService.currentUserId());
	}

	@ManagedOperation
	public String getMyAuthorities() {
		return SecurityContextHolder.getContext().getAuthentication().getAuthorities().stream()
				.map(GrantedAuthority::getAuthority).collect(joining(","));
	}

	@ManagedOperation
	public String tagList(long userId) {
		return userTagsService.getUserTags(userId).stream().collect(joining(","));
	}
}
