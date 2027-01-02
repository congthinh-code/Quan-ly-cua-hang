package com.packagedfoodstore.inventory;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

/** Truy cập chi tiết phiếu xuất. */
public interface StockIssueDetailRepository
        extends JpaRepository<StockIssueDetail, Long> {

    List<StockIssueDetail> findByStockIssueId(Long stockIssueId);

    List<StockIssueDetail> findByBatchId(Long batchId);
}
