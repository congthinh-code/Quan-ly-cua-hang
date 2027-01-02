package com.packagedfoodstore.inventory;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Truy cập các lô hàng, gồm truy vấn FEFO có khóa bản ghi. */
public interface BatchRepository extends JpaRepository<Batch, Long> {

    /** Lấy tất cả lô hàng của một sản phẩm. */
    List<Batch> findByProductId(String productId);

    /** Tìm lô hàng theo mã lô. */
    List<Batch> findByBatchCode(String batchCode);

    /** Khóa một lô để không có giao dịch khác xuất cùng lúc. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT b FROM Batch b WHERE b.id = :id")
    Optional<Batch> findByIdForUpdate(@Param("id") Long id);

    // Kiểm tra mã lô đã tồn tại
    boolean existsByBatchCode(String batchCode);

    /** Lấy các lô còn hàng, chưa hết hạn. */
    List<Batch> findByRemainingQuantityGreaterThanAndExpiryDateGreaterThanEqual(
            long quantity,
            LocalDate date);

    /** Lấy các lô theo FEFO và khóa bản ghi khi xuất kho. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        SELECT b FROM Batch b
        WHERE b.productId = :productId
          AND b.remainingQuantity > :quantity
          AND b.expiryDate >= :date
        ORDER BY b.expiryDate ASC
        """)
    List<Batch> findAvailableBatchesForUpdate(
            @Param("productId") String productId,
            @Param("quantity") long quantity,
            @Param("date") LocalDate date);
}
