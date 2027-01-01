package com.packagedfoodstore.inventory.dto;

import java.time.LocalDate;

public record BatchImportRequest(
        String productId,
        String batchCode,
        LocalDate importDate,
        LocalDate manufactureDate,
        LocalDate expiryDate,
        long quantity) {
}
