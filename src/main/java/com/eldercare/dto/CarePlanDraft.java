package com.eldercare.dto;

import java.time.LocalDate;

public record CarePlanDraft(String title, String description, LocalDate starts, LocalDate ends) {}
