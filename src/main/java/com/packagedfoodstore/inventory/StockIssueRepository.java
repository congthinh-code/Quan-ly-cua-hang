package com.packagedfoodstore.inventory;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface StockIssueRepository
        extends JpaRepository<StockIssue, Long> {

    Optional<StockIssue> findByIssueCode(String issueCode);

    boolean existsByIssueCode(String issueCode);

    Optional<StockIssue> findByOrderId(String orderId);

    boolean existsByOrderId(String orderId);

    List<StockIssue> findAllByOrderByIssueDateDesc();
}
