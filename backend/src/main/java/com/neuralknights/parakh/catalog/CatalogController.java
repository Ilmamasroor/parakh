package com.neuralknights.parakh.catalog;

import com.neuralknights.parakh.catalog.CatalogDtos.ProcedureDto;
import com.neuralknights.parakh.catalog.CatalogDtos.SpecialtyDto;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Public catalog endpoints for specialties and procedures. */
@RestController
@RequestMapping("/api/v1")
public class CatalogController {

    private final CatalogService service;

    public CatalogController(CatalogService service) {
        this.service = service;
    }

    @GetMapping("/specialties")
    public List<SpecialtyDto> listSpecialties() {
        return service.listSpecialties();
    }

    @GetMapping("/procedures")
    public List<ProcedureDto> listProcedures(
            @RequestParam(required = false) String specialty,
            @RequestParam(required = false) String q
    ) {
        return service.listProcedures(specialty, q);
    }
}
