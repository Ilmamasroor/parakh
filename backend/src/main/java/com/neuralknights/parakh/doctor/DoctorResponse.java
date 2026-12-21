package com.neuralknights.parakh.doctor;

public record DoctorResponse(
    Long id,
    String name,
    String specialty,
    String qualification,
    Long facilityId,
    String facilityName,
    Double distanceKm,
    String opdDays,
    String opdTime,
    Long consultFee,
    String languages,
    boolean synthetic
) {}
