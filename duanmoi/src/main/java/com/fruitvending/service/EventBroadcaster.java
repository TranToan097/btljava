package com.fruitvending.service;

@FunctionalInterface
public interface EventBroadcaster {
    void broadcast(String eventType, Object data);
}
