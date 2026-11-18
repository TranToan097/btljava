package com.fruitvending.model;

public class DispenseResult {
    public enum Status {
        OK,
        JAM,
        ERROR
    }

    private String reqId;
    private Status status;
    private long elapsedMs;
    private String message;

    public DispenseResult() {
    }

    public DispenseResult(String reqId, Status status, long elapsedMs, String message) {
        this.reqId = reqId;
        this.status = status;
        this.elapsedMs = elapsedMs;
        this.message = message;
    }

    public String getReqId() {
        return reqId;
    }

    public void setReqId(String reqId) {
        this.reqId = reqId;
    }

    public Status getStatus() {
        return status;
    }

    public void setStatus(Status status) {
        this.status = status;
    }

    public long getElapsedMs() {
        return elapsedMs;
    }

    public void setElapsedMs(long elapsedMs) {
        this.elapsedMs = elapsedMs;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }
}
