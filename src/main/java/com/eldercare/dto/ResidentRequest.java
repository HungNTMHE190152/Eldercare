package com.eldercare.dto;

import java.time.LocalDate;

public record ResidentRequest(String type, String reason, LocalDate requestedEnd, Integer roomType) {}
