package com.eldercare.dto;

public record VideoCallRequest(int elderlyId, int durationMinutes, String purpose, String preferredNote) {}

