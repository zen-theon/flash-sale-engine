package com.zentheon.flashsale.domain;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "orders")
public class OrderRecord {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long productId;
    private String buyerId;
    private int quantity;
    private String lockingMode;
    private Instant createdAt = Instant.now();

    protected OrderRecord() {}

    public OrderRecord(Long productId, String buyerId, int quantity, String lockingMode) {
        this.productId = productId;
        this.buyerId = buyerId;
        this.quantity = quantity;
        this.lockingMode = lockingMode;
    }

    public Long getId() { return id; }
    public Long getProductId() { return productId; }
    public String getBuyerId() { return buyerId; }
    public int getQuantity() { return quantity; }
    public String getLockingMode() { return lockingMode; }
}