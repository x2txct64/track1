package com.ryan.f1tracker;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class PageController {

    @GetMapping("/")
    public String home() {
        return "index";
    }

    @GetMapping("/results")
    public String results() {
        return "results";
    }

    @GetMapping("/standings")
    public String standings() {
        return "standings";
    }

    @GetMapping("/drivers")
    public String drivers() {
        return "drivers";
    }

    @GetMapping("/teams")
    public String teams() {
        return "teams";
    }

    @GetMapping("/drivers/compare")
    public String compareDrivers() {
        return "compare-drivers";
    }
}
