package moi3.performance;

import de.vw.mib.graphics.Color;
import de.vw.mib.graphics.font.FontAttribs;
import de.vw.mib.graphics.image.Image;
import de.vw.mib.widgets.AbstractWidget;
import de.vw.mib.widgets.StaticImage;
import de.vw.mib.widgets.TextArea;
import de.vw.mib.widgets.models.StaticImageModel;
import de.vw.mib.widgets.models.TextAreaModel;
import de.vw.mib.widgets.params.StaticImageParams;
import de.vw.mib.widgets.ui.StaticImageUI;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Properties;
import java.util.Set;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import moi3.i18n.HmiLanguage;

/** Image presentation plus the shared worker for painted tiles and the photo settings list. */
final class PictureFramePage {
    static final String IMAGE_PREFIX = "moi3-usb-photo:";
    private static final int[] DISPLAY_SHAPE = {0, 1, 2, 2, 1, 3};
    private static final long SLIDE_DURATION = TimeUnit.SECONDS.toNanos(15);
    private static final AtomicLong NEXT_IMAGE = new AtomicLong();
    private static final ScheduledThreadPoolExecutor WORKER = new ScheduledThreadPoolExecutor(1, work -> {
        Thread thread = new Thread(work, "moi3-picture-frame");
        thread.setDaemon(true);
        return thread;
    });
    private static final Frame EMPTY = new Frame("", null, null, null);
    private static volatile List<Photo> photos = Collections.emptyList();
    private static volatile Frame latest = EMPTY;
    private static Silhouette[] silhouettes;
    private static Session session;
    private static ScheduledFuture<?> polling;

    static {
        WORKER.setRemoveOnCancelPolicy(true);
    }

    private PictureFramePage() { }

    /** A null selection is a slideshow. An empty selection means Single with no chosen photo. */
    static synchronized void visible(boolean tileVisible, boolean settingsVisible, String selectedId) {
        if (!tileVisible && !settingsVisible) {
            if (session != null) {
                polling.cancel(false);
                polling = null;
                session = null;
                latest = EMPTY;
                photos = Collections.emptyList();
            }
            return;
        }
        if (session == null) {
            Path root = Boolean.getBoolean("moi3.oncar") ? Paths.get("/") :
                Paths.get(System.getProperty("moi3.local.root", ""), "tmp", "moi3-picture-frame");
            final Session active = new Session(root, new Request(tileVisible, selectedId));
            session = active;
            polling = WORKER.scheduleWithFixedDelay(active::poll, 0, 1, TimeUnit.SECONDS);
        } else {
            Request previous = session.request;
            if (previous.tileVisible != tileVisible || !Objects.equals(previous.selectedId, selectedId)) {
                session.request = new Request(tileVisible, selectedId);
                latest = EMPTY;
            }
        }
    }

    static List<Photo> photos() {
        return photos;
    }

    static UsbPictureSource.Bitmap image(String uri) {
        Frame frame = latest;
        if (frame.covered != null) {
            for (int shape = 0; shape < frame.covered.length; shape++) {
                if (uri.equals(frame.uri + "-" + shape)) return frame.covered[shape];
            }
        }
        return null;
    }

    static Face add(List<AbstractWidget> widgets, int width, int height, int displayPosition,
                    StaticImageModel backdrop, TextAreaModel title, TextAreaModel unitStyle) {
        StaticImageParams params = new StaticImageParams();
        params.x = backdrop.get_x();
        params.y = backdrop.get_y();
        params.width = backdrop.get_width();
        params.height = backdrop.get_height();
        params.layoutable = false;
        params.visible = false;
        params.image = new Image();
        StaticImage picture = new StaticImage();
        picture.init(params, "PictureFrame_Photo", 0);
        picture.setUI(new StaticImageUI());

        // Keep unavailable messages within the readable area of every factory silhouette.
        int left = displayPosition == 0 ? 64 : displayPosition == 5 ? 74 : 91;
        int right = width - (displayPosition == 0 ? 160 : 120);
        int top = DialLayout.topBelowTitle(title.get_y(), title.get_height(), title.get_lineSpacing()) + 17;
        int statusHeight = height - top - 27;
        TextArea status = PerformancePage.text("PictureFrame_Status", "", left, top + (statusHeight - 80) / 2,
            right - left, 80, unitStyle, false);
        status.set_alignmentHorizontal(1);
        status.set_alignmentVertical(1);
        status.set_baselineOffset(0);
        widgets.add(status);
        return new Face(picture, status, DISPLAY_SHAPE[displayPosition]);
    }

    static final class Face {
        private final StaticImage picture;
        private final TextArea status;
        private final int shape;
        private String renderedUri;
        private String renderedStatus = "";
        private String renderedFilename = "";
        private long languageRevision = -1;

