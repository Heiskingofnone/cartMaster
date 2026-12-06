package org.example.sriptor.dto;

public record StoreDTO(String id, String name, String location, String currency, boolean warehouse) {
    public StoreDTO(String id, String name, String location, String currency) {
        this(id, name, location, currency, false);
    }

    @Override
    public String toString() {
        return warehouse ? name + " (Warehouse)" : name;
    }
}
