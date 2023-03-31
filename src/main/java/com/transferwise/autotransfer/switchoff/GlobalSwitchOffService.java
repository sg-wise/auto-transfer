package com.transferwise.autotransfer.switchoff;

import com.transferwise.switchoff.service.SwitchOffService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Component
@Slf4j
@RequiredArgsConstructor
public class GlobalSwitchOffService {
    private final SwitchOffService switchOffService;

    public boolean isOff(AutoTransferSwitchOffContext autoTransferSwitchOffContext) {
        return switchOffService.checkSwitches(autoTransferSwitchOffContext).isOff();
    }
}
