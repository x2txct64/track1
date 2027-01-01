package com.ryan.f1tracker.config;

import com.ryan.f1tracker.client.JolpicaClient;

import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Component
public class CacheWarmer {
    private final JolpicaClient client;

    public CacheWarmer(JolpicaClient client) {
        this.client = client;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void warmUp() {
        Thread thread = new Thread(() -> {
            for (int attempt = 1; attempt <= 5; attempt++) {
                try {
                    client.getDriverStandings("current");
                    client.getLastRace();
                    client.getConstructorStandings("current");
                    client.getSeasonProgress("current");
                    client.getTeamSeasonProgress("current");
                    return;
                } catch (Exception e) {
                    System.err.println("Cache warm-up attempt " + attempt + " failed: " + e.getMessage());
                    try {
                        Thread.sleep(20_000);
                    } catch (InterruptedException interrupted) {
                        return;
                    }
                }
            }
        }, "cache-warmer");
        thread.setDaemon(true);
        thread.start();
    }
}
