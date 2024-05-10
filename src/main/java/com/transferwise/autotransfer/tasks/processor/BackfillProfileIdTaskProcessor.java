package com.transferwise.autotransfer.tasks.processor;

import com.transferwise.autotransfer.persistence.model.AutoTransfer;
import com.transferwise.autotransfer.persistence.repository.AutoTransferRepository;
import com.transferwise.autotransfer.util.DefaultJsonConverter;
import com.transferwise.common.baseutils.jackson.JsonConverter;
import com.transferwise.tasks.domain.ITask;
import com.transferwise.tasks.handler.interfaces.ISyncTaskProcessor;
import com.wise.balance.interfaces.event.v2.DepositEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@RequiredArgsConstructor
@Service
@Slf4j
public class BackfillProfileIdTaskProcessor implements ISyncTaskProcessor {

	private final AutoTransferRepository autoTransferRepository;
	private final JsonConverter jsonConverter = DefaultJsonConverter.instance();

	@Override
	public ProcessResult process(ITask task) {
		try {
			log.info("Processing back-fill profileId task");
			int page = 0;
			while (page < 10000) {
				var autoTransferPage = autoTransferRepository.findAll(PageRequest.of(page, 100));
				if (autoTransferPage.hasContent()) {
					log.info("Back-filling profileId page:{}", page);
					backfillProfileId(autoTransferPage);
				} else {
					break;
				}
				page++;
			}
		} catch (Exception ex) {
			log.warn("Error occurred while back-filling profileId for taskId={}", task.getId(), ex);
		}
		return new ProcessResult().setResultCode(ProcessResult.ResultCode.DONE);
	}

	public void backfillProfileId(Page<AutoTransfer> autoTransferPage) {
		try {
			autoTransferRepository.saveAll(autoTransferPage.stream().filter(t -> t.getProfileId() == null).map(t -> {
				var depositEvent = jsonConverter.toObject(t.getSourceEventMetadata(), DepositEvent.class);
				return t.toBuilder().profileId(depositEvent.getProfileId()).build();
			}).toList());
		} catch (Exception ex) {
			log.warn("Error occurred while back-filling profileIds", ex);
		}
	}
}
