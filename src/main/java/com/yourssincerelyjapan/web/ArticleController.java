package com.yourssincerelyjapan.web;

import com.yourssincerelyjapan.web.view.Season;
import org.springframework.http.HttpStatus;
import com.yourssincerelyjapan.exception.StoryChangedMeanwhileException;
import com.yourssincerelyjapan.exception.UnreadablePictureException;
import com.yourssincerelyjapan.security.AttemptLimits;
import com.yourssincerelyjapan.utils.SecurityUtils;
import com.yourssincerelyjapan.model.dto.ArticleDTO;
import com.yourssincerelyjapan.model.dto.StampDTO;
import com.yourssincerelyjapan.model.dto.index.GetArticleDTO;
import com.yourssincerelyjapan.model.dto.index.GetCommentDTO;
import com.yourssincerelyjapan.service.ArticleService;
import com.yourssincerelyjapan.service.CommentService;
import com.yourssincerelyjapan.service.MediaService;
import com.yourssincerelyjapan.service.MemberService;
import com.yourssincerelyjapan.service.StampBookService;
import com.yourssincerelyjapan.service.StoryMarkService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Controller;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;
import java.util.Locale;

@Controller
@RequestMapping("/articles")
public class ArticleController {

    private static final String EDITOR_VIEW = "story-editor";
    /** About 8,000 words. The editor has the same limit. */
    static final int MAX_LENGTH = 50_000;
    static final int MAX_PHOTOS = 20;
    static final String TOO_LONG = "Please keep your story under 50,000 characters.";
    static final String TOO_MANY_PHOTOS = "A story can have up to 20 photos.";
    static final String TOO_MANY_PHOTO_CHANGES = "You have added photos many times today, so these were not saved. "
            + "Please try again tomorrow.";

    private final ArticleService articleService;
    private final CommentService commentService;
    private final StoryMarkService storyMarkService;
    private final MemberService memberService;
    private final StampBookService stampBookService;
    private final MediaService mediaService;
    private final AttemptLimits attemptLimits;

    public ArticleController(ArticleService articleService, CommentService commentService,
                             StoryMarkService storyMarkService, MemberService memberService,
                             StampBookService stampBookService, MediaService mediaService,
                             AttemptLimits attemptLimits) {

        this.articleService = articleService;
        this.commentService = commentService;
        this.storyMarkService = storyMarkService;
        this.memberService = memberService;
        this.stampBookService = stampBookService;
        this.mediaService = mediaService;
        this.attemptLimits = attemptLimits;
    }

    /**
     * The article page. Its URL holds the article id, so it can be shared, bookmarked and opened in several tabs.
     */
    @GetMapping("/single-article/{id}")
    public ModelAndView getArticle(ModelAndView modelAndView,
                                       @PathVariable("id") Long id,
                                       @SessionAttribute(value = "badCommentContent", required = false) boolean badCommentContent,
                                       @SessionAttribute(value = "badCommentEditContent", required = false) boolean badCommentEditContent,
                                       @SessionAttribute(value = "commentId", required = false) Long commentId,
                                       HttpServletRequest request,
                                       @AuthenticationPrincipal UserDetails principal,
                                       @RequestParam(value = "page", defaultValue = "0") int page) {

        // Only a page number from the address: a "sort" or "size" from a visitor could cause an error page.
        final Pageable pageable = PageRequest.of(Math.max(page, 0), CommentService.COMMENTS_PER_PAGE);

        // Only an existing session: asking Spring for an HttpSession parameter would create one for every visitor.
        // The flags below can only be true when a session exists.
        final HttpSession session = request.getSession(false);

        if (badCommentContent) {

            modelAndView.addObject("badCommentContent", true);

            session.removeAttribute("badCommentContent");
        }

        if (badCommentEditContent) {

            modelAndView.addObject("badCommentEditContent", true);
            modelAndView.addObject("commentId", commentId);

            session.removeAttribute("badCommentEditContent");
            session.removeAttribute("commentId");
        }

        // Admins also see stories that are hidden from readers.
        final GetArticleDTO article = SecurityUtils.isAdmin(principal)
                ? this.articleService.getArticleToEdit(id, principal)
                : this.articleService.getSingleArticle(id);
        final Page<GetCommentDTO> comments = this.commentService.getArticleComments(pageable, id);

        modelAndView.addObject("article", article);
        modelAndView.addObject("comments", comments);
        modelAndView.addObject("commentCount", this.commentService.countArticleComments(id));
        modelAndView.addObject("marks", this.storyMarkService.findMarks(id, principal)
                .stream().map(Enum::name).toList());
        modelAndView.addObject("wantToGoCount", this.storyMarkService.countWantToGo(id));
        modelAndView.addObject("moreStories", this.articleService.findMoreStories(id));
        // The first photo is the article's picture in share previews.
        if (article.getPictures() != null && !article.getPictures().isEmpty()) {
            final Long pictureId = article.getPictures().get(0).getId();
            modelAndView.addObject("articleImage", "/media/articles/" + pictureId);
            modelAndView.addObject("articleImageText", article.getPictures().get(0).getDescription());
            // Facebook shows the picture on the first share only when it knows the size up front.
            this.mediaService.getArticlePictureDimensions(pictureId)
                    .ifPresent(dimensions -> modelAndView.addObject("articleImageSize", dimensions));
        }

        modelAndView.setViewName("article");

        return modelAndView;
    }

