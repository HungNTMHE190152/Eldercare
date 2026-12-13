package com.eldercare.dto;

import java.time.LocalDateTime;

public record VideoCallRequest(int elderlyId, LocalDateTime scheduledAt, int durationMinutes, String purpose, String note) {}