        Face(StaticImage picture, TextArea status, int shape) {
            this.picture = picture;
            this.status = status;
            this.shape = shape;
        }

        StaticImage background() { return picture; }

        private int look;
        private Color baseColor;
        private FontAttribs baseFont;

        /**
         * Chrome only: the photo is the content, so the theme changes just the empty-state and status message (a larger,
         * brighter line; Ring centred as the standard, Bars slightly smaller). Standard restores the remembered style.
         */
        private void chrome() {
            int next = TileTheme.chrome(PerformancePage.PICTURE_FRAME);
            if (next == look) return;
            try {
                if (look == 0) {
                    baseColor = status.get_colorForeground();
                    baseFont = status.get_font();
                }
                if (next == 0) {
                    status.set_colorForeground(baseColor);
                    status.set_font(baseFont);
                } else {
                    status.set_colorForeground(new Color(ThemePalette.TEXT));
                    status.set_font(new FontAttribs(ThemeScene.FONT, next == TileThemeSettings.THEME_RING ? 34 : 30, 0));
                }
                look = next;
            } catch (RuntimeException | LinkageError failure) {
                TileTheme.chromeFailed(PerformancePage.PICTURE_FRAME, failure);
                look = 0;
                try {
                    if (baseColor != null) status.set_colorForeground(baseColor);
                    if (baseFont != null) status.set_font(baseFont);
                } catch (RuntimeException | LinkageError restoreFailure) {
                    TileFailures.once("picture frame restore", "tile theme could not restore the picture frame status style", restoreFailure);
                }
            }
        }

        void update() {
            chrome();
            Frame frame = latest;
            long language = HmiLanguage.revision();
            String nextUri = frame.uri == null ? null : frame.uri + "-" + shape;
            if (!Objects.equals(nextUri, renderedUri)) {
                Image image = nextUri == null ? null : TileIcons.pictureBackground(nextUri);
                renderedUri = image == null ? null : nextUri;
                renderedFilename = image == null ? "" : frame.photo.filename;
                picture.set_image(image == null ? new Image() : image);
                picture.set_visible(image != null);
                picture.repaint();
            }
            String key = nextUri != null && renderedUri == null ? "unavailable" : frame.status;
            if (!renderedStatus.equals(key) || languageRevision != language) {
                renderedStatus = key;
                languageRevision = language;
                status.set_text(key.isEmpty() ? "" : TileText.text("tile.picture." + key));
            }
        }

        void snapshot(Properties status, String prefix) {
            status.setProperty(prefix + "picture.state", renderedUri == null ? renderedStatus : "image");
            status.setProperty(prefix + "picture.photo", renderedFilename);
            status.setProperty(prefix + "picture.count", Integer.toString(photos().size()));
            status.setProperty(prefix + "picture.worker", Boolean.toString(workerActive()));
            status.setProperty(prefix + "picture.visible", Boolean.toString(picture.is_visible()));
            status.setProperty(prefix + "picture.x", Integer.toString(picture.get_x()));
            status.setProperty(prefix + "picture.y", Integer.toString(picture.get_y()));
            status.setProperty(prefix + "picture.width", Integer.toString(picture.get_width()));
            status.setProperty(prefix + "picture.height", Integer.toString(picture.get_height()));
        }
    }

    private static synchronized boolean workerActive() {
        return session != null;
    }

    static final class Photo {
        final String id, name;

        Photo(String id, String name) {
            this.id = id;
            this.name = name;
        }
    }

    private static final class Request {
        final boolean tileVisible;
        final String selectedId;

        Request(boolean tileVisible, String selectedId) {
            this.tileVisible = tileVisible;
            this.selectedId = selectedId;
        }
    }

    private static final class Frame {
        final String status, uri;
        final UsbPictureSource.Photo photo;
        final UsbPictureSource.Bitmap[] covered;

        Frame(String status, String uri, UsbPictureSource.Photo photo, UsbPictureSource.Bitmap[] covered) {
            this.status = status;
            this.uri = uri;
            this.photo = photo;
            this.covered = covered;
        }

        static Frame message(String status, Frame previous) {
            return previous.covered == null && status.equals(previous.status) ? previous : new Frame(status, null, null, null);
        }
    }

    private static final class Silhouette {
        final int width, height;
        final byte[] alpha;

        Silhouette(PngRgba image) {
            width = image.width;
            height = image.height;
            alpha = new byte[width * height];
            for (int pixel = 0; pixel < alpha.length; pixel++) alpha[pixel] = image.pixels[pixel * 4 + 3];
        }
    }

