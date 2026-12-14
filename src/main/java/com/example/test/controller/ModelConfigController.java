package com.example.test.controller;

import com.example.test.dto.ModelConfigRequest;
import com.example.test.dto.ModelConfigResponse;
import com.example.test.service.ModelConfigService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/models")
public class ModelConfigController {
    private final ModelConfigService modelConfigService;

    public ModelConfigController(ModelConfigService modelConfigService) {
        this.modelConfigService = modelConfigService;
    }

    @GetMapping
    public List<ModelConfigResponse> list() {
        return modelConfigService.list();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ModelConfigResponse create(@Valid @RequestBody ModelConfigRequest request) {
        return modelConfigService.create(request);
    }

    @PutMapping("/{id}")
    public ModelConfigResponse update(@PathVariable Long id, @Valid @RequestBody ModelConfigRequest request) {
        return modelConfigService.update(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        modelConfigService.delete(id);
    }

    @PostMapping("/test")
    public Map<String, String> test(@Valid @RequestBody ModelConfigRequest request) {
        return Map.of("message", modelConfigService.test(request));
    }

    @PostMapping("/{id}/test")
    public Map<String, String> testSaved(@PathVariable Long id, @Valid @RequestBody ModelConfigRequest request) {
        return Map.of("message", modelConfigService.test(id, request));
    }
}
