package com.yourssincerelyjapan.web;

import org.springframework.http.HttpStatus;
import com.yourssincerelyjapan.utils.SecurityUtils;
import com.yourssincerelyjapan.exception.UnreadablePictureException;
import com.yourssincerelyjapan.security.AttemptLimits;
import com.yourssincerelyjapan.media.PictureFiles;
import com.yourssincerelyjapan.model.dto.DreamDTO;
import com.yourssincerelyjapan.model.dto.DreamFormDTO;
import com.yourssincerelyjapan.service.DreamService;
import com.yourssincerelyjapan.web.view.StoryPhotos;
import jakarta.validation.Valid;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Controller;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;

/** Dreams: trips members long for, in a few words. Everyone can read them; members add theirs and press "Me too". */
@Controller
@RequestMapping("/dreams")
public class DreamController {

    private static final int DREAMS_PER_PAGE = 12;

    private final DreamService dreamService;
    private final AttemptLimits attemptLimits;
    private final StoryPhotos storyPhotos;

    public DreamController(DreamService dreamService, AttemptLimits attemptLimits, StoryPhotos storyPhotos) {

        this.dreamService = dreamService;
        this.attemptLimits = attemptLimits;
        this.storyPhotos = storyPhotos;
    }

    @GetMapping
    public ModelAndView dreams(@RequestParam(value = "page", defaultValue = "0") int page,
                               @AuthenticationPrincipal UserDetails principal) {

        return new ModelAndView("dreams", "dreams", this.dreamService.findDreams(
                PageRequest.of(Math.max(page, 0), DREAMS_PER_PAGE), principal));
    }

    @GetMapping("/{id}")
    public ModelAndView dream(@PathVariable("id") Long id,
                              @RequestParam(value = "names", required = false) String names,
                              @AuthenticationPrincipal UserDetails principal) {

        final DreamDTO dream = this.dreamService.findDream(id, principal);

        return new ModelAndView("dream", "dream", dream)
                .addObject("pictureSize", dream.pictureId() == null ? null : this.storyPhotos.size(dream.pictureId()))
                .addObject("ownStories", dream.mine() ? this.dreamService.findOwnStories(principal) : List.of())
                // "few" after "Me too" on a list: the card there names only a few members.
                .addObject("allNames", !"few".equals(names));
    }

    @GetMapping("/new")
    public ModelAndView form() {

        return new ModelAndView("dream-form", "dreamForm", new DreamFormDTO());
    }

    @PostMapping("/new")
    public ModelAndView create(@Valid @ModelAttribute("dreamForm") DreamFormDTO form,
                               BindingResult bindingResult,
                               @AuthenticationPrincipal UserDetails principal,
                               RedirectAttributes redirectAttributes) {

        final MultipartFile photo = form.getPhoto();
        if (photo != null && !photo.isEmpty()
                && !PictureFiles.SERVABLE_IMAGE_TYPES.contains(String.valueOf(PictureFiles.normalizeType(photo.getContentType())))) {
            bindingResult.rejectValue("photo", "type", "Please use a JPEG, PNG or WebP photo.");
        }

        if (bindingResult.hasErrors()) {
            return new ModelAndView("dream-form");
        }

        if (!SecurityUtils.isAdmin(principal) && !this.attemptLimits.tryDream(principal.getUsername())) {
            return new ModelAndView("dream-form", HttpStatus.TOO_MANY_REQUESTS).addObject("tooMany", true);
        }

        final Long id;
        try {
            id = this.dreamService.create(form, principal);
        } catch (UnreadablePictureException e) {
            bindingResult.rejectValue("photo", "unreadable", e.getMessage());
            return new ModelAndView("dream-form");
        }
        redirectAttributes.addFlashAttribute("done", "Your dream is posted. We hope it comes true!");

        return toDream(id);
    }

    @PostMapping("/{id}/me-too")
    public ModelAndView meToo(@PathVariable("id") Long id, @RequestParam("on") boolean on,
                              @RequestParam(value = "names", required = false) String names,
                              @AuthenticationPrincipal UserDetails principal) {

        try {
            this.dreamService.meToo(id, on, principal);
        } catch (DataIntegrityViolationException e) {
            // A double click: the other request has just added it.
        }

        // From a list, the dream's page answers with the card's short list of names, which the list swaps in.
        return "few".equals(names) ? new ModelAndView(String.format("redirect:/dreams/%d?names=few", id)) : toDream(id);
    }

    @PostMapping("/{id}/came-true")
    public ModelAndView cameTrue(@PathVariable("id") Long id, @RequestParam("on") boolean on,
                                 @RequestParam(value = "storyId", required = false) Long storyId,
                                 @AuthenticationPrincipal UserDetails principal,
                                 RedirectAttributes redirectAttributes) {

        this.dreamService.cameTrue(id, on, storyId, principal);
        redirectAttributes.addFlashAttribute("done", on ? "Wonderful! Everyone can see that your dream came true."
                : "It's a dream again.");

        return toDream(id);
    }

    @DeleteMapping("/{id}")
    public ModelAndView delete(@PathVariable("id") Long id, @AuthenticationPrincipal UserDetails principal,
                               RedirectAttributes redirectAttributes) {

        this.dreamService.delete(id, principal);
        redirectAttributes.addFlashAttribute("done", "The dream is deleted.");

        return new ModelAndView("redirect:/dreams");
    }

    private static ModelAndView toDream(Long id) {

        return new ModelAndView(String.format("redirect:/dreams/%d", id));
    }
}
