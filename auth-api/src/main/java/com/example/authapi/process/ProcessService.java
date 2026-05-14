package com.example.authapi.process;

import com.example.authapi.process.dto.ProcessRequest;
import com.example.authapi.process.dto.ProcessResponse;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.util.UUID;

@Service
public class ProcessService {

    private final WebClient dataApiWebClient;
    private final ProcessingLogRepository processingLogRepository;

    public ProcessService(WebClient dataApiWebClient,
                          ProcessingLogRepository processingLogRepository) {
        this.dataApiWebClient = dataApiWebClient;
        this.processingLogRepository = processingLogRepository;
    }

    public ProcessResponse process(UUID userId, ProcessRequest req) {
        ProcessResponse downstream;
        try {
            downstream = dataApiWebClient.post()
                    .uri("/api/transform")
                    .bodyValue(req)
                    .retrieve()
                    .bodyToMono(ProcessResponse.class)
                    .block(Duration.ofSeconds(5));
        } catch (WebClientResponseException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                    "Downstream service error: " + ex.getStatusCode());
        }

        if (downstream == null || downstream.result() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Empty response from data-api");
        }

        processingLogRepository.save(new ProcessingLog(userId, req.text(), downstream.result()));
        return downstream;
    }
}
