package com.zentheon.flashsale.domain;

import jakarta.persistence.*;

@Entity
@Table(name = "idempotency_keys")
public class IdempotencyRecord {
    @Id
    private String idempotencyKey;

    private Long orderId;

    protected IdempotencyRecord() {}

    public IdempotencyRecord(String idempotencyKey, Long orderId) {
        this.idempotencyKey = idempotencyKey;
        this.orderId = orderId;
    }

    public String getIdempotencyKey() { return idempotencyKey; }
    public Long getOrderId() { return orderId; }
}