package org.example.sriptor.dto;

public record StoreStockDTO(
        String productId,
        String productName,
        String sku,
        int quantity,
        int totalQuantity) {
}
