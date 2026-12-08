package dev.alencar.weir.controller;

import dev.alencar.weir.service.RateLimitService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.sql.SQLException;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/edge")
public class WeirController {

    private final RateLimitService rateLimitService;

    @Autowired
    public WeirController(RateLimitService rateLimitService) {
        this.rateLimitService = rateLimitService;
    }

    @PostMapping("/request")
    public ResponseEntity<Map<String, Object>> allowRequest(@RequestParam(defaultValue = "acme") String tenant) throws SQLException {
        Map<String, Object> result = rateLimitService.allowRequest(tenant);

        if (!result.get("allowed").equals(true)) {
            return new ResponseEntity<>(result, HttpStatus.TOO_MANY_REQUESTS);
        } else {
            return new ResponseEntity<>(result, HttpStatus.OK);
        }
    }

    @PostMapping("/burst")
    public void burst(@RequestParam(defaultValue = "acme") String tenant, @RequestParam(defaultValue = "50") int count) throws SQLException {
        rateLimitService.burst(tenant, count);
    }

    @GetMapping("/metrics")
    public Map<String, Object> getMetrics() {
        return rateLimitService.getMetrics();
    }
}