package com.ryan.f1tracker.model;

import java.util.List;
import java.util.Map;

public record SeasonProgress(List<Round> rounds, Map<String, List<Double>> points) {

    public record Round(int round, String raceName) {
    }
}
