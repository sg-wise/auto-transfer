package com.transferwise.autotransfer.tasks.handler

import com.transferwise.autotransfer.persistence.model.AlipayPlusPartialRefund
import com.transferwise.autotransfer.persistence.repository.AlipayPlusPartialRefundRepository
import com.transferwise.autotransfer.service.messaging.domain.actor.Actor
import com.transferwise.autotransfer.service.messaging.linking.AsyncLinkingClient
import com.transferwise.autotransfer.service.messaging.transfer.AsyncTransferClient
import com.transferwise.bankstatements.events.TransactionCreatedV2
import com.transferwise.fx.payment.SiteCurrency
import spock.lang.Specification

class AlipayPlusRefundLinkingEventHandlerTest extends Specification {

	AlipayPlusPartialRefundRepository repository = Mock()
	AsyncLinkingClient asyncLinkingClient = Mock()
	AsyncTransferClient asyncTransferClient = Mock()

	AlipayPlusRefundLinkingEventHandler handler = new AlipayPlusRefundLinkingEventHandler(
		repository, asyncLinkingClient, asyncTransferClient
	)

	def "handle publishes link and cancel when mapping found"() {
		given:
			def event = anEvent("REF123_PARTIAL_REFUND", 42L, BigDecimal.valueOf(500))
			def mapping = AlipayPlusPartialRefund.builder()
				.refundRequestId("REF123")
				.refundTransferId(999L)
				.build()

		when:
			handler.handle(event)

		then:
			1 * repository.findByRefundRequestId("REF123") >> Optional.of(mapping)

		then:
			1 * asyncLinkingClient.publishCreateLinksCommand(
				999L, 42L, SiteCurrency.USD.name(), 500.0d,
				"Alipay+ partial refund receive link",
				_ as Actor.ServiceActor, true
			)
			1 * asyncTransferClient.publishCancelInitiatedEvent(999L, "apac-partners")
	}

	def "handle skips linking when no mapping found"() {
		given:
			def event = anEvent("REF456_PARTIAL_REFUND", 77L, BigDecimal.valueOf(100))

		when:
			handler.handle(event)

		then:
			1 * repository.findByRefundRequestId("REF456") >> Optional.empty()
			0 * asyncLinkingClient._
			0 * asyncTransferClient._
	}

	def "handle extracts refundRequestId by stripping PARTIAL_REFUND suffix"() {
		given:
			def event = anEvent("LONG_REF_ID_WITH_UNDERSCORES_PARTIAL_REFUND", 1L, BigDecimal.ONE)

		when:
			handler.handle(event)

		then:
			1 * repository.findByRefundRequestId("LONG_REF_ID_WITH_UNDERSCORES") >> Optional.empty()
	}

	static TransactionCreatedV2 anEvent(String externalReference, long id, BigDecimal amount) {
		TransactionCreatedV2.builder()
			.id(id)
			.eventUuid(UUID.randomUUID())
			.currency(SiteCurrency.USD.name())
			.amount(amount)
			.source("ALIPAY_PLUS_JSON")
			.externalReference(externalReference)
			.state("ACTIVE")
			.build()
	}
}
