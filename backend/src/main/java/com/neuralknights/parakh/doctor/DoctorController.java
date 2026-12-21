package com.neuralknights.parakh.doctor;

import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/doctors")
public class DoctorController {

    private final DoctorRepository repository;

    public DoctorController(DoctorRepository repository) {
        this.repository = repository;
    }

    @GetMapping
    public Map<String, List<DoctorResponse>> getDoctors(
            @RequestParam(required = false) String specialty,
            @RequestParam(required = false) Long facilityId,
            @RequestParam(required = false) Double lat,
            @RequestParam(required = false) Double lng) {

        if ((lat == null) != (lng == null)) {
            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "lat and lng must be provided together"
            );
        }

        if (lat != null && (Double.isNaN(lat) || Double.isInfinite(lat) || lat < -90 || lat > 90)) {
            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST, "Invalid latitude"
            );
        }

        if (lng != null && (Double.isNaN(lng) || Double.isInfinite(lng) || lng < -180 || lng > 180)) {
            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST, "Invalid longitude"
            );
        }

        List<DoctorResponse> doctors =
            repository.findDoctors(specialty, facilityId, lat, lng);

        return Map.of("items", doctors);
    }
}
