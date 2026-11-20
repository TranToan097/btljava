package com.fruitvending.model;

/**
 * Trang thai van hanh tap trung cua may ban trai cay tu dong.
 */
public enum MachineState {
    IDLE,
    AWAITING_PAYMENT,
    DISPENSING,
    OUT_OF_STOCK,
    ERROR_JAMMED,
    MAINTENANCE,
    DISCONNECTED
}
