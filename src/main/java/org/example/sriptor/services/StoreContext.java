package org.example.sriptor.services;

import org.example.sriptor.dto.StoreDTO;

public final class StoreContext {
    private static volatile StoreDTO selectedStore;

    private StoreContext() {
    }

    public static StoreDTO getSelectedStore() {
        return selectedStore;
    }

    public static void setSelectedStore(StoreDTO store) {
        selectedStore = store;
    }
}
