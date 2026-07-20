package com.finagent.platform.audit.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.finagent.platform.audit.model.AuditTaskState;
import org.junit.jupiter.api.Test;

class AuditTaskStateMachineTest {

    @Test
    void shouldAllowNormalLowRiskFlow() {
        assertThat(AuditTaskStateMachine.canTransition(
                AuditTaskState.UPLOADED,
                AuditTaskState.PARSED)).isTrue();
        assertThat(AuditTaskStateMachine.canTransition(
                AuditTaskState.PARSED,
                AuditTaskState.VALIDATED)).isTrue();
        assertThat(AuditTaskStateMachine.canTransition(
                AuditTaskState.VALIDATED,
                AuditTaskState.ANALYZED)).isTrue();
        assertThat(AuditTaskStateMachine.canTransition(
                AuditTaskState.ANALYZED,
                AuditTaskState.POLICY_CHECKED)).isTrue();
        assertThat(AuditTaskStateMachine.canTransition(
                AuditTaskState.POLICY_CHECKED,
                AuditTaskState.REPORT_GENERATED)).isTrue();
        assertThat(AuditTaskStateMachine.canTransition(
                AuditTaskState.REPORT_GENERATED,
                AuditTaskState.COMPLETED)).isTrue();
    }

    @Test
    void shouldAllowHumanInterventionAndResume() {
        assertThat(AuditTaskStateMachine.canTransition(
                AuditTaskState.PARSED,
                AuditTaskState.WAITING_FOR_HUMAN)).isTrue();
        assertThat(AuditTaskStateMachine.canTransition(
                AuditTaskState.WAITING_FOR_HUMAN,
                AuditTaskState.VALIDATED)).isTrue();
        assertThat(AuditTaskStateMachine.canTransition(
                AuditTaskState.WAITING_FOR_HUMAN,
                AuditTaskState.REPORT_GENERATED)).isTrue();
    }

    @Test
    void shouldRejectSkippedAndTerminalTransitions() {
        assertThatThrownBy(() -> AuditTaskStateMachine.requireAllowed(
                AuditTaskState.UPLOADED,
                AuditTaskState.COMPLETED))
                .isInstanceOf(AuditTaskException.class)
                .extracting("code")
                .isEqualTo("INVALID_AUDIT_STATE_TRANSITION");
        assertThat(AuditTaskStateMachine.canTransition(
                AuditTaskState.COMPLETED,
                AuditTaskState.PARSED)).isFalse();
        assertThat(AuditTaskStateMachine.canTransition(
                AuditTaskState.FAILED,
                AuditTaskState.UPLOADED)).isFalse();
    }
}
