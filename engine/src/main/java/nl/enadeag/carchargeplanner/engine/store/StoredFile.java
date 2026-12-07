package nl.enadeag.carchargeplanner.engine.store;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.FileTime;
import java.time.Clock;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.core.JacksonException;

/**
 * One of the app's files, read through its {@link FileFormat} and kept in memory until it changes on disk, so the
 * planner, which asks every minute, does not read and parse it again each time. A change is noticed by the file's
 * last-modified time, size and identity; a write through this store updates the memory copy at once.
 *
 * <p>A file this version cannot use is never overwritten as it is: a write first renames it to
 * {@code <name>.damaged-<time>}, such as {@code engine.json.damaged-20261017-143000}, and logs that, so the owner can
 * still find what it held. A file of a newer version, which that version can still use, is never written over,
 * removed or renamed: such a write fails, and the owner updates the app. Writes go through the {@link PrivateFiles}
 * it is made with, so the file is private on every platform. Safe to use from several threads.
 *
 * @param <T> the kind of value the file keeps
 */
public final class StoredFile<T> {

    private static final Logger LOG = LoggerFactory.getLogger(StoredFile.class);
    private static final DateTimeFormatter ASIDE_TIME =
            DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss", Locale.ROOT).withZone(ZoneOffset.UTC);

    /** What tells one version of the file from the next, without reading it. */
    private record Stamp(FileTime modified, long size, Object identity) {
    }

    private final Path path;
    private final FileFormat<T> format;
    private final PrivateFiles files;
    private final Clock clock;
    private Stamp seen;
    private Stored<T> remembered = new Stored.Absent<>();

    /**
     * Makes the store for one file; nothing is read yet.
     *
     * @param path where the file is, or will be made; its folder is made when needed
     * @param format how the file is read and written
     * @param files how the file and its folders are written privately on this platform
     * @param clock the time a file that cannot be used is renamed with; never null
     */
    public StoredFile(Path path, FileFormat<T> format, PrivateFiles files, Clock clock) {
        this.path = path;
        this.format = format;
        this.files = files;
        this.clock = clock;
    }

    /**
     * Where the file is, to tell the owner.
     *
     * @return the path this store was made with
     */
    public Path path() {
        return path;
    }

    /**
     * What the file holds now: read again only when it changed on disk since the last read or write.
     *
     * @return nothing when there is no file, the value, or why this version cannot use the file; the latter is logged
     *     once per change of the file
     */
    public synchronized Stored<T> read() {
        Stamp now;
        try {
            now = stamp();
        } catch (NoSuchFileException ignored) {
            seen = null;
            remembered = new Stored.Absent<>();
            return remembered;
        } catch (IOException e) {
            return unreadable(e);
        }
        if (!now.equals(seen)) {
            remembered = parsed();
            seen = now;
            if (remembered instanceof Stored.Unusable<T> unusable) {
                LOG.warn(path + " cannot be used: " + unusable.detail());
            }
        }
        return remembered;
    }

    /**
     * Replaces the file by this value. A file this version cannot use is renamed first, and kept; one of a newer
     * version is refused.
     *
     * @param value the value to keep
     * @throws IOException when the file was written by a newer version, or could not be renamed or written; it is
     *     then left as it was
     */
    public synchronized void write(T value) throws IOException {
        moveAsideWhenUnusable("written over");
        files.write(path, StoredJson.pretty(format.write(value)));
        remembered = new Stored.Found<>(value);
        try {
            seen = stamp();
        } catch (IOException ignored) {
            seen = null; // read again next time
        }
    }

    /**
     * Removes the file, for a value that is kept elsewhere now. A file this version cannot use is renamed instead, so
     * what it held is not lost; one of a newer version is refused.
     *
     * @throws IOException when the file was written by a newer version, or could not be removed or renamed; it is
     *     then left as it was
     */
    public synchronized void delete() throws IOException {
        moveAsideWhenUnusable("removed");
        Files.deleteIfExists(path);
        seen = null;
        remembered = new Stored.Absent<>();
    }

