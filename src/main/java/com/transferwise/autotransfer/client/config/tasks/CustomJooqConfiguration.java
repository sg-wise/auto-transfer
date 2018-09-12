package com.transferwise.autotransfer.client.config.tasks;

import org.jooq.conf.MappedSchema;
import org.jooq.conf.RenderMapping;
import org.jooq.conf.Settings;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Jooq mapping for twtasks.
 */
@Configuration
public class CustomJooqConfiguration {

	@Bean
	public Settings settings() {
		return new Settings().withRenderMapping(
				new RenderMapping().withSchemata(new MappedSchema().withInput("tw_tasks").withOutput("public"))
		);
	}
}
