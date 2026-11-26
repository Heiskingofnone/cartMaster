package org.example.sriptor.dto;

public record StoreDTO(String id, String name, String location, String currency) {
    @Override
    public String toString() {
        return name;
    }
}
