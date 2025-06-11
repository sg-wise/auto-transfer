package com.transferwise.autotransfer.tasks.handler;

import com.google.common.base.Preconditions;
import com.transferwise.autotransfer.client.payoutcoordinator.PayoutCoordinatorClient;
import com.transferwise.autotransfer.persistence.model.BalanceDepositWithdrawal;
import com.transferwise.autotransfer.persistence.repository.BalanceDepositWithdrawalRepository;
import com.transferwise.autotransfer.service.messaging.linking.AsyncLinkingClient;
import com.transferwise.bankstatements.events.TransactionCreatedV2;
import com.transferwise.ninjas.interfaces.payout.enums.TransferMethod;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

@Slf4j
@Component
@RequiredArgsConstructor
public class TransactionCreatedV2EventHandler {

	private final BalanceDepositWithdrawalRepository balanceDepositWithdrawalRepository;

	private final PayoutCoordinatorClient payoutCoordinatorClient;
	private final AsyncLinkingClient asyncLinkingClient;

	@Transactional(rollbackFor = {Exception.class})
	public void handle(TransactionCreatedV2 event) {
		log.info("Processing TransactionCreatedV2 event with id={}", event.getId());

		Long withdrawalTransactionId = Long.parseLong(event.getLinkingObjectId());

		balanceDepositWithdrawalRepository.findFirstByWithdrawalTransactionIdOrderByIdDesc(withdrawalTransactionId)
				.ifPresent(balanceDepositWithdrawal -> initiateLinking(event, balanceDepositWithdrawal));
	}

	private void initiateLinking(TransactionCreatedV2 event, BalanceDepositWithdrawal balanceDepositWithdrawal) {
		Long bankTransactionId = event.getId();
		String bankTransactionCurrency = event.getCurrency();
		BigDecimal bankTransactionAmount = event.getAmount();

		Long depositTransferId = balanceDepositWithdrawal.getDepositTransferId();

		log.info("Initiate linking for TransactionCreatedV2 event with id={} and balanceDepositWithdrawal with withdrawalTransactionId={}, depositTransferId={}", bankTransactionId, balanceDepositWithdrawal.getWithdrawalTransactionId(), depositTransferId);

		PayoutCoordinatorClient.PayoutInstructionDto poi = payoutCoordinatorClient.getPayoutInstructionsByFlow(PayoutCoordinatorClient.FlowType.TARGET, depositTransferId).stream()
				.filter(this::isValidPoi)
				.findFirst()
				.orElseThrow(() -> new IllegalArgumentException("Linking failed as no valid payout instruction was found for depositTransferId=" + depositTransferId));

		Long poiId = poi.getId();
		String poiCurrency = poi.getCurrencyCode();
		BigDecimal poiAmount = poi.getAmount();

		Preconditions.checkArgument(bankTransactionCurrency.equalsIgnoreCase(poiCurrency), "Linking failed between poiId=%d and bankTransactionId=%d as bankTransactionCurrency=%s does not match poiCurrency=%s", poiId, bankTransactionId, bankTransactionCurrency, poiCurrency);
		Preconditions.checkArgument(bankTransactionAmount.compareTo(poiAmount) == 0, "Linking failed between poiId=%d and bankTransactionId=%d as bankTransactionAmount=%d does not match poiAmount=%d", poiId, bankTransactionId, bankTransactionAmount.doubleValue(), poiAmount.doubleValue());

		asyncLinkingClient.publishCreateLinksCommandForPoiBounce(poiId, bankTransactionId, bankTransactionCurrency, bankTransactionAmount.doubleValue());
	}

	private boolean isValidPoi(PayoutCoordinatorClient.PayoutInstructionDto poi) {
		return TransferMethod.BALANCE.name().equalsIgnoreCase(poi.getTransferMethod())
				&& PayoutCoordinatorClient.State.TRANSFERRED.name().equalsIgnoreCase(poi.getState());
	}
}