    /** An old address of the stories. Kept so earlier links still land somewhere. */
    @GetMapping("/single-article")
    public ModelAndView oldAddress() {

        return new ModelAndView("redirect:/");
    }

    /**
     * The empty editor. "Write in this category" opens it with that category ticked, and a first line picked on the
     * home page is shown where the story goes.
     */
    @GetMapping("/new")
    public ModelAndView createNewArticle(@RequestParam(value = "category", required = false) String category,
                                         @RequestParam(value = "line", required = false) String line) {

        final ArticleDTO story = new ArticleDTO();
        story.setSelected(category == null ? List.of() : List.of(category));

        return new ModelAndView(EDITOR_VIEW, "story", story).addObject("firstLine", firstLine(line));
    }

    /** The first lines on the home page, by a short name, so an address can't put other words into the editor. */
    private static String firstLine(String line) {

        return switch (line == null ? "" : line) {
            case "season" -> Season.now().getFirstLine();
            case "surprised" -> "A place that surprised you";
            case "known" -> "One thing you wish you'd known before going";
            default -> null;
        };
    }

    @PostMapping("/new")
    public ModelAndView createNewArticle(@Valid @ModelAttribute("story") ArticleDTO story,
                                         BindingResult bindingResult,
                                         RedirectAttributes redirectAttributes,
                                         @AuthenticationPrincipal UserDetails principal) {

        checkSize(story, 0, bindingResult);

        // The same page again, not a redirect, so nothing the writer typed is lost.
        if (bindingResult.hasErrors()) {
            return new ModelAndView(EDITOR_VIEW);
        }

        // Counted before saving, in one step, so stories sent at the same moment can't all get past the limit.
        if (!SecurityUtils.isAdmin(principal) && !this.attemptLimits.tryStory(principal.getUsername())) {
            return new ModelAndView(EDITOR_VIEW, HttpStatus.TOO_MANY_REQUESTS).addObject("tooMany", true);
        }

        final Long id;
        try {
            id = this.articleService.createArticle(story, principal.getUsername());
        } catch (UnreadablePictureException e) {
            bindingResult.rejectValue("uploadImages", "unreadable", e.getMessage());
            return new ModelAndView(EDITOR_VIEW);
        }

        redirectAttributes.addFlashAttribute("storyPosted", true);

        if (story.getPlace() != null) {
            final Long memberId = this.memberService.findOwnId(principal);
            final StampDTO stamp = this.stampBookService.findStamps(memberId).get(story.getPlace());
            // Only the first story from a place earns its stamp.
            if (stamp != null && stamp.storyId().equals(id)) {
                redirectAttributes.addFlashAttribute("newStamp", story.getPlace().getLabel());
            }
        }

        return new ModelAndView(String.format("redirect:/articles/single-article/%d", id));
    }

