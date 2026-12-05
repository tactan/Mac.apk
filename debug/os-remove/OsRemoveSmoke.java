import android.system.Os;
import android.system.ErrnoException;
import android.system.OsConstants;
import java.nio.file.*;

public class OsRemoveSmoke {
    static void check(boolean b, String message) {
        if (!b) throw new AssertionError(message);
    }
    static void expect(String path, int... errors) throws Exception {
        try { Os.remove(path); }
        catch (ErrnoException e) {
            check("remove".equals(e.functionName), "wrong functionName");
            for (int error : errors) if (e.errno == error) return;
            throw new AssertionError("wrong errno: " + e.errno, e);
        }
        throw new AssertionError("expected remove failure");
    }
    public static void main(String[] args) throws Exception {
        System.load(args[0]);
        Path root = Files.createTempDirectory("macapk-remove-smoke-");
        try {
            Path f = Files.writeString(root.resolve("partial"), "data");
            Os.remove(f.toString());
            check(!Files.exists(f), "regular file");
            expect(f.toString(), OsConstants.ENOENT);
            Path empty = Files.createDirectory(root.resolve("empty"));
            Os.remove(empty.toString());
            check(!Files.exists(empty), "empty directory");
            Path occupied = Files.createDirectory(root.resolve("occupied"));
            Path keep = Files.writeString(occupied.resolve("keep"), "keep");
            expect(occupied.toString(), OsConstants.ENOTEMPTY, OsConstants.EEXIST);
            check(Files.readString(keep).equals("keep"), "nonempty directory preserved");
            Path target = Files.writeString(root.resolve("target"), "target");
            Path link = Files.createSymbolicLink(root.resolve("link"), target.getFileName());
            Os.remove(link.toString());
            check(!Files.exists(link, LinkOption.NOFOLLOW_LINKS), "symlink removed");
            check(Files.readString(target).equals("target"), "symlink target preserved");
            Path dangling = Files.createSymbolicLink(root.resolve("dangling"), Path.of("missing"));
            Os.remove(dangling.toString());
            check(!Files.exists(dangling, LinkOption.NOFOLLOW_LINKS), "dangling symlink removed");
            Path dirLink = Files.createSymbolicLink(root.resolve("dirlink"), occupied.getFileName());
            Os.remove(dirLink.toString());
            check(Files.exists(keep) && !Files.exists(dirLink, LinkOption.NOFOLLOW_LINKS), "directory link only");
            Path unicode = Files.writeString(root.resolve("unicode-\u4e2d\u6587-\ud83d\ude00"), "data");
            expect(unicode.toString() + "\0suffix", OsConstants.EINVAL);
            check(Files.exists(unicode), "NUL did not delete truncated path");
            expect(unicode.toString() + "\ud800", OsConstants.EINVAL);
            Os.remove(unicode.toString());
            check(!Files.exists(unicode), "standard UTF-8 path");
            expect(target.resolve("child").toString(), OsConstants.ENOTDIR);
            try { Os.remove(null); throw new AssertionError("null accepted"); }
            catch (NullPointerException expected) {}
            System.out.println("PASS: Os.remove file, missing, empty/nonempty directory, symlinks, UTF-8, invalid paths and errno");
        } finally {
            try (var entries = Files.walk(root)) {
                for (Path p : entries.sorted(java.util.Comparator.reverseOrder()).toList()) Files.deleteIfExists(p);
            }
        }
    }
}