    private static UsbPictureSource.Bitmap[] cover(UsbPictureSource.Bitmap bitmap) throws IOException {
        if (silhouettes == null) {
            Silhouette[] loaded = new Silhouette[4];
            // These packaged black backgrounds retain the exact factory edge alpha in every slot role.
            for (int shape = 0; shape < loaded.length; shape++) {
                try (InputStream input = PictureFramePage.class.getResourceAsStream("backgrounds/black-" + shape + ".png")) {
                    if (input == null) throw new IOException("Factory tile silhouette is unavailable");
                    loaded[shape] = new Silhouette(PngRgba.read(input));
                }
            }
            silhouettes = loaded;
        }
        UsbPictureSource.Bitmap[] result = new UsbPictureSource.Bitmap[silhouettes.length];
        for (int shape = 0; shape < result.length; shape++) {
            Silhouette mask = silhouettes[shape];
            result[shape] = UsbPictureSource.cover(bitmap, mask.width, mask.height, mask.alpha);
        }
        return result;
    }

    private static final class Session {
        final Path root;
        final Set<UsbPictureSource.Photo> failed = new HashSet<>();
        volatile Request request;
        private Request handled;
        private Frame frame = EMPTY;
        private long shownAt;
        private List<UsbPictureSource.Photo> previous = Collections.emptyList();
        private List<Photo> choices = Collections.emptyList();

        Session(Path root, Request request) {
            this.root = root;
            this.request = request;
        }

        void poll() {
            Request wanted = request;
            UsbPictureSource.Listing listing = UsbPictureSource.scan(root);
            if (!listing.photos.equals(previous)) {
                previous = listing.photos;
                failed.retainAll(previous);
                choices = choices(previous);
            }
            if (handled != wanted) {
                handled = wanted;
                frame = EMPTY;
            }
            if (wanted.tileVisible) update(listing, wanted.selectedId);
            synchronized (PictureFramePage.class) {
                if (session != this) return;
                photos = choices;
                if (request == wanted) latest = frame;
            }
        }

        private void update(UsbPictureSource.Listing listing, String selected) {
            if ("".equals(selected)) {
                frame = Frame.message("choose", frame);
                return;
            }
            if (!listing.mounted) {
                frame = Frame.message("noUsb", frame);
                return;
            }
            if (listing.photos.isEmpty()) {
                frame = Frame.message(selected == null ? "empty" : "unavailable", frame);
                return;
            }
            int current = frame.photo == null ? -1 : listing.photos.indexOf(frame.photo);
            if (current < 0 && frame.covered != null) frame = EMPTY;
            long now = System.nanoTime();
            if (selected == null && current >= 0 && now - shownAt < SLIDE_DURATION) return;
            if (selected != null && current >= 0 && selected.equals(frame.photo.id)) return;

            UsbPictureSource.Photo next = next(listing.photos, selected, current);
            if (next == null) {
                if (frame.covered == null) frame = Frame.message("unavailable", frame);
                return;
            }
            if (next.equals(frame.photo)) {
                shownAt = now;
                return;
            }
            try {
                UsbPictureSource.Bitmap bitmap = UsbPictureSource.decode(next);
                UsbPictureSource.Bitmap[] variants = cover(bitmap);
                frame = new Frame("", IMAGE_PREFIX + NEXT_IMAGE.incrementAndGet(), next, variants);
                shownAt = System.nanoTime();
            } catch (IOException | RuntimeException | LinkageError unavailable) {
                failed.add(next);
                if (!Boolean.getBoolean("moi3.oncar")) System.err.println("[PICTURE FRAME] Decode unavailable: " + unavailable);
                if (frame.covered == null) frame = Frame.message("unavailable", frame);
            }
        }

        private UsbPictureSource.Photo next(List<UsbPictureSource.Photo> entries, String selected, int current) {
            for (int step = 1; step <= entries.size(); step++) {
                UsbPictureSource.Photo candidate = entries.get((current + step) % entries.size());
                if (!failed.contains(candidate) && (selected == null || selected.equals(candidate.id))) return candidate;
            }
            return null;
        }

        private static List<Photo> choices(List<UsbPictureSource.Photo> entries) {
            Map<String, Integer> duplicates = new HashMap<>();
            for (UsbPictureSource.Photo photo : entries) duplicates.merge(photo.filename, 1, Integer::sum);
            List<Photo> choices = new ArrayList<>();
            for (UsbPictureSource.Photo photo : entries) {
                String name = photo.filename.replaceAll("\\p{Cntrl}", " ");
                if (duplicates.get(photo.filename) > 1) name += " (USB " + photo.port + "/" + photo.partition + ")";
                choices.add(new Photo(photo.id, name));
            }
            return Collections.unmodifiableList(choices);
        }
    }
}
