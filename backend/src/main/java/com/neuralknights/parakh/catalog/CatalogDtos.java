package com.neuralknights.parakh.catalog;

/** DTOs for public catalog lookup APIs (/specialties and /procedures). */
public final class CatalogDtos {

    private CatalogDtos() {}

    public record SpecialtyDto(
            String code,
            String nameEn,
            String nameHi
    ) {}

    public record ProcedureDto(
            String code,
            String nameEn,
            String nameHi,
            String specialty,
            String type,
            int typicalStayDays
    ) {}
}
