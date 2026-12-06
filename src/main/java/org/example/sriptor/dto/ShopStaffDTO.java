package org.example.sriptor.dto;

import java.util.UUID;

public record ShopStaffDTO(UUID userId, String name, String email, String role, boolean active) {
    @Override
    public String toString() {
        return name + " (" + role + ")";
    }
}
