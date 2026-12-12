package com.yourssincerelyjapan.web;

import com.yourssincerelyjapan.service.CommentService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.servlet.ModelAndView;

/** A lasting address for one comment: it finds the page of the story where the comment stands today. */
@Controller
public class CommentLinkController {

    private final CommentService commentService;

    public CommentLinkController(CommentService commentService) {

        this.commentService = commentService;
    }

    @GetMapping("/comments/{id}")
    public ModelAndView comment(@PathVariable("id") Long id, @AuthenticationPrincipal UserDetails principal) {

        return new ModelAndView("redirect:" + this.commentService.findLink(id, principal));
    }
}
