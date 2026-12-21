package com.neuralknights.parakh.ml;

import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/model")
public class ModelController {

    private final CostModelService model;

    public ModelController(CostModelService model) {
        this.model = model;
    }

    @GetMapping("/metrics")
    public Map<String, Object> metrics() {
        return model.metrics();
    }
}
