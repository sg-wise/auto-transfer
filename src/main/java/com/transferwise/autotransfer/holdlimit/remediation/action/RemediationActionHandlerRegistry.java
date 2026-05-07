package com.transferwise.autotransfer.holdlimit.remediation.action;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Registry for looking up action handlers by action class.
 * <p>
 * Spring auto-wires all RemediationActionHandler beans and builds a lookup map.
 * RemediationOrchestrationService uses this registry to dispatch actions to their handlers.
 */
@Slf4j
@Component
public class RemediationActionHandlerRegistry {

    private final Map<Class<? extends RemediationAction>, RemediationActionHandler<?>> handlers;

    public RemediationActionHandlerRegistry(List<RemediationActionHandler<?>> handlerList) {
        this.handlers = handlerList.stream()
            .collect(Collectors.toMap(
                RemediationActionHandler::getSupportedActionClass,
                Function.identity()
            ));

        log.info("Registered {} action handlers: {}",
            handlers.size(),
            handlers.keySet().stream().map(Class::getSimpleName).collect(Collectors.joining(", "))
        );
    }

    /**
     * Get handler for an action.
     *
     * @param action The action
     * @param <T> The action type
     * @return The handler for the action
     * @throws IllegalStateException if no handler registered for action class
     */
    @SuppressWarnings("unchecked")
    public <T extends RemediationAction> RemediationActionHandler<T> getHandler(T action) {
        RemediationActionHandler<?> handler = handlers.get(action.getClass());
        if (handler == null) {
            throw new IllegalStateException("No action handler registered for action class: " + action.getClass().getSimpleName());
        }
        return (RemediationActionHandler<T>) handler;
    }
}