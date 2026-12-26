package com.yourssincerelyjapan.web;

import com.yourssincerelyjapan.model.dto.MemberDTO;
import com.yourssincerelyjapan.service.DreamService;
import com.yourssincerelyjapan.service.MemberService;
import com.yourssincerelyjapan.service.StampBookService;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Members' public pages, and following them. */
@Controller
public class MemberController {

    private static final int STORIES_PER_PAGE = 6;

    private final MemberService memberService;
    private final DreamService dreamService;
    private final StampBookService stampBookService;

    public MemberController(MemberService memberService, DreamService dreamService, StampBookService stampBookService) {

        this.memberService = memberService;
        this.dreamService = dreamService;
        this.stampBookService = stampBookService;
    }

    @GetMapping("/members/{id}")
    public ModelAndView member(@PathVariable("id") Long id,
                               @RequestParam(value = "page", defaultValue = "0") int page,
                               @AuthenticationPrincipal UserDetails principal) {

        final MemberDTO member = this.memberService.findMember(id, principal);

        return new ModelAndView("member", "member", member)
                .addObject("stories", this.memberService.findStories(id, PageRequest.of(Math.max(page, 0), STORIES_PER_PAGE)))
                .addObject("dreams", this.dreamService.findNewestDreamsOf(id, principal))
                .addObject("stampCount", this.stampBookService.findStamps(id).size());
    }

    @GetMapping("/members/{id}/stamps")
    public ModelAndView stamps(@PathVariable("id") Long id, @AuthenticationPrincipal UserDetails principal) {

        return new ModelAndView("stamp-book", "member", this.memberService.findMember(id, principal))
                .addObject("stamps", this.stampBookService.findStamps(id));
    }

    @PostMapping("/members/{id}/follow")
    public ModelAndView follow(@PathVariable("id") Long id, @RequestParam("on") boolean on,
                               @AuthenticationPrincipal UserDetails principal) {

        try {
            this.memberService.follow(id, on, principal);
        } catch (DataIntegrityViolationException e) {
            // A double click: the other request has just added it.
        }

        return new ModelAndView(String.format("redirect:/members/%d", id));
    }

    /** Admins only, see SecurityConfiguration. */
    @DeleteMapping("/admin/members/{id}/about")
    public ModelAndView clearAbout(@PathVariable("id") Long id) {

        this.memberService.clearAbout(id);

        return new ModelAndView(String.format("redirect:/members/%d", id));
    }

    /** "My page" in the menu, which doesn't know the member's number. */
    @GetMapping("/users/page")
    public ModelAndView ownPage(@AuthenticationPrincipal UserDetails principal) {

        return new ModelAndView(String.format("redirect:/members/%d", this.memberService.findOwnId(principal)));
    }

    /** "Stamp book" in the menu. */
    @GetMapping("/users/stamps")
    public ModelAndView ownStamps(@AuthenticationPrincipal UserDetails principal) {

        return new ModelAndView(String.format("redirect:/members/%d/stamps", this.memberService.findOwnId(principal)));
    }

    @GetMapping("/users/following")
    public ModelAndView following(@RequestParam(value = "page", defaultValue = "0") int page,
                                  @AuthenticationPrincipal UserDetails principal) {

        return new ModelAndView("following", "members", this.memberService.findFollowed(principal))
                .addObject("stories", this.memberService.findFollowedStories(
                        PageRequest.of(Math.max(page, 0), STORIES_PER_PAGE), principal));
    }

    @PatchMapping("/users/profile/about")
    public ModelAndView updateAbout(@RequestParam("about") String about,
                                    @AuthenticationPrincipal UserDetails principal,
                                    RedirectAttributes redirectAttributes) {

        redirectAttributes.addFlashAttribute("aboutSaved", this.memberService.updateAbout(about, principal));

        return new ModelAndView("redirect:/users/profile#about");
    }

    @PatchMapping("/users/profile/comment-emails")
    public ModelAndView updateCommentEmails(@RequestParam(value = "on", defaultValue = "false") boolean on,
                                            @AuthenticationPrincipal UserDetails principal,
                                            RedirectAttributes redirectAttributes) {

        this.memberService.updateCommentEmails(on, principal);
        redirectAttributes.addFlashAttribute("commentEmailsSaved", true);

        return new ModelAndView("redirect:/users/profile#emails");
    }
}
