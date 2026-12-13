package com.yourssincerelyjapan.web;

import com.yourssincerelyjapan.exception.ResourceNotFoundException;
import com.yourssincerelyjapan.model.dto.index.GetArticleDTO;
import com.yourssincerelyjapan.model.enums.Prefecture;
import com.yourssincerelyjapan.service.StoryTopicService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.util.UriUtils;

import java.nio.charset.StandardCharsets;

/** The stories from one place or with one tag, and the pages that list all places and tags. */
@Controller
public class StoryTopicController {

    private static final int STORIES_PER_PAGE = 12;

    private final StoryTopicService storyTopicService;

    public StoryTopicController(StoryTopicService storyTopicService) {

        this.storyTopicService = storyTopicService;
    }

    @GetMapping("/places")
    public ModelAndView places() {

        return new ModelAndView("places", "counts", this.storyTopicService.countByPlace());
    }

    @GetMapping("/places/{place}")
    public ModelAndView place(@PathVariable("place") String name, @RequestParam(value = "page", defaultValue = "0") int page) {

        final Prefecture place = Prefecture.find(name)
                .orElseThrow(() -> new ResourceNotFoundException("Place " + name + " not found"));

        return topic(place.getLabel(), this.storyTopicService.findAtPlace(place, stories(page)), "/places/" + place.getSlug())
                .addObject("region", place.getRegion().getLabel());
    }

    @GetMapping("/tags")
    public ModelAndView tags() {

        return new ModelAndView("tags", "tags", this.storyTopicService.countByTag());
    }

    /** A tag exists as long as a story has it. */
    @GetMapping("/tags/{tag}")
    public ModelAndView tag(@PathVariable("tag") String tag, @RequestParam(value = "page", defaultValue = "0") int page) {

        final Page<GetArticleDTO> stories = this.storyTopicService.findWithTag(tag, stories(page));
        if (stories.getTotalElements() == 0) {
            throw new ResourceNotFoundException("Tag " + tag + " not found");
        }

        return topic("#" + tag, stories, "/tags/" + UriUtils.encodePathSegment(tag, StandardCharsets.UTF_8));
    }

    private static Pageable stories(int page) {

        return PageRequest.of(Math.max(page, 0), STORIES_PER_PAGE);
    }

    private static ModelAndView topic(String heading, Page<GetArticleDTO> stories, String path) {

        return new ModelAndView("story-topic")
                .addObject("heading", heading)
                .addObject("stories", stories)
                .addObject("path", path);
    }
}
