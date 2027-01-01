package com.ryan.f1tracker.model;

import java.util.List;

public record TeamStandings(int season, int round, List<Team> teams) {

    public record Team(
            int position,
            String name,
            String nationality,
            double points,
            int wins) {
    }
}
