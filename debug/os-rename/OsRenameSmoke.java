import android.system.Os;
import android.system.ErrnoException;
import android.system.OsConstants;
import java.nio.file.*;

public class OsRenameSmoke {
    static void check(boolean b, String message) {
        if (!b) throw new AssertionError(message);
    }
    static void expect(Path a, Path b, int... errors) throws Exception {
        try {
            Os.rename(a.toString(), b.toString());
        } catch (ErrnoException e) {
            check("rename".equals(e.functionName), "wrong functionName");
            for (int error : errors) if (e.errno == error) return;
            throw new AssertionError("wrong errno: " + e.errno, e);
        }
        throw new AssertionError("expected rename failure");
    }
    public static void main(String[] args) throws Exception {
        System.load(args[0]);
        Path root = Files.createTempDirectory("macapk-rename-smoke-");
        try {
            Path a = root.resolve("source"), b = root.resolve("destination");
            Files.writeString(a, "payload");
            Os.rename(a.toString(), b.toString());
            check(!Files.exists(a) && Files.readString(b).equals("payload"), "file move");
            Files.writeString(a, "replacement");
            Os.rename(a.toString(), b.toString());
            check(!Files.exists(a) && Files.readString(b).equals("replacement"), "replace");
            Os.rename(b.toString(), b.toString());
            check(Files.readString(b).equals("replacement"), "same path");
            Path dir = Files.createDirectory(root.resolve("dir"));
            Files.writeString(dir.resolve("child"), "ok");
            Path dest = root.resolve("dir2");
            Os.rename(dir.toString(), dest.toString());
            check(!Files.exists(dir) && Files.readString(dest.resolve("child")).equals("ok"), "directory move");
            Path link = root.resolve("link"), link2 = root.resolve("link2");
            Files.createSymbolicLink(link, b.getFileName());
            Os.rename(link.toString(), link2.toString());
            check(Files.isSymbolicLink(link2) && Files.readString(link2).equals("replacement"), "symlink move");
            Path unicode = root.resolve("unicode-\u4e2d\u6587-\ud83d\ude00");
            Os.rename(b.toString(), unicode.toString());
            check(Files.readString(unicode).equals("replacement"), "UTF-8 path");
            expect(a, b, OsConstants.ENOENT);
            expect(unicode, root.resolve("missing/child"), OsConstants.ENOENT);
            Path occupied = Files.createDirectory(root.resolve("occupied"));
            Files.writeString(occupied.resolve("keep"), "keep");
            expect(dest, occupied, OsConstants.ENOTEMPTY, OsConstants.EEXIST);
            check(Files.exists(dest.resolve("child")) && Files.exists(occupied.resolve("keep")), "failed directory move preserves both");
            try {
                Os.rename(unicode.toString() + "\0suffix", b.toString());
                throw new AssertionError("NUL path accepted");
            } catch (ErrnoException e) { check(e.errno == OsConstants.EINVAL, "NUL errno"); }
            check(Files.exists(unicode), "invalid path did not rename truncated file");
            System.out.println("PASS: Os.rename file, replacement, same path, directory, symlink, Unicode, errno and NUL rejection");
        } finally {
            try (var entries = Files.walk(root)) {
                for (Path p : entries.sorted(java.util.Comparator.reverseOrder()).toList()) Files.deleteIfExists(p);
            }
        }
    }
}
