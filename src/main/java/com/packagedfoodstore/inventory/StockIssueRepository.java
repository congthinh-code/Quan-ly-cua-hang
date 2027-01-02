package com.packagedfoodstore.inventory;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

/** Truy cập phiếu xuất kho. */
public interface StockIssueRepository
        extends JpaRepository<StockIssue, Long> {

    Optional<StockIssue> findByIssueCode(String issueCode);

    boolean existsByIssueCode(String issueCode);

    Optional<StockIssue> findByOrderId(String orderId);

    /** Cho biết đơn hàng đã được xuất kho chưa, để không xuất hai lần. */
    boolean existsByOrderId(String orderId);

    List<StockIssue> findAllByOrderByIssueDateDesc();
}
