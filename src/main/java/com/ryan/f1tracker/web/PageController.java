package com.ryan.f1tracker.web;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class PageController {

    @GetMapping("/")
    public String home() {
        return "pages/index";
    }

    @GetMapping("/results")
    public String results() {
        return "pages/results";
    }

    @GetMapping("/standings")
    public String standings() {
        return "pages/standings";
    }

    @GetMapping("/drivers")
    public String drivers() {
        return "pages/drivers";
    }

    @GetMapping("/teams")
    public String teams() {
        return "pages/teams";
    }

    @GetMapping("/drivers/compare")
    public String compareDrivers() {
        return "pages/compare-drivers";
    }

    @GetMapping("/teams/compare")
    public String compareTeams() {
        return "pages/compare-teams";
    }
}
