package com.zentheon.flashsale.repo;

import com.zentheon.flashsale.domain.OrderRecord;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OrderRepository extends JpaRepository<OrderRecord, Long> {
    long countByProductId(Long productId);
}