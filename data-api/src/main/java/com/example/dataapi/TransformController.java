package com.example.dataapi;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/transform")
public class TransformController {

    public record TransformRequest(@NotBlank @Size(max = 10_000) String text) { }

    public record TransformResponse(String result) { }

    @PostMapping
    public TransformResponse transform(@Valid @RequestBody TransformRequest req) {
        String reversed = new StringBuilder(req.text()).reverse().toString();
        return new TransformResponse(reversed.toUpperCase());
    }
}
