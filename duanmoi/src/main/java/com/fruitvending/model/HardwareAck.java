package com.fruitvending.model;

import java.util.Map;

public class HardwareAck {
    private String reqId;
    private boolean ok;
    private String message;
    private Map<String, Object> data;

    public HardwareAck() {
    }

    public HardwareAck(String reqId, boolean ok, String message, Map<String, Object> data) {
        this.reqId = reqId;
        this.ok = ok;
        this.message = message;
        this.data = data;
    }

    public String getReqId() {
        return reqId;
    }

    public void setReqId(String reqId) {
        this.reqId = reqId;
    }

    public boolean isOk() {
        return ok;
    }

    public void setOk(boolean ok) {
        this.ok = ok;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public Map<String, Object> getData() {
        return data;
    }

    public void setData(Map<String, Object> data) {
        this.data = data;
    }
}
