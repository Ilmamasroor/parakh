package com.neuralknights.parakh.catalog;

import com.neuralknights.parakh.catalog.CatalogDtos.ProcedureDto;
import com.neuralknights.parakh.catalog.CatalogDtos.SpecialtyDto;
import com.neuralknights.parakh.common.ApiException;
import java.util.List;
import java.util.Locale;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/** Service for public specialty and procedure catalog lookups. */
@Service
public class CatalogService {

    private static final int MAX_CODE_LENGTH = 40;
    private static final int MAX_QUERY_LENGTH = 100;

    private final CatalogRepository repo;

    public CatalogService(CatalogRepository repo) {
        this.repo = repo;
    }

    public List<SpecialtyDto> listSpecialties() {
        return repo.findAllSpecialties();
    }

    public List<ProcedureDto> listProcedures(String specialty, String q) {
        String normSpecialty = normalizeUpper(specialty);
        if (normSpecialty != null && normSpecialty.length() > MAX_CODE_LENGTH) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                    "specialty must be at most " + MAX_CODE_LENGTH + " characters", "specialty");
        }
        String normQuery = (q == null || q.isBlank()) ? null : q.trim();
        if (normQuery != null && normQuery.length() > MAX_QUERY_LENGTH) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                    "q must be at most " + MAX_QUERY_LENGTH + " characters", "q");
        }
        return repo.findProcedures(normSpecialty, normQuery);
    }

    private String normalizeUpper(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim().toUpperCase(Locale.ROOT);
    }
}
