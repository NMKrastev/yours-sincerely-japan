import javax.imageio.ImageIO;
import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManagerFactory;
import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.net.CookieManager;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.cert.CertificateFactory;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.Pattern;

/**
 * A busy day on a separate copy of the site (see run.sh).
 * <p>
 * {@code stories <folder> <count>} writes made-up stories with photos, ready for the story queue.
 * {@code visit <address> <its certificate>} sends more and more visitors at once. Each has a browser of its own: it opens a page,
 * loads that page's styles, scripts and photos (files it already has are not asked for again), reads for 3 to 10
 * seconds and opens the next one. Fails when {@link #MUST_HOLD} visitors at once are too many. (run.sh also fails when the
 * stories aren't posted or the app restarts.)
 */
public class BusyDay {

    private static final int[] VISITORS = {25, 50, 100, 200, 300, 400, 800};
    private static final int MUST_HOLD = 100;
    private static final Duration STAGE = Duration.ofSeconds(60);
    /** A page is too slow when one in twenty takes longer than this. */
    private static final long SLOW_MILLIS = 2000;

    private static final Pattern FILES = Pattern.compile(
            "(?:<link[^>]*rel=\"stylesheet\"[^>]*href|<script[^>]*src|<img[^>]*src)=\"(/[^\"]+)\"");
    private static final Pattern STORIES = Pattern.compile("href=\"(/articles/single-article/\\d+)\"");

    public static void main(String[] args) throws Exception {
        if (args[0].equals("stories")) {
            writeStories(Path.of(args[1]), Integer.parseInt(args[2]));
        } else {
            System.exit(visit(args[1], trust(Path.of(args[2]))) ? 0 : 1);
        }
    }

    private static void writeStories(Path folder, int count) throws IOException {

        final String[] categories = {"Travel", "Food", "Tips", "Guides", "Life", "Work", "Cars"};
        final Random random = new Random(1);
        for (int i = 1; i <= count; i++) {
            final Path story = Files.createDirectories(folder.resolve("%02d-made-up".formatted(i)));
            Files.writeString(story.resolve("story.txt"), "Title: Made-up story %d\nCategory: %s\n\n%s".formatted(i,
                    categories[i % categories.length],
                    "A quiet street, a small station and a warm bowl of noodles. ".repeat(8).concat("\n\n").repeat(5)));
            for (int photo = 1; photo <= 3; photo++) {
                final BufferedImage image = new BufferedImage(1600, 1067, BufferedImage.TYPE_INT_RGB);
                final Graphics2D draw = image.createGraphics();
                draw.setPaint(new GradientPaint(0, 0, new Color(random.nextInt(0xffffff)), 1600, 1067,
                        new Color(random.nextInt(0xffffff))));
                draw.fillRect(0, 0, 1600, 1067);
                // Enough detail for a file about as large as a real photo.
                for (int shape = 0; shape < 4000; shape++) {
                    draw.setColor(new Color(random.nextInt(0xffffff)));
                    draw.fillOval(random.nextInt(1600), random.nextInt(1067), random.nextInt(40), random.nextInt(40));
                }
                draw.dispose();
                ImageIO.write(image, "jpg", story.resolve(photo + ".jpg").toFile());
            }
        }
    }

