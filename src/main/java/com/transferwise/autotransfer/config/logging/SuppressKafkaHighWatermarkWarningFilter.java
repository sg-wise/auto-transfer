package com.transferwise.autotransfer.config.logging;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.turbo.TurboFilter;
import ch.qos.logback.core.spi.FilterReply;
import org.slf4j.Marker;

/**
 * Suppresses the benign "Not updating high watermark" warning from Kafka's OffsetFetcherUtils
 * that occurs during consumer rebalances (e.g. canary deployments).
 *
 * <p>Workaround until upstream fix: https://issues.apache.org/jira/browse/KAFKA-20449</p>
 */
public class SuppressKafkaHighWatermarkWarningFilter extends TurboFilter {

  private static final String LOGGER_NAME =
    "org.apache.kafka.clients.consumer.internals.OffsetFetcherUtils";
  private static final String MESSAGE_SUBSTRING = "Not updating high watermark";

  @Override
  public FilterReply decide(Marker marker, Logger logger, Level level,
                            String format, Object[] params, Throwable t) {
    if (level == Level.WARN
      && logger != null
      && LOGGER_NAME.equals(logger.getName())
      && format != null
      && format.contains(MESSAGE_SUBSTRING)) {
      return FilterReply.DENY;
    }
    return FilterReply.NEUTRAL;
  }
}
