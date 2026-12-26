package com.yourssincerelyjapan.repository;

import com.yourssincerelyjapan.model.enums.Prefecture;
import com.yourssincerelyjapan.model.entity.Article;
import com.yourssincerelyjapan.model.entity.User;
import com.yourssincerelyjapan.model.enums.CategoryEnum;
import com.yourssincerelyjapan.utils.Tags;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import org.springframework.data.jpa.domain.Specification;

import java.text.Normalizer;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Finds stories by words. Every word has to be in the title, the text, the writer's name, the category,
 * the place or a tag.
 * Stories with a word in the title come first, then the newest.
 */
public final class StorySearch {

    private static final int MAX_WORDS = 8;
    private static final Pattern NOT_A_WORD = Pattern.compile("[^\\p{L}\\p{M}\\p{N}]+");
    private static final Pattern JAPANESE = Pattern.compile("[\\p{IsHan}\\p{IsHiragana}\\p{IsKatakana}]");
    /** What can stand before a word. */
    private static final List<String> BEFORE_A_WORD = List.of(" ", "\n", "(", "\"", "'", "\u201c", "\u2018", "-", "\u2013", "\u2014", "/");

    private StorySearch() {
    }

    /** The words to look for, in small letters. Places and tags are written without accents, so they go too. Without signs, so they are safe inside a LIKE pattern. */
    public static List<String> words(String text) {

        if (text == null) {
            return List.of();
        }

        return Arrays.stream(NOT_A_WORD.split(
                        Tags.withoutAccents(Normalizer.normalize(text, Normalizer.Form.NFKC).toLowerCase(Locale.ROOT))))
                .filter(word -> word.length() > 1 || JAPANESE.matcher(word).find())
                .map(StorySearch::withoutPlural)
                .distinct()
                .limit(MAX_WORDS)
                .toList();
    }

    /** "temples" also finds "temple". */
    private static String withoutPlural(String word) {

        return word.length() > 3 && word.endsWith("s") && !word.endsWith("ss") ? word.substring(0, word.length() - 1) : word;
    }

    /** @param words from {@link #words}, at least one */
    public static Specification<Article> matching(List<String> words) {

        return (story, query, builder) -> {
            final Join<Article, User> writer = story.join("user", JoinType.LEFT);

            // The same question is asked once more to count the stories; that one has no order.
            if (query.getResultType() == Article.class) {
                final Predicate inTitle = builder.or(words.stream()
                        .map(word -> contains(builder, story.get("title"), word)).toArray(Predicate[]::new));
                query.orderBy(builder.asc(builder.selectCase().when(inTitle, 0).otherwise(1)),
                        builder.desc(story.get("createdOn")), builder.desc(story.get("id")));
            }

            // Stories of members whose posts are hidden stay out (User.postsHidden).
            final Predicate visible = builder.or(writer.isNull(), builder.isFalse(writer.get("postsHidden")));

            return builder.and(visible, builder.and(words.stream()
                    .map(word -> builder.or(
                            contains(builder, story.get("title"), word),
                            contains(builder, story.get("content"), word),
                            contains(builder, writer.get("fullName"), word),
                            inCategory(builder, story, word),
                            atPlace(builder, story, word),
                            withTag(builder, story, word)))
                    .toArray(Predicate[]::new)));
        };
    }

    /** Looks for the beginning of a word: "eat" finds "eating", not "weather". Japanese has no spaces, so there it may be anywhere. */
    private static Predicate contains(CriteriaBuilder builder, Expression<String> text, String word) {

        final Expression<String> small = builder.lower(text);
        if (JAPANESE.matcher(word).find()) {
            return builder.like(small, "%" + word + "%");
        }

        // First whether the word is there at all. Most stories don't have it, and then the other twelve questions, each
        // of which reads the whole text, aren't asked.
        return builder.and(builder.like(small, "%" + word + "%"),
                builder.or(builder.like(small, word + "%"),
                        builder.or(BEFORE_A_WORD.stream()
                                .map(before -> builder.like(small, "%" + before + word + "%")).toArray(Predicate[]::new))));
    }

    private static Predicate inCategory(CriteriaBuilder builder, Root<Article> story, String word) {

        final List<CategoryEnum> categories = Arrays.stream(CategoryEnum.values())
                .filter(category -> category.name().toLowerCase(Locale.ROOT).startsWith(word)).toList();

        // Asked apart, so a story in two of them comes once.
        return categories.isEmpty() ? builder.disjunction() : hasCategory(builder, story, categories);
    }

    /** A prefecture or its region: "kansai" finds the stories from Kyoto. */
    private static Predicate atPlace(CriteriaBuilder builder, Root<Article> story, String word) {

        final List<Prefecture> places = Arrays.stream(Prefecture.values())
                .filter(place -> place.getSlug().startsWith(word)
                        || Arrays.stream(place.getRegion().getLabel().toLowerCase(Locale.ROOT).split(" and "))
                        .anyMatch(region -> region.startsWith(word))).toList();

        return places.isEmpty() ? builder.disjunction() : story.get("place").in(places);
    }

    private static Predicate withTag(CriteriaBuilder builder, Root<Article> story, String word) {

        final var ids = builder.createQuery().subquery(Long.class);
        final var other = ids.from(Article.class);
        final Join<Article, String> tag = other.join("tags");
        ids.select(other.get("id")).where(contains(builder, tag, word));

        return story.get("id").in(ids);
    }

    private static Predicate hasCategory(CriteriaBuilder builder, Root<Article> story, List<CategoryEnum> categories) {

        final var ids = builder.createQuery().subquery(Long.class);
        final var other = ids.from(Article.class);
        ids.select(other.get("id")).where(other.join("categories").get("name").in(categories));

        return story.get("id").in(ids);
    }
}
