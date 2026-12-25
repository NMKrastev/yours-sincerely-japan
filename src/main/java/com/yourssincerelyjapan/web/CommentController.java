package com.yourssincerelyjapan.web;

import com.yourssincerelyjapan.utils.FormText;
import com.yourssincerelyjapan.exception.ResourceNotFoundException;
import com.yourssincerelyjapan.model.dto.CommentDTO;
import com.yourssincerelyjapan.security.AttemptLimits;
import com.yourssincerelyjapan.service.CommentService;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/articles/single-article")
public class CommentController {

    static final int MAX_LENGTH = 5000;
    static final String TOO_LONG = "Please keep it under 5,000 characters.";
    static final String TOO_MANY = "You have written many comments in a short time. Please try again in an hour.";

    private final CommentService commentService;
    private final AttemptLimits attemptLimits;

    public CommentController(CommentService commentService, AttemptLimits attemptLimits) {
        this.commentService = commentService;
        this.attemptLimits = attemptLimits;
    }

    @ModelAttribute("commentDTO")
    public void initCommentDtoModel(Model model) {
        model.addAttribute("commentDTO", new CommentDTO());
    }

    @PostMapping("/comment/{articleId}")
    public ModelAndView createComment(ModelAndView modelAndView,
                                      @PathVariable("articleId") Long articleId,
                                      @Valid CommentDTO commentDTO,
                                      BindingResult bindingResult,
                                      RedirectAttributes redirectAttributes,
                                      @AuthenticationPrincipal UserDetails principal,
                                      HttpSession session) {

        if (bindingResult.hasErrors()) {

            session.setAttribute("badCommentContent", true);

            modelAndView.setViewName(String.format("redirect:/articles/single-article/%d#comments", articleId));

            return modelAndView;
        }

        modelAndView.setViewName(String.format("redirect:/articles/single-article/%d#comments", articleId));

        final String problem = this.findProblem(commentDTO.getCommentContent(), principal);
        if (problem != null) {
            redirectAttributes.addFlashAttribute("commentProblem", problem);
            redirectAttributes.addFlashAttribute("commentWords", wordsToKeep(commentDTO.getCommentContent()));
            return modelAndView;
        }

        this.commentService.createComment(commentDTO, articleId, principal);

        return modelAndView;
    }

    @PostMapping("/comment/reply/{id}")
    public ModelAndView reply(@PathVariable("id") Long id,
                              @RequestParam("commentContent") String commentContent,
                              @AuthenticationPrincipal UserDetails principal,
                              RedirectAttributes redirectAttributes) {

        if (FormText.isEmpty(commentContent)) {
            redirectAttributes.addFlashAttribute("emptyReplyTo", id);
            return new ModelAndView("redirect:" + this.commentService.findLink(id, principal));
        }

        final String problem = this.findProblem(commentContent, principal);
        if (problem != null) {
            redirectAttributes.addFlashAttribute("replyProblemTo", id);
            redirectAttributes.addFlashAttribute("replyProblem", problem);
            redirectAttributes.addFlashAttribute("replyWords", wordsToKeep(commentContent));
            return new ModelAndView("redirect:" + this.commentService.findLink(id, principal));
        }

        final Long replyId = this.commentService.reply(id, commentContent, principal);

        return new ModelAndView("redirect:" + this.commentService.findLink(replyId, principal));
    }

    @PatchMapping("/comment/edit/{id}")
    public ModelAndView editComment(ModelAndView modelAndView,
                                    @PathVariable("id") Long id,
                                    @RequestParam("commentContent") String commentContent,
                                    @AuthenticationPrincipal UserDetails principal,
                                    HttpSession session) {

        // The browser's own limit stops this first; only a made-up request gets here.
        if (isTooLong(commentContent)) {
            throw new ResponseStatusException(HttpStatus.CONTENT_TOO_LARGE, TOO_LONG);
        }

        final Long articleId = this.commentService.editComment(id, commentContent, principal);

        if (FormText.isEmpty(commentContent)) {

            session.setAttribute("badCommentEditContent", true);
            session.setAttribute("commentId", id);
        }

        // Back to the comment itself, on whichever page of comments it is. A member whose posts are hidden still sees
        // their own story, but not the comment's link: they go back to the story's comments, as before.
        String link;
        try {
            link = this.commentService.findLink(id, principal);
        } catch (ResourceNotFoundException e) {
            link = String.format("/articles/single-article/%d#comments", articleId);
        }
        modelAndView.setViewName("redirect:" + link);

        return modelAndView;
    }

    @DeleteMapping("/comment/delete/{id}")
    public ModelAndView deleteComment(ModelAndView modelAndView,
                                      @PathVariable("id") Long id,
                                      @AuthenticationPrincipal UserDetails principal) {

        final Long articleId = this.commentService.deleteComment(id, principal);

        modelAndView.setViewName(String.format("redirect:/articles/single-article/%d#comments", articleId));

        return modelAndView;
    }

    /** Why a new comment or reply can't be saved, or null when it can. */
    private String findProblem(String words, UserDetails principal) {

        if (isTooLong(words)) {
            return TOO_LONG;
        }
        return this.attemptLimits.tryComment(principal.getUsername()) ? null : TOO_MANY;
    }

    /**
     * What to show again after the redirect. It waits in the server's memory until then, so a text over the limit isn't
     * kept: the browser stops those first, and only a made-up request sends one.
     */
    private static String wordsToKeep(String words) {

        return isTooLong(words) ? "" : words;
    }

    /** Browsers count a new line as one character but send two. */
    private static boolean isTooLong(String words) {

        return words.replace("\r\n", "\n").length() > MAX_LENGTH;
    }
}
