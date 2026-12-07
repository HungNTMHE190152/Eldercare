package com.eldercare.service;

import com.eldercare.repository.CatalogRepository;
import com.eldercare.utils.Database;

import java.sql.SQLException;
import java.util.Map;

/**
 * Data for the public home, facilities and prices pages.
 */
public final class CatalogService {
    private final CatalogRepository catalog = new CatalogRepository();

    public Map<String, Object> load() throws SQLException {
        try (var connection = Database.connect()) {
            return Map.of(
                    "rooms", catalog.roomTypes(connection),
                    "services", catalog.services(connection),
                    "buildings", catalog.buildings(connection),
                    "equipment", catalog.equipment(connection),
                    "specialties", catalog.specialties(connection));
        }
    }
}
