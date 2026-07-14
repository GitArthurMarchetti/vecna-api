package com.arthur.vecna.controller;

import com.arthur.vecna.repo.MediaItemRepository;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class HealthController {

    private final MediaItemRepository mediaItemRepository;

    public HealthController(MediaItemRepository mediaItemRepository) {
        this.mediaItemRepository = mediaItemRepository;
    }

    // Touches the DB (not just the app) so external keep-alive pings also
    // prevent Supabase's free-tier 7-day inactivity pause, not just Render's sleep.
    @GetMapping("/health")
    public ResponseEntity<Void> health() {
        mediaItemRepository.count();
        return ResponseEntity.ok().build();
    }
}
