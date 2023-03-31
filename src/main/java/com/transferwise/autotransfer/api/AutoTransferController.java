package com.transferwise.autotransfer.api;

import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;


@RestController
@Slf4j
public class AutoTransferController {

	@GetMapping(path = "ping")
	public String ping() {
		return "Hello " + SecurityContextHolder.getContext().getAuthentication().getPrincipal().toString();
	}

	@RequestMapping("/")
	public String index() {
        return "Greetings from Auto Transfer Service!";
	}
}
