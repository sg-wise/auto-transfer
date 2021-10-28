package com.transferwise.autotransfer.client.systemOption;

import com.transferwise.common.systemoption.domain.ISystemOptionService;
import com.transferwise.common.systemoption.domain.Result;
import com.transferwise.common.systemoption.domain.SystemOption;

import java.util.List;
import java.util.Optional;

public class FakeSystemOptionService implements ISystemOptionService {


	@Override
	public Optional<SystemOption> getActiveOption(String key) {
		return Optional.empty();
	}

	@Override
	public Result save(SystemOption systemOption, boolean keepHistory) {
		return null;
	}

	@Override
	public List<SystemOption> findHistory(String key) {
		return null;
	}

	@Override
	public List<SystemOption> findOptionLike(String key) {
		return null;
	}

	@Override
	public Result saveAsJson(String key, Object value) {
		return null;
	}

	@Override
	public <T> T getFromJsonValue(String key, Class<T> type) {
		return null;
	}

	@Override
	public void deactivateOption(String key) {

	}

	@Override
	public void flushCache() {

	}

	@Override
	public void flushCacheKey(String key) {

	}
}
