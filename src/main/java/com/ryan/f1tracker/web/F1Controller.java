package com.ryan.f1tracker.web;

import com.ryan.f1tracker.client.JolpicaClient;
import com.ryan.f1tracker.model.Driver;
import com.ryan.f1tracker.model.Race;
import com.ryan.f1tracker.model.SeasonProgress;
import com.ryan.f1tracker.model.Standings;
import com.ryan.f1tracker.model.TeamStandings;

import java.io.IOException;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api")
public class F1Controller {
    private final JolpicaClient client;

    public F1Controller(JolpicaClient client) {
        this.client = client;
    }

    @GetMapping("/races/{season}")
    public List<Race> races(@PathVariable int season) throws IOException, InterruptedException {
        return client.getRaces(season);
    }

    @GetMapping("/drivers/{season}")
    public List<Driver> drivers(@PathVariable int season) throws IOException, InterruptedException {
        return client.getDrivers(season);
    }

    @GetMapping("/standings/{season}")
    public Standings standings(@PathVariable String season) throws IOException, InterruptedException {
        return client.getDriverStandings(season);
    }

    @GetMapping("/drivers/{season}/progress")
    public SeasonProgress seasonProgress(@PathVariable String season) throws IOException, InterruptedException {
        if (!season.matches("current|\\d{4}")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid season");
        }
        return client.getSeasonProgress(season);
    }

    @GetMapping("/teams/{season}")
    public TeamStandings teams(@PathVariable String season) throws IOException, InterruptedException {
        return client.getConstructorStandings(season);
    }

    @GetMapping("/results/latest")
    public Race latestResults() throws IOException, InterruptedException {
        return client.getLastRace();
    }

    @GetMapping("/teams/{season}/progress")
    public SeasonProgress teamProgress(@PathVariable String season) throws IOException, InterruptedException {
        if (!season.matches("current|\\d{4}")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid season");
        }
        return client.getTeamSeasonProgress(season);
    }

    @ExceptionHandler({ IOException.class, InterruptedException.class })
    public ResponseEntity<Map<String, String>> upstreamFailed(Exception e) {
        return ResponseEntity.status(HttpStatus.BAD_GATEWAY)
            .body(Map.of("error", "Could not load data from Jolpica: " + e.getMessage()));
    }
}
