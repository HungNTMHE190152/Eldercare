package com.eldercare.dto;

public record AdmissionChange(String action, String note, Integer bed, String proof, String medical, Integer targetRoomType,
                              Integer transferId) {
    public AdmissionChange(String action, String note, Integer bed, String proof, String medical, Integer targetRoomType) {
        this(action, note, bed, proof, medical, targetRoomType, null);
    }

    public AdmissionChange(String action, String note, Integer bed, String proof, String medical) {
        this(action, note, bed, proof, medical, null);
    }
}
