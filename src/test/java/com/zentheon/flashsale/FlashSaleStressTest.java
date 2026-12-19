package com.zentheon.flashsale;

import com.zentheon.flashsale.domain.Product;
import com.zentheon.flashsale.repo.IdempotencyRepository;
import com.zentheon.flashsale.repo.OrderRepository;
import com.zentheon.flashsale.repo.ProductRepository;
import com.zentheon.flashsale.service.CheckoutService;
import com.zentheon.flashsale.service.CheckoutService.CheckoutResult;
import com.zentheon.flashsale.service.CheckoutService.LockingMode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
class FlashSaleStressTest {

    @Autowired ProductRepository products;
    @Autowired OrderRepository orders;
    @Autowired IdempotencyRepository idempotency;
    @Autowired CheckoutService checkout;

    @Test
    void fiveHundredThreadsAgainstTenStock_pessimistic_zeroOversell() throws Exception {
        runContentionTest(LockingMode.PESSIMISTIC);
    }

    @Test
    void fiveHundredThreadsAgainstTenStock_optimistic_zeroOversell() throws Exception {
        runContentionTest(LockingMode.OPTIMISTIC);
    }

    private void runContentionTest(LockingMode mode) throws Exception {
        Product p = products.save(new Product("Drop-Item-" + mode.name(), 10));
        int threads = 500;
        CountDownLatch startGate = new CountDownLatch(1);
        List<Future<Boolean>> futures = new ArrayList<>();
        AtomicInteger replays = new AtomicInteger();

        long t0 = System.nanoTime();
        ExecutorService pool = Executors.newFixedThreadPool(32);
        try {
            for (int i = 0; i < threads; i++) {
                final int idx = i;
                futures.add(pool.submit(() -> {
                    startGate.await();
                    String key = (idx % 50 == 0)
                            ? "replay-key-" + mode.name()
                            : "buyer-key-" + mode.name() + "-" + idx;
                    CheckoutResult res = checkout.checkoutWithRetry(
                            p.getId(), "buyer-" + idx, 1, key, mode);
                    if ("IDEMPOTENT_REPLAY".equals(res.status())) {
                        replays.incrementAndGet();
                    }
                    return res.success() && "CREATED".equals(res.status());
                }));
            }

            startGate.countDown();
            int created = 0;
            for (Future<Boolean> f : futures) {
                if (f.get()) {
                    created++;
                }
            }
            pool.shutdown();
            assertTrue(pool.awaitTermination(30, TimeUnit.SECONDS));

            double elapsedMs = (System.nanoTime() - t0) / 1_000_000.0;
            Product after = products.findById(p.getId())
                    .orElseThrow(() -> new IllegalStateException("Missing product: " + p.getId()));
            long orderCount = orders.countByProductId(p.getId());

            System.out.printf("[%s] created=%d, remainingStock=%d, orders=%d, replays=%d, elapsed=%.2f ms%n",
                    mode, created, after.getStock(), orderCount, replays.get(), elapsedMs);

            assertEquals(10, created);
            assertEquals(0, after.getStock());
            assertEquals(10, orderCount);
        } finally {
            pool.shutdownNow();
        }
    }
}