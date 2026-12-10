package com.eldercare.dto;

import java.time.LocalDate;
import java.util.Set;

public record AdmissionEnrollment(String name, String elderlyCccd, LocalDate birth, String gender, String address,
                  String history, String allergies, String relationship, String familyCccd, String authority,
                  LocalDate starts, LocalDate ends, String care, int roomType, Integer companionRequestId,
                  Set<Integer> services, String proof, String medical) {}
