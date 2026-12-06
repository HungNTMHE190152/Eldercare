package com.eldercare.dto;

import java.time.LocalDateTime;

public record CareTaskAssignment(int employee, String title, String type, String description, String shift, LocalDateTime at) {}
