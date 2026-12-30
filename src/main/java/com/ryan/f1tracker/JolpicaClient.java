package com.ryan.f1tracker;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;



@Service
public class JolpicaClient {
    private final HttpClient httpClient;
    private final ObjectMapper mapper = new ObjectMapper();
    private final Map<String, Map<String, Double>> finishedRounds = new ConcurrentHashMap<>();
    private static final String BASE_URL = "https://api.jolpi.ca/ergast/f1/";


    public JolpicaClient() {
        httpClient = HttpClient.newHttpClient();
    }

    private String fetchJson(String path) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder()
            .uri(URI.create(BASE_URL + path))
            .header("accept", "application/json")
            .GET()
            .build();

        HttpResponse<String> response = httpClient.send(request, BodyHandlers.ofString());

        if (response.statusCode() != 200) {
            throw new IOException("Jolpica request failed: " + response.statusCode());
        }
        return response.body();
    }

    private JsonNode fetchTree(String path) throws IOException, InterruptedException {
        return mapper.readTree(fetchJson(path));
    }

    private Race parseRace(JsonNode r) {
        return new Race(
            r.path("season").asInt(),
            r.path("round").asInt(),
            r.path("raceName").asText(""),
            r.at("/Circuit/circuitName").asText(""),
            r.at("/Circuit/Location/locality").asText(""),
            r.at("/Circuit/Location/country").asText(""),
            r.path("date").asText(""),
            r.path("time").asText(""));
    }

    private Driver parseDriver(JsonNode d) {
        return new Driver(
            d.path("driverId").asText(""),
            d.path("givenName").asText(""),
            d.path("familyName").asText(""),
            d.path("code").asText(""),
            d.path("nationality").asText(""),
            d.path("permanentNumber").asInt(0));
    }

    @Cacheable("races")
    public List<Race> getRaces(int season) throws IOException, InterruptedException {
        JsonNode tree = fetchTree(season + ".json");
        List<Race> races = new ArrayList<>();

        for (JsonNode r : tree.at("/MRData/RaceTable/Races")) {
            races.add(parseRace(r));
        }
        return races;
    }

    @Cacheable("drivers")
    public List<Driver> getDrivers(int season) throws IOException, InterruptedException {
        JsonNode tree = fetchTree(season + "/drivers.json");
        List<Driver> drivers = new ArrayList<>();

        for (JsonNode d : tree.at("/MRData/DriverTable/Drivers")) {
            drivers.add(parseDriver(d));
        }

        return drivers;
    }

    @Cacheable("standings")
    public Standings getDriverStandings(String season) throws IOException, InterruptedException {
        JsonNode tree = fetchTree(season + "/driverStandings.json");
        JsonNode list = tree.at("/MRData/StandingsTable/StandingsLists/0");

        Standings standings = new Standings(
            list.path("season").asInt(0),
            list.path("round").asInt(0));

        for (JsonNode n : list.path("DriverStandings")) {
            JsonNode d = n.path("Driver");

        Driver driver = parseDriver(d);

        JsonNode constructors = n.path("Constructors");
        if (constructors.size() > 0) {
            driver.setTeam(constructors.get(constructors.size() - 1).path("name").asText(""));
        }
        driver.setCurrentPoints(n.path("points").asDouble());
        driver.setWins(n.path("wins").asInt());
        driver.setPosition(n.path("position").asInt());

        standings.addDriver(driver);

        }
        return standings;
    }

    @Cacheable("teams")
    public TeamStandings getConstructorStandings(String season) throws IOException, InterruptedException {
        JsonNode list = fetchTree(season + "/constructorStandings.json")
            .at("/MRData/StandingsTable/StandingsLists/0");

        List<TeamStandings.Team> teams = new ArrayList<>();
        for (JsonNode n : list.path("ConstructorStandings")) {
            teams.add(new TeamStandings.Team(
                n.path("position").asInt(),
                n.at("/Constructor/name").asText(""),
                n.at("/Constructor/nationality").asText(""),
                n.path("points").asDouble(),
                n.path("wins").asInt()));
        }

        return new TeamStandings(
            list.path("season").asInt(0),
            list.path("round").asInt(0),
            teams);
    }

    private JsonNode fetchTreeWithRetry(String path) throws IOException, InterruptedException {
        for (int attempt = 1; ; attempt++) {
            try {
                return fetchTree(path);
            } catch (IOException e) {
                if (attempt == 5) {
                    throw e;
                }
                Thread.sleep(1500L * attempt);
            }
        }
    }

    @Cacheable(value = "seasonProgress", sync = true)
    public SeasonProgress getSeasonProgress(String season) throws IOException, InterruptedException {
        JsonNode last = fetchTree(season + "/last/results.json").at("/MRData/RaceTable");
        String year = last.path("season").asText(season);
        int lastRound = last.at("/Races/0/round").asInt(0);

        List<SeasonProgress.Round> rounds = new ArrayList<>();
        for (JsonNode r : fetchTree(year + ".json").at("/MRData/RaceTable/Races")) {
            int round = r.path("round").asInt();
            if (round <= lastRound) {
                rounds.add(new SeasonProgress.Round(round, r.path("raceName").asText("")));
            }
        }

        List<Map<String, Double>> perRound = new ArrayList<>();
        Set<String> driverIds = new LinkedHashSet<>();

        for (SeasonProgress.Round round : rounds) {
            String key = year + "/" + round.round();
            Map<String, Double> pointsThisRound = finishedRounds.get(key);

            if (pointsThisRound == null) {
                Thread.sleep(350);
                JsonNode standings = fetchTreeWithRetry(key + "/driverStandings.json")
                    .at("/MRData/StandingsTable/StandingsLists/0/DriverStandings");

                pointsThisRound = new HashMap<>();
                for (JsonNode n : standings) {
                    pointsThisRound.put(n.at("/Driver/driverId").asText(""), n.path("points").asDouble());
                }
                finishedRounds.put(key, pointsThisRound);
            }

            driverIds.addAll(pointsThisRound.keySet());
            perRound.add(pointsThisRound);
        }

        Map<String, List<Double>> points = new LinkedHashMap<>();
        for (String id : driverIds) {
            List<Double> line = new ArrayList<>();
            double previous = 0;
            for (Map<String, Double> round : perRound) {
                previous = round.getOrDefault(id, previous);
                line.add(previous);
            }
            points.put(id, line);
        }

        return new SeasonProgress(rounds, points);
    }

    @Cacheable("lastResult")
    public Race getLastRace() throws IOException, InterruptedException {
        JsonNode r = fetchTree("current/last/results.json").at("/MRData/RaceTable/Races/0");
        Race race = parseRace(r);

        List<Driver> finishers = new ArrayList<>();
        for (JsonNode n : r.path("Results")) {
            Driver driver = parseDriver(n.path("Driver"));
            driver.setTeam(n.at("/Constructor/name").asText(""));
            driver.setPosition(n.path("position").asInt());
            driver.setQualifyingPosition(n.path("grid").asInt());
            driver.setCurrentPoints(n.path("points").asInt());
            driver.setLaps(n.path("laps").asInt());
            driver.setStatus(n.path("status").asText(""));
            driver.setRaceTime(n.at("/Time/time").asText(""));
            driver.setFastestLap(n.at("/FastestLap/Time/time").asText(""));
            driver.setFastestRank(n.at("/FastestLap/rank").asInt(0));
            finishers.add(driver);
        }

        race.setActualResult(finishers);
        return race;
    }



}