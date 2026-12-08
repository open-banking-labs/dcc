package cn.org.openbanking.dcc.domain.shared;

import java.util.regex.Pattern;

/** Semantic version attached to a LogicalEntity only. */
public record SemVer(int major, int minor, int patch) implements Comparable<SemVer> {

    private static final Pattern PATTERN = Pattern.compile("(0|[1-9]\\d*)\\.(0|[1-9]\\d*)\\.(0|[1-9]\\d*)");

    public SemVer {
        if (major < 0 || minor < 0 || patch < 0) {
            throw new ValidationFailedException("Invalid version", "version parts must be non-negative");
        }
    }

    public static SemVer parse(String text) {
        if (text == null || !PATTERN.matcher(text).matches()) {
            throw new ValidationFailedException("Invalid version: " + text, "version must be major.minor.patch");
        }
        String[] parts = text.split("\\.");
        return new SemVer(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]), Integer.parseInt(parts[2]));
    }

    public SemVer nextMajor() {
        return new SemVer(major + 1, 0, 0);
    }

    public SemVer nextMinor() {
        return new SemVer(major, minor + 1, 0);
    }

    public SemVer nextPatch() {
        return new SemVer(major, minor, patch + 1);
    }

    @Override
    public int compareTo(SemVer other) {
        int byMajor = Integer.compare(major, other.major);
        if (byMajor != 0) {
            return byMajor;
        }
        int byMinor = Integer.compare(minor, other.minor);
        return byMinor != 0 ? byMinor : Integer.compare(patch, other.patch);
    }

    @Override
    public String toString() {
        return major + "." + minor + "." + patch;
    }
}
