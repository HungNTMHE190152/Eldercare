package com.eldercare.dto;

import java.time.LocalDate;

public record EquipmentDetails(String name, String category, String manufacturer, String model,
                               String serialNumber, LocalDate purchaseDate, LocalDate warrantyExpiry,
                               Integer floor, Integer room, String status) {}
