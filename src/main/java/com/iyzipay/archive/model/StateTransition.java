package com.iyzipay.archive.model;

import java.io.Serializable;
import java.util.Objects;

public class StateTransition implements Serializable {

    private static final long serialVersionUID = 1L;

    private String transitionId;
    private String fromState;
    private String toState;
    private String operation;
    private String operator;
    private String reason;
    private Long transitionTime;
    private String source;

    public String getTransitionId() {
        return transitionId;
    }

    public void setTransitionId(String transitionId) {
        this.transitionId = transitionId;
    }

    public String getFromState() {
        return fromState;
    }

    public void setFromState(String fromState) {
        this.fromState = fromState;
    }

    public String getToState() {
        return toState;
    }

    public void setToState(String toState) {
        this.toState = toState;
    }

    public String getOperation() {
        return operation;
    }

    public void setOperation(String operation) {
        this.operation = operation;
    }

    public String getOperator() {
        return operator;
    }

    public void setOperator(String operator) {
        this.operator = operator;
    }

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }

    public Long getTransitionTime() {
        return transitionTime;
    }

    public void setTransitionTime(Long transitionTime) {
        this.transitionTime = transitionTime;
    }

    public String getSource() {
        return source;
    }

    public void setSource(String source) {
        this.source = source;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        StateTransition that = (StateTransition) o;
        return Objects.equals(transitionId, that.transitionId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(transitionId);
    }

    public String toCanonicalString() {
        return String.format("%s|%s|%s|%s|%s|%d",
                transitionId, fromState, toState, operation, operator, transitionTime);
    }
}
