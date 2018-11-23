package com.transferwise.autotransfer.infrastructure.logging;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.filter.Filter;
import ch.qos.logback.core.spi.FilterReply;

public class RollbarFilter extends Filter<ILoggingEvent> {
	@Override
	public FilterReply decide(ILoggingEvent event) {
		if (Level.INFO.isGreaterOrEqual(event.getLevel())) {
			return FilterReply.DENY;
		}

		return FilterReply.NEUTRAL;
	}
}
