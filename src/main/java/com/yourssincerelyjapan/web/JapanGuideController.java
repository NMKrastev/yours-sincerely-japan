package com.yourssincerelyjapan.web;

import com.yourssincerelyjapan.model.dto.PictureDimensionsDTO;
import com.yourssincerelyjapan.model.enums.CategoryEnum;
import com.yourssincerelyjapan.service.ArticleService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import java.util.List;

import static com.yourssincerelyjapan.model.enums.CategoryEnum.*;

/**
 * The fixed pages in the Japan menu. Each one is a title, a stamp and a photo here (static/images/guide-*.jpg), plus
 * its text in templates/japan. Under the text come the newest stories from the categories that fit the page.
 */
@Controller
public class JapanGuideController {

    private final ArticleService articleService;

    public JapanGuideController(ArticleService articleService) {

        this.articleService = articleService;
    }

    @GetMapping("/japan/regions")
    public String regions(Model model) {

        photo(model, 853, "Mount Fuji at sunset above a lake and a field of pink grass",
                "Mount Fuji, seen from Lake Kawaguchi.", "lumoplank");

        return page(model, "regions", "The regions of Japan", "地方",
                "Eight regions and 47 prefectures, from snowy Hokkaido to subtropical Okinawa: what each one is known for.",
                TRAVEL, GUIDES);
    }

    @GetMapping("/japan/seasons")
    public String seasons(Model model) {

        photo(model, 787, "A valley full of red and orange maple trees, with a temple roof between them",
                "Autumn at Tofuku-ji, a temple in Kyoto.", "lumoplank");

        return page(model, "seasons", "Seasons and holidays", "四季",
                "When the cherry trees bloom, when it rains, the big festivals, and the public holidays of 2027.",
                TRAVEL, LIFE);
    }

    @GetMapping("/japan/manners")
    public String manners(Model model) {

        photo(model, 853, "Round lanterns glowing along a small river at night, with a bathhouse on the left",
                "Winter lights in Kurokawa, a hot spring town in Kumamoto. The building on the left is a public bath.",
                "MaedaAkihiko");

        return page(model, "manners", "Everyday manners", "礼儀",
                "Shoes, trains, chopsticks and hot springs: the small things that make life in Japan easier.",
                LIFE, FOOD);
    }

    @GetMapping("/japan/phrases")
    public String phrases(Model model) {

        photo(model, 854, "A lit station sign that says Karasuma Oike in Japanese and in Latin letters",
                "A station sign in the Kyoto subway: the name in kanji, in Latin letters and, on the orange, in hiragana. "
                        + "The smaller names are the stations before and after.", "MaedaAkihiko");

        return page(model, "phrases", "Useful phrases", "言葉",
                "A few words of Japanese to say, and a few signs to recognise.",
                LIFE, TIPS);
    }

    @GetMapping("/japan/good-to-know")
    public String goodToKnow(Model model) {

        photo(model, 960, "A small police office with a glass front, red lamps and a sign in Japanese and English",
                "A police box next to Takanawa Gateway station in Tokyo. Look for the red lamp and the word KOBAN or "
                        + "POLICE BOX.", "電車(新幹線)でゴー！");

        return page(model, "good-to-know", "Good to know", "情報",
                "Emergency numbers, money, electricity and what to do in an earthquake.",
                TIPS, GUIDES);
    }

    @GetMapping("/japan/history")
    public String history(Model model) {

        photo(model, 843, "A wooden temple hall with two curved roofs, next to a five-storey pagoda",
                "Horyu-ji, near Nara. The hall on the left is widely seen as the oldest wooden building in the world.",
                "Saigen Jiro");

        return page(model, "history", "A short history of Japan", "歴史",
                "From the first potters to the bullet train in a few minutes, with places where you can still see each time.",
                GUIDES, TRAVEL);
    }

    /** Every photo is 1280 pixels wide, and free to use without conditions (CC0, Wikimedia Commons). */
    private static void photo(Model model, int height, String alt, String caption, String by) {

        model.addAttribute("photoSize", new PictureDimensionsDTO(1280, height));
        model.addAttribute("photoAlt", alt);
        model.addAttribute("photoCaption", caption);
        model.addAttribute("photoBy", by);
    }

    private String page(Model model, String name, String title, String stamp, String description, CategoryEnum... stories) {

        model.addAttribute("page", name);
        model.addAttribute("title", title);
        model.addAttribute("stamp", stamp);
        model.addAttribute("description", description);
        model.addAttribute("stories", this.articleService.findNewestStories(List.of(stories)));

        return "japan-guide";
    }
}
