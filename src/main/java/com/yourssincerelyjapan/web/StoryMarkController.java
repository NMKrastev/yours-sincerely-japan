package com.yourssincerelyjapan.web;

import com.yourssincerelyjapan.model.enums.StoryMarkKind;
import com.yourssincerelyjapan.service.StoryMarkService;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** The "Save" and "I want to go" buttons on a story, and the two lists under My account. */
@Controller
public class StoryMarkController {

    private static final int STORIES_PER_PAGE = 6;

    private final StoryMarkService storyMarkService;

    public StoryMarkController(StoryMarkService storyMarkService) {

        this.storyMarkService = storyMarkService;
    }

    @PostMapping("/articles/single-article/{id}/{list:saved|want-to-go}")
    public ModelAndView mark(@PathVariable("id") Long id,
                             @PathVariable("list") String list,
                             @RequestParam("on") boolean on,
                             @AuthenticationPrincipal UserDetails principal,
                             RedirectAttributes redirectAttributes) {

        try {
            this.storyMarkService.mark(id, kindOf(list), on, principal);
        } catch (DataIntegrityViolationException e) {
            // A double click: the other request has just added it.
        }

        redirectAttributes.addFlashAttribute("markedList", list);
        redirectAttributes.addFlashAttribute("markedOn", on);

        // Back to the buttons, not to the top of the story.
        return new ModelAndView(String.format("redirect:/articles/single-article/%d#keep", id));
    }

    @GetMapping("/users/{list:saved|want-to-go}")
    public ModelAndView list(@PathVariable("list") String list,
                             @RequestParam(value = "page", defaultValue = "0") int page,
                             @AuthenticationPrincipal UserDetails principal) {

        return new ModelAndView("story-list")
                .addObject("list", list)
                .addObject("stories", this.storyMarkService.findStories(
                        kindOf(list), PageRequest.of(Math.max(page, 0), STORIES_PER_PAGE), principal));
    }

    private static StoryMarkKind kindOf(String list) {

        return "saved".equals(list) ? StoryMarkKind.SAVED : StoryMarkKind.WANT_TO_GO;
    }
}