    private static boolean visit(String site, SSLContext trusted) throws Exception {

        final StringBuilder report = new StringBuilder("""
                ## A busy day

                | Visitors at once | Pages a minute | Usual page | Slowest 1 in 20 | Slowest | Files (1 in 20) | Data a second | Failed | Site's processors | Visitors' processors |
                |---|---|---|---|---|---|---|---|---|---|
                """);
        System.out.print(report);
        boolean held = true;
        try (ExecutorService threads = Executors.newVirtualThreadPerTaskExecutor()) {
            for (final int visitors : VISITORS) {
                final Stage stage = new Stage(site, trusted, threads);
                stage.run(visitors);
                final String line = stage.line(visitors);
                System.out.print(line);
                report.append(line);
                if (!stage.good()) {
                    report.append("\n%d visitors at once were too many. %s\n".formatted(visitors, stage.reason()));
                    System.out.println("Too many: " + stage.reason());
                    held = visitors > MUST_HOLD;
                    break;
                }
            }
        }
        final String summary = System.getenv("GITHUB_STEP_SUMMARY");
        if (summary != null) {
            Files.writeString(Path.of(summary), report, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        }
        return held;
    }

    private static final class Stage {

        private final String site;
        private final SSLContext trusted;
        private final ExecutorService threads;
        private final Queue<Long> pages = new ConcurrentLinkedQueue<>();
        private final Queue<Long> files = new ConcurrentLinkedQueue<>();
        private final AtomicLong bytes = new AtomicLong();
        private final Map<String, Integer> problems = new ConcurrentHashMap<>();

        private long siteBusy;
        private long visitorsBusy;

        private Stage(String site, SSLContext trusted, ExecutorService threads) {
            this.site = site;
            this.trusted = trusted;
            this.threads = threads;
        }

        private void run(int visitors) throws Exception {
            final long[] before = processors();
            final long end = System.nanoTime() + STAGE.toNanos();
            final List<CompletableFuture<Void>> all = new ArrayList<>();
            for (int i = 0; i < visitors; i++) {
                all.add(CompletableFuture.runAsync(() -> {
                    // They don't all arrive in the same second.
                    pause(0, 10_000);
                    while (System.nanoTime() < end) {
                        oneVisit(end);
                    }
                }, this.threads));
            }
            all.forEach(CompletableFuture::join);
            final long[] after = processors();
            this.siteBusy = 100 * (after[0] - before[0]) / Math.max(1, after[1] - before[1]);
            this.visitorsBusy = 100 * (after[2] - before[2]) / Math.max(1, after[3] - before[3]);
        }

        /**
         * Work done and time passed, for the site's two processors and then for the visitors' two (see run.sh).
         * When the visitors' own are the busy ones, the numbers say nothing about the site.
         */
        private static long[] processors() throws IOException {
            final long[] sums = new long[4];
            for (final String line : Files.readAllLines(Path.of("/proc/stat"))) {
                if (line.matches("cpu[0-3] .*")) {
                    final int side = line.charAt(3) < '2' ? 0 : 2;
                    final String[] parts = line.split(" +");
                    for (int i = 1; i <= 8; i++) {
                        final long ticks = Long.parseLong(parts[i]);
                        // The 4th and 5th numbers are time spent waiting.
                        sums[side] += i == 4 || i == 5 ? 0 : ticks;
                        sums[side + 1] += ticks;
                    }
                }
            }
            return sums;
        }

        private void oneVisit(long end) {
            final Set<String> cached = ConcurrentHashMap.newKeySet();
            try (HttpClient browser = browser(this.trusted, this.threads)) {
                final String home = open(browser, "/", cached);
                final List<String> stories = new ArrayList<>(new LinkedHashSet<>(
                        STORIES.matcher(home).results().map(found -> found.group(1)).toList()));
                if (stories.isEmpty() && !home.isEmpty()) {
                    this.problems.merge("home page without stories", 1, Integer::sum);
                }
                Collections.shuffle(stories);
                final List<String> next = new ArrayList<>(stories.subList(0, Math.min(2, stories.size())));
                final String[] others = {"/categories/all", "/japan/phrases", "/dreams", "/search?q=station", "/places"};
                next.add(1 % (next.size() + 1), others[ThreadLocalRandom.current().nextInt(others.length)]);
                for (final String page : next) {
                    pause(3_000, 10_000);
                    if (System.nanoTime() > end) {
                        return;
                    }
                    open(browser, page, cached);
                }
                pause(3_000, 10_000);
            }
        }

        private String open(HttpClient browser, String page, Set<String> cached) {
            final String html = new String(get(browser, page, this.pages).join(), StandardCharsets.UTF_8);
            CompletableFuture.allOf(FILES.matcher(html).results().map(found -> found.group(1).replace("&amp;", "&"))
                    .filter(cached::add)
                    .map(file -> get(browser, file, this.files))
                    .toArray(CompletableFuture[]::new)).join();
            return html;
        }

        private CompletableFuture<byte[]> get(HttpClient browser, String path, Queue<Long> times) {
            final long start = System.nanoTime();
            final HttpRequest request = HttpRequest.newBuilder(URI.create(this.site + path))
                    .timeout(Duration.ofSeconds(30)).header("Accept", "text/html,image/webp,*/*")
                    // Like a browser, so the site counts these visits as it counts readers'.
                    .header("Accept-Language", "en").header("Sec-Fetch-Dest", "document").header("User-Agent", "Mozilla/5.0 (busy day)").build();
            return browser.sendAsync(request, HttpResponse.BodyHandlers.ofByteArray()).handle((answer, error) -> {
                times.add((System.nanoTime() - start) / 1_000_000);
                if (error != null) {
                    final Throwable cause = error.getCause() == null ? error : error.getCause();
                    this.problems.merge(cause.getClass().getSimpleName(), 1, Integer::sum);
                    return new byte[0];
                }
                if (answer.statusCode() != 200) {
                    this.problems.merge(answer.statusCode() + " " + path.replaceAll("\\d+", "N"), 1, Integer::sum);
                }
                this.bytes.addAndGet(answer.body().length);
                return answer.body();
            });
        }

        private int failed() {
            return this.problems.values().stream().mapToInt(Integer::intValue).sum();
        }

        private boolean good() {
            return failed() == 0 && !this.pages.isEmpty() && part(this.pages, 0.95) <= SLOW_MILLIS;
        }

        private String reason() {
            return failed() > 0 ? "Failed: " + this.problems : "More than 1 page in 20 took over " + SLOW_MILLIS + " ms.";
        }

        private String line(int visitors) {
            return "| %d | %d | %d ms | %d ms | %d ms | %d ms | %.1f MB | %d | %d%% | %d%% |%n".formatted(visitors,
                    this.pages.size() * 60 / STAGE.toSeconds(), part(this.pages, 0.5), part(this.pages, 0.95),
                    part(this.pages, 1), part(this.files, 0.95), this.bytes.get() / 1e6 / STAGE.toSeconds(), failed(),
                    this.siteBusy, this.visitorsBusy);
        }

        private static long part(Queue<Long> times, double part) {
            final List<Long> sorted = times.stream().sorted().toList();
            return sorted.isEmpty() ? 0 : sorted.get((int) Math.min(sorted.size() - 1L, (long) (sorted.size() * part)));
        }
    }

    private static void pause(int from, int to) {
        try {
            Thread.sleep(ThreadLocalRandom.current().nextInt(from, to));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static HttpClient browser(SSLContext trusted, Executor threads) {
        return HttpClient.newBuilder().sslContext(trusted).executor(threads)
                .cookieHandler(new CookieManager()).connectTimeout(Duration.ofSeconds(30)).build();
    }

    /** The copy signs its own certificate, which no browser knows: trust that one, and no other. */
    private static SSLContext trust(Path certificate) throws IOException, GeneralSecurityException {
        final KeyStore known = KeyStore.getInstance(KeyStore.getDefaultType());
        known.load(null, null);
        try (InputStream file = Files.newInputStream(certificate)) {
            known.setCertificateEntry("copy", CertificateFactory.getInstance("X.509").generateCertificate(file));
        }
        final TrustManagerFactory managers = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        managers.init(known);
        final SSLContext context = SSLContext.getInstance("TLS");
        context.init(null, managers.getTrustManagers(), null);
        return context;
    }
}