    @GetMapping("/edit/{id}")
    public ModelAndView editArticle(@PathVariable("id") Long id,
                                    @AuthenticationPrincipal UserDetails principal) {

        final GetArticleDTO article = this.articleService.getArticleToEdit(id, principal);

        final ArticleDTO story = new ArticleDTO();
        story.setTitle(article.getTitle());
        story.setContent(article.getContent());
        story.setSelected(article.getCategories()
                .stream()
                .map(category -> category.getName().toLowerCase(Locale.ROOT))
                .toList());
        story.setPlace(article.getPlace());
        story.setTags(String.join(", ", article.getTags()));
        story.setLastChanged(ArticleDTO.changedOn(article.getModifiedOn()));

        return new ModelAndView(EDITOR_VIEW, "story", story)
                .addObject("storyId", id)
                .addObject("pictures", article.getPictures());
    }

    @PatchMapping("/edit/{id}")
    public ModelAndView editArticle(@PathVariable("id") Long id,
                                    @Valid @ModelAttribute("story") ArticleDTO story,
                                    BindingResult bindingResult,
                                    @AuthenticationPrincipal UserDetails principal) {

        story.cutDescriptions();
        var pictures = this.articleService.getArticleToEdit(id, principal).getPictures();
        boolean changedMeanwhile = false;
        final List<Long> removed = story.getRemovePictures() == null ? List.of() : story.getRemovePictures();
        checkSize(story, pictures.stream().filter(picture -> !removed.contains(picture.getId())).count(), bindingResult);

        if (!bindingResult.hasErrors() && hasNewPhotos(story) && !SecurityUtils.isAdmin(principal)
                && !this.attemptLimits.tryPhotoChange(principal.getUsername())) {
            bindingResult.rejectValue("uploadImages", "tooMany", TOO_MANY_PHOTO_CHANGES);
        }

        if (!bindingResult.hasErrors()) {
            try {
                this.articleService.saveEditedArticle(id, story, principal);
                return new ModelAndView(String.format("redirect:/articles/single-article/%d", id));
            } catch (UnreadablePictureException e) {
                bindingResult.rejectValue("uploadImages", "unreadable", e.getMessage());
            } catch (StoryChangedMeanwhileException e) {
                // Nothing they wrote is lost. If they save once more, they have been told and mean it.
                final GetArticleDTO now = this.articleService.getArticleToEdit(id, principal);
                story.setLastChanged(ArticleDTO.changedOn(now.getModifiedOn()));
                pictures = now.getPictures();
                changedMeanwhile = true;
            }
        }

        return new ModelAndView(EDITOR_VIEW)
                .addObject("changedMeanwhile", changedMeanwhile)
                .addObject("storyId", id)
                .addObject("pictures", pictures);
    }

    private static boolean hasNewPhotos(ArticleDTO story) {
        return story.getUploadImages() != null && story.getUploadImages().stream().anyMatch(photo -> !photo.isEmpty());
    }

    /** @param kept how many of the photos it already has stay */
    private static void checkSize(ArticleDTO story, long kept, BindingResult bindingResult) {

        // Browsers count a new line as one character but send two.
        if (story.getContent() != null && story.getContent().replace("\r\n", "\n").length() > MAX_LENGTH) {
            bindingResult.rejectValue("content", "length", TOO_LONG);
        }

        final long added = story.getUploadImages() == null ? 0
                : story.getUploadImages().stream().filter(photo -> !photo.isEmpty()).count();
        if (added > 0 && kept + added > MAX_PHOTOS) {
            bindingResult.rejectValue("uploadImages", "count", TOO_MANY_PHOTOS);
        }
    }

    @DeleteMapping("/delete/{id}")
    public ModelAndView deleteArticle(ModelAndView modelAndView,
                                      @PathVariable("id") Long id,
                                      @AuthenticationPrincipal UserDetails principal) {

        boolean isDeleted = this.articleService.deleteArticle(id, principal);

        if (isDeleted) {

            modelAndView.setViewName("redirect:/");

        } else {

            modelAndView.setViewName(String.format("redirect:/articles/delete/%d", id));

        }

        return modelAndView;
    }
}
