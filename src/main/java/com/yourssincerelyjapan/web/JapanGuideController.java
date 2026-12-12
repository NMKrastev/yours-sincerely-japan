package com.yourssincerelyjapan.web;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * The fixed pages in the Japan menu. Each one is a title and a stamp here, plus its text in templates/japan.
 */
@Controller
public class JapanGuideController {

    @GetMapping("/japan/regions")
    public String regions(Model model) {

        return page(model, "regions", "The regions of Japan", "地方",
                "Eight regions and 47 prefectures, from snowy Hokkaido to subtropical Okinawa: what each one is known for.");
    }

    @GetMapping("/japan/seasons")
    public String seasons(Model model) {

        return page(model, "seasons", "Seasons and holidays", "四季",
                "When the cherry trees bloom, when it rains, the big festivals, and the public holidays of 2027.");
    }

    @GetMapping("/japan/manners")
    public String manners(Model model) {

        return page(model, "manners", "Everyday manners", "礼儀",
                "Shoes, trains, chopsticks and hot springs: the small things that make life in Japan easier.");
    }

    @GetMapping("/japan/phrases")
    public String phrases(Model model) {

        return page(model, "phrases", "Useful phrases", "言葉",
                "A few words of Japanese to say, and a few signs to recognise.");
    }

    @GetMapping("/japan/good-to-know")
    public String goodToKnow(Model model) {

        return page(model, "good-to-know", "Good to know", "情報",
                "Emergency numbers, money, electricity and what to do in an earthquake.");
    }

    private String page(Model model, String name, String title, String stamp, String description) {

        model.addAttribute("page", name);
        model.addAttribute("title", title);
        model.addAttribute("stamp", stamp);
        model.addAttribute("description", description);

        return "japan-guide";
    }
}
