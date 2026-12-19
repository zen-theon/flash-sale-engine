package com.zentheon.flashsale.api;

import com.zentheon.flashsale.service.CheckoutService;
import com.zentheon.flashsale.service.CheckoutService.CheckoutResult;
import com.zentheon.flashsale.service.CheckoutService.LockingMode;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/orders")
public class OrderController {

    private final CheckoutService checkoutService;

    public OrderController(CheckoutService checkoutService) {
        this.checkoutService = checkoutService;
    }

    public static class OrderRequest {
        private Long productId;
        private String buyerId;
        private int quantity;

        public Long getProductId() { return productId; }
        public void setProductId(Long productId) { this.productId = productId; }
        public String getBuyerId() { return buyerId; }
        public void setBuyerId(String buyerId) { this.buyerId = buyerId; }
        public int getQuantity() { return quantity; }
        public void setQuantity(int quantity) { this.quantity = quantity; }
    }

    @PostMapping
    public ResponseEntity<CheckoutResult> createOrder(
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @RequestParam(defaultValue = "PESSIMISTIC") LockingMode locking,
            @RequestBody OrderRequest req) {
        CheckoutResult res = checkoutService.checkoutWithRetry(
                req.getProductId(), req.getBuyerId(), req.getQuantity(), idempotencyKey, locking);
        if (res.success()) {
            return ResponseEntity.ok(res);
        }
        return ResponseEntity.status(HttpStatus.CONFLICT).body(res);
    }
}