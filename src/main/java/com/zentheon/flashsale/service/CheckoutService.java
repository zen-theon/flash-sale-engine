package com.zentheon.flashsale.service;

import com.zentheon.flashsale.domain.IdempotencyRecord;
import com.zentheon.flashsale.domain.OrderRecord;
import com.zentheon.flashsale.domain.Product;
import com.zentheon.flashsale.repo.IdempotencyRepository;
import com.zentheon.flashsale.repo.OrderRepository;
import com.zentheon.flashsale.repo.ProductRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.Optional;

@Service
public class CheckoutService {

    public enum LockingMode { PESSIMISTIC, OPTIMISTIC }

    public static final class CheckoutResult {
        private final boolean success;
        private final Long orderId;
        private final String status;

        public CheckoutResult(boolean success, Long orderId, String status) {
            this.success = success;
            this.orderId = orderId;
            this.status = status;
        }

        public boolean success() { return success; }
        public Long orderId() { return orderId; }
        public String status() { return status; }
    }

    private final ProductRepository products;
    private final OrderRepository orders;
    private final IdempotencyRepository idempotency;
    private final TransactionTemplate txTemplate;

    public CheckoutService(ProductRepository products,
                           OrderRepository orders,
                           IdempotencyRepository idempotency,
                           PlatformTransactionManager txManager) {
        this.products = products;
        this.orders = orders;
        this.idempotency = idempotency;
        this.txTemplate = new TransactionTemplate(txManager);
        this.txTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRED);
    }

    public CheckoutResult checkoutWithRetry(Long productId, String buyerId, int qty,
                                            String idempotencyKey, LockingMode mode) {
        int maxAttempts = (mode == LockingMode.OPTIMISTIC) ? 8 : 2;
        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            try {
                CheckoutResult result = txTemplate.execute(
                        status -> checkoutOnce(productId, buyerId, qty, idempotencyKey, mode)
                );
                if (result != null) {
                    return result;
                }
            } catch (ObjectOptimisticLockingFailureException | DataIntegrityViolationException ex) {
                Optional<IdempotencyRecord> existing = idempotency.findById(idempotencyKey);
                if (existing.isPresent()) {
                    return new CheckoutResult(true, existing.get().getOrderId(), "IDEMPOTENT_REPLAY");
                }
                if (attempt == maxAttempts) {
                    return new CheckoutResult(false, null, "CONFLICT_RETRY_EXHAUSTED");
                }
            }
        }
        return new CheckoutResult(false, null, "CONFLICT");
    }

    private CheckoutResult checkoutOnce(Long productId, String buyerId, int qty,
                                        String idempotencyKey, LockingMode mode) {
        Optional<IdempotencyRecord> cached = idempotency.findById(idempotencyKey);
        if (cached.isPresent()) {
            return new CheckoutResult(true, cached.get().getOrderId(), "IDEMPOTENT_REPLAY");
        }

        Product product = (mode == LockingMode.PESSIMISTIC)
                ? products.findByIdForUpdate(productId).orElseThrow(() -> new IllegalArgumentException("Product not found: " + productId))
                : products.findById(productId).orElseThrow(() -> new IllegalArgumentException("Product not found: " + productId));

        if (product.getStock() < qty) {
            return new CheckoutResult(false, null, "OUT_OF_STOCK");
        }

        product.setStock(product.getStock() - qty);
        products.save(product);

        OrderRecord saved = orders.save(new OrderRecord(productId, buyerId, qty, mode.name()));
        idempotency.saveAndFlush(new IdempotencyRecord(idempotencyKey, saved.getId()));

        return new CheckoutResult(true, saved.getId(), "CREATED");
    }
}