    /**
     * Moves the file aside to {@code <name>.damaged-<time>}, whether this version can use it or not, so the owner can
     * start again while what it held is kept, as when they choose to set up again over a file that cannot be used.
     * Never a file of a newer version, which that version can still use: the owner updates the app instead.
     * Afterwards there is no file.
     *
     * @return where the file is kept now, in the same folder
     * @throws NoSuchFileException when there is no file
     * @throws IOException when something other than a plain file is in its place, such as a folder or a link, which
     *     is not this store's to move, the file was written by a newer version, or it could not be moved; it is then
     *     left as it was
     */
    public synchronized Path setAside() throws IOException {
        if (!Files.exists(path, LinkOption.NOFOLLOW_LINKS)) {
            throw new NoSuchFileException(path.toString());
        }
        if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)) {
            throw new IOException(path + " is not a plain file, so it is not set aside");
        }
        refuseNewer(parsed(), "set aside");
        var aside = moveAside();
        LOG.warn(path + " is kept as " + aside + ", as the owner chose to start again");
        return aside;
    }

    /**
     * Keeps a copy of the file as it is now at {@code <name>.damaged-<time>}, as private as the file, before a change
     * leaves part of it out, such as damaged entries, so the owner can still find what it held. The file itself stays.
     *
     * @param why what the change leaves out, for the log
     * @return where the copy is, in the same folder
     * @throws IOException when the file could not be read or the copy could not be written
     */
    public synchronized Path keepCopy(String why) throws IOException {
        var text = Files.readString(path);
        var copy = asidePath();
        files.write(copy, text);
        LOG.warn(path + " " + why + ", so it is kept as " + copy + " first");
        return copy;
    }

    private void moveAsideWhenUnusable(String change) throws IOException {
        // something else in the file's place, such as a folder, is not ours to move: the write then fails
        if (!(read() instanceof Stored.Unusable<T> unusable) || !Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)) {
            return;
        }
        refuseNewer(unusable, change);
        var aside = moveAside();
        LOG.warn(path + " could not be used (" + unusable.detail() + "), so it is kept as " + aside
                + " before a new one is written");
    }

    /** Throws when the file was written by a newer version, naming the change it refuses, such as "removed". */
    private void refuseNewer(Stored<T> stored, String change) throws IOException {
        if (stored instanceof Stored.Unusable<T> unusable && unusable.reason() == Stored.Reason.NEWER_VERSION) {
            throw new IOException(path + " is not " + change + ": " + unusable.detail());
        }
    }

    /** Renames the file to a name beside it that is not taken yet, and forgets what it held. */
    private Path moveAside() throws IOException {
        var aside = asidePath();
        Files.move(path, aside);
        seen = null;
        remembered = new Stored.Absent<>();
        return aside;
    }

    /** A name beside the file that is not taken yet, with the time in it. */
    private Path asidePath() {
        var name = path.getFileName() + ".damaged-" + ASIDE_TIME.format(clock.instant());
        var aside = path.resolveSibling(name);
        for (int count = 2; Files.exists(aside, LinkOption.NOFOLLOW_LINKS); count++) {
            aside = path.resolveSibling(name + "-" + count);
        }
        return aside;
    }

    private Stamp stamp() throws IOException {
        var attributes = Files.readAttributes(path, BasicFileAttributes.class);
        return new Stamp(attributes.lastModifiedTime(), attributes.size(), attributes.fileKey());
    }

    private Stored<T> parsed() {
        String text;
        try {
            text = Files.readString(path);
        } catch (IOException e) {
            return unreadable(e);
        }
        try {
            return new Stored.Found<>(format.read(StoredJson.parse(text)));
        } catch (JacksonException e) {
            var location = e.getLocation();
            var where = location == null ? "" : " (line " + location.getLineNr() + ", column "
                    + location.getColumnNr() + ")";
            // Jackson's message quotes the text it stumbled on, which may be a secret
            var what = format.holdsSecrets() ? "" : ": " + e.getOriginalMessage();
            return new Stored.Unusable<>(Stored.Reason.INVALID, "not valid JSON" + where + what);
        } catch (NewerFileVersion e) {
            return new Stored.Unusable<>(Stored.Reason.NEWER_VERSION, e.getMessage());
        } catch (FormatProblem e) {
            return new Stored.Unusable<>(Stored.Reason.INVALID, e.getMessage());
        }
    }

    private Stored<T> unreadable(IOException e) {
        // an IOException names the file and the system's reason, never the content
        return new Stored.Unusable<>(Stored.Reason.UNREADABLE, e.getClass().getSimpleName() + ": " + e.getMessage());
    }
}
