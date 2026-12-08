package com.refactorlab.api.rest;

import com.refactorlab.api.dto.StatsResponse;
import com.refactorlab.api.service.StatsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/stats")
@Tag(name = "Stats", description = "Teknik borç ve analiz istatistik özeti")
public class StatsRestController {

    private final StatsService statsService;

    public StatsRestController(StatsService theStatsService) {
        statsService = theStatsService;
    }

    @Operation(summary = "Dil, karmaşıklık, inceleme durumu ve en sık tespit edilen 5 kod kokusunun özetini getir")
    @GetMapping
    public StatsResponse getStats() {
        return statsService.getStats();
    }
}
