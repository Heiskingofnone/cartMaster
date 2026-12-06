package org.example.sriptor.dto;

public record TransferHistoryDTO(
        String transferDate,
        String productName,
        String fromShop,
        String toShop,
        int quantity,
        String createdBy,
        String note) {
}
