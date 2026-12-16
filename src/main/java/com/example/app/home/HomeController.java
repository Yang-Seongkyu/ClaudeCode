package com.example.app.home;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 내 홈: the first screen for the current user. viewerId stands in for the logged-in user until login exists. */
@RestController
public class HomeController {

    private final HomeService service;

    public HomeController(HomeService service) {
        this.service = service;
    }

    @GetMapping("/home")
    public HomeViews.Home home(@RequestParam Long viewerId) {
        return service.home(viewerId);
    }
}
