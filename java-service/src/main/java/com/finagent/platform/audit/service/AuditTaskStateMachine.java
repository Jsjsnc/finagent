package com.finagent.platform.audit.service;

import com.finagent.platform.audit.model.AuditTaskState;
import java.util.EnumMap;
import java.util.Map;
import java.util.Set;
import org.springframework.http.HttpStatus;

public final class AuditTaskStateMachine {

    private static final Map<AuditTaskState, Set<AuditTaskState>>
            ALLOWED_TRANSITIONS = buildTransitions();

    private AuditTaskStateMachine() {
    }

    public static boolean canTransition(
            AuditTaskState currentState,
            AuditTaskState targetState) {
        return ALLOWED_TRANSITIONS
                .getOrDefault(currentState, Set.of())
                .contains(targetState);
    }

    public static void requireAllowed(
            AuditTaskState currentState,
            AuditTaskState targetState) {
        if (!canTransition(currentState, targetState)) {
            throw new AuditTaskException(
                    "INVALID_AUDIT_STATE_TRANSITION",
                    HttpStatus.CONFLICT,
                    "审核任务不能从 " + currentState
                            + " 迁移到 " + targetState);
        }
    }

    private static Map<AuditTaskState, Set<AuditTaskState>>
            buildTransitions() {
        Map<AuditTaskState, Set<AuditTaskState>> transitions =
                new EnumMap<>(AuditTaskState.class);
        transitions.put(
                AuditTaskState.UPLOADED,
                Set.of(
                        AuditTaskState.PARSED,
                        AuditTaskState.FAILED,
                        AuditTaskState.CANCELLED));
        transitions.put(
                AuditTaskState.PARSED,
                Set.of(
                        AuditTaskState.VALIDATED,
                        AuditTaskState.WAITING_FOR_HUMAN,
                        AuditTaskState.FAILED,
                        AuditTaskState.CANCELLED));
        transitions.put(
                AuditTaskState.VALIDATED,
                Set.of(
                        AuditTaskState.ANALYZED,
                        AuditTaskState.WAITING_FOR_HUMAN,
                        AuditTaskState.FAILED,
                        AuditTaskState.CANCELLED));
        transitions.put(
                AuditTaskState.ANALYZED,
                Set.of(
                        AuditTaskState.POLICY_CHECKED,
                        AuditTaskState.WAITING_FOR_HUMAN,
                        AuditTaskState.FAILED,
                        AuditTaskState.CANCELLED));
        transitions.put(
                AuditTaskState.POLICY_CHECKED,
                Set.of(
                        AuditTaskState.WAITING_FOR_HUMAN,
                        AuditTaskState.REPORT_GENERATED,
                        AuditTaskState.FAILED,
                        AuditTaskState.CANCELLED));
        transitions.put(
                AuditTaskState.WAITING_FOR_HUMAN,
                Set.of(
                        AuditTaskState.VALIDATED,
                        AuditTaskState.ANALYZED,
                        AuditTaskState.POLICY_CHECKED,
                        AuditTaskState.REPORT_GENERATED,
                        AuditTaskState.FAILED,
                        AuditTaskState.CANCELLED));
        transitions.put(
                AuditTaskState.REPORT_GENERATED,
                Set.of(
                        AuditTaskState.COMPLETED,
                        AuditTaskState.WAITING_FOR_HUMAN,
                        AuditTaskState.FAILED,
                        AuditTaskState.CANCELLED));
        transitions.put(AuditTaskState.COMPLETED, Set.of());
        transitions.put(AuditTaskState.FAILED, Set.of());
        transitions.put(AuditTaskState.CANCELLED, Set.of());
        return Map.copyOf(transitions);
    }
}
