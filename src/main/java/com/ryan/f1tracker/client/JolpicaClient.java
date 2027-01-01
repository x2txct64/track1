package com.ryan.f1tracker.client;

import com.ryan.f1tracker.model.Driver;
import com.ryan.f1tracker.model.Race;
import com.ryan.f1tracker.model.SeasonProgress;
import com.ryan.f1tracker.model.Standings;
import com.ryan.f1tracker.model.TeamStandings;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

@Service
public class JolpicaClient {
    private final HttpClient httpClient;
    private final ObjectMapper mapper = new ObjectMapper();
    private final Map<String, Map<String, Double>> finishedRounds = new ConcurrentHashMap<>();
    private final Map<String, Map<String, Double>> finishedTeamRounds = new ConcurrentHashMap<>();
    private static final String BASE_URL = "https://api.jolpi.ca/ergast/f1/";

    private final Map<String, JsonNode> lastGood = new ConcurrentHashMap<>();
    private static final TypeReference<Map<String, Map<String, Double>>> ROUND_MAPS = new TypeReference<>() { };
    private final Path storeFile;

    public JolpicaClient(@Value("${f1.data-dir:data}") String dataDir) {
        httpClient = HttpClient.newHttpClient();
        storeFile = Path.of(dataDir, "rounds.json");
        loadStore();
    }

    private void loadStore() {
        try {
            JsonNode stored = readStored();
            if (stored == null) {
                return;
            }
            finishedRounds.putAll(mapper.convertValue(stored.path("drivers"), ROUND_MAPS));
            finishedTeamRounds.putAll(mapper.convertValue(stored.path("teams"), ROUND_MAPS));
            stored.path("pages").properties().forEach(e -> lastGood.put(e.getKey(), e.getValue()));
        } catch (IOException e) {
            System.err.println("Could not read " + storeFile + ": " + e.getMessage());
        }
    }

    private JsonNode readStored() throws IOException {
        if (Files.exists(storeFile)) {
            return mapper.readTree(storeFile.toFile());
        }
        try (InputStream seed = getClass().getResourceAsStream("/seed/rounds.json")) {
            return seed == null ? null : mapper.readTree(seed);
        }
    }

    private synchronized void saveStore() {
        try {
            Files.createDirectories(storeFile.getParent());
            Path temp = storeFile.resolveSibling("rounds.json.tmp");
            mapper.writeValue(temp.toFile(), Map.of("drivers", finishedRounds, "teams", finishedTeamRounds, "pages", lastGood));
            Files.move(temp, storeFile, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            System.err.println("Could not write " + storeFile + ": " + e.getMessage());
        }
    }

    private volatile String latestSeason;
    private volatile long latestSeasonCheckedAt;

    private String resolveSeasonPath(String path) throws IOException, InterruptedException {
        if (!path.startsWith("current")) {
            return path;
        }
        long now = System.currentTimeMillis();
        if (latestSeason == null || now - latestSeasonCheckedAt > 30 * 60 * 1000) {
            int year = mapper.readTree(get("current.json")).at("/MRData/RaceTable/season").asInt(0);
            try {
                get(year + "/last/results.json");
            } catch (IOException noRacesYet) {
                year--;
            }
            latestSeason = String.valueOf(year);
            latestSeasonCheckedAt = now;
        }
        return latestSeason + path.substring("current".length());
    }

    private String fetchJson(String path) throws IOException, InterruptedException {
        return get(resolveSeasonPath(path));
    }

    private String get(String path) throws IOException, InterruptedException {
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
        try {
            JsonNode tree = mapper.readTree(fetchJson(path));
            if (!path.matches("\\d{4}/\\d+/.*")) {
                lastGood.put(path, tree);
                saveStore();
            }
            return tree;
        } catch (IOException e) {
            JsonNode stale = lastGood.get(path);
            if (stale == null) {
                throw e;
            }
            return stale;
        }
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

        Map<String, String> latestTeams = null;

        for (JsonNode n : list.path("DriverStandings")) {
            JsonNode d = n.path("Driver");

            Driver driver = parseDriver(d);

            JsonNode constructors = n.path("Constructors");
            if (constructors.size() > 0) {
                driver.setTeam(constructors.get(constructors.size() - 1).path("name").asText(""));
            }
            if (constructors.size() > 1) {
                if (latestTeams == null) {
                    latestTeams = fetchLatestTeams(season);
                }
                String latest = latestTeams.get(driver.getDriverId());
                if (latest != null) {
                    driver.setTeam(latest);
                }
            }
            driver.setCurrentPoints(n.path("points").asDouble());
            driver.setWins(n.path("wins").asInt());
            driver.setPosition(n.path("position").asInt());

            standings.addDriver(driver);
        }
        return standings;
    }

    private Map<String, String> fetchLatestTeams(String season) throws IOException, InterruptedException {
        Map<String, String> teams = new HashMap<>();
        JsonNode results = fetchTree(season + "/last/results.json").at("/MRData/RaceTable/Races/0/Results");
        for (JsonNode n : results) {
            teams.put(n.at("/Driver/driverId").asText(""), n.at("/Constructor/name").asText(""));
        }
        return teams;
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
        return buildProgress(season, "driverStandings", "DriverStandings", "/Driver/driverId", finishedRounds);
    }

    @Cacheable(value = "teamProgress", sync = true)
    public SeasonProgress getTeamSeasonProgress(String season) throws IOException, InterruptedException {
        return buildProgress(season, "constructorStandings", "ConstructorStandings", "/Constructor/name", finishedTeamRounds);
    }

    private SeasonProgress buildProgress(String season, String endpoint, String listNode, String namePath,
            Map<String, Map<String, Double>> roundCache) throws IOException, InterruptedException {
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
        Set<String> names = new LinkedHashSet<>();

        for (SeasonProgress.Round round : rounds) {
            String key = year + "/" + round.round();
            Map<String, Double> pointsThisRound = roundCache.get(key);

            if (pointsThisRound == null) {
                Thread.sleep(350);
                JsonNode standings = fetchTreeWithRetry(key + "/" + endpoint + ".json")
                    .at("/MRData/StandingsTable/StandingsLists/0/" + listNode);

                pointsThisRound = new HashMap<>();
                for (JsonNode n : standings) {
                    pointsThisRound.put(n.at(namePath).asText(""), n.path("points").asDouble());
                }
                roundCache.put(key, pointsThisRound);
                saveStore();
            }

            names.addAll(pointsThisRound.keySet());
            perRound.add(pointsThisRound);
        }

        Map<String, List<Double>> points = new LinkedHashMap<>();
        for (String name : names) {
            List<Double> line = new ArrayList<>();
            double previous = 0;
            for (Map<String, Double> round : perRound) {
                previous = round.getOrDefault(name, previous);
                line.add(previous);
            }
            points.put(name, line);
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
