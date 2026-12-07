package com.eldercare.dto;

import java.time.LocalDateTime;

public record VideoCallProposal(LocalDateTime scheduledAt, int durationMinutes, String note) {}

