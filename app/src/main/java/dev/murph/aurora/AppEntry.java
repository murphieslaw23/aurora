package dev.murph.aurora;

import android.content.ComponentName;
import android.graphics.drawable.Drawable;

import java.util.Collection;

/** One launchable app shown by Aurora. */
public final class AppEntry {
    public final String packageName;
    public final String activityName;
    public final String category;
    public final String label;
    public final Drawable icon;
    /** Component key in the same format as Aurora v1: e.g. "com.foo/.MainActivity". */
    public final String key;
    /**
     * Key as produced by the pre-hardening flattenShort, which shortened any
     * class name that merely started with the package string (even without a
     * dot boundary). Equals {@link #key} except for classes like
     * package {@code com.foo} / class {@code com.foobar.Main}, where the old
     * key {@code com.foo/bar.Main} could collide with a different component.
     * Kept so pins, hidden apps and launch counts stored under the old
     * format still match; new writes always use {@link #key}.
     */
    public final String legacyKey;
    public final String searchLabel;
    public final String searchPackage;
    public final String searchClass;

    public AppEntry(String packageName, String activityName, String category, String label, Drawable icon) {
        this.packageName = packageName == null ? "" : packageName;
        this.activityName = activityName == null ? "" : activityName;
        this.category = category == null ? "" : category;
        this.label = label == null ? "" : label;
        this.icon = icon;
        this.key = flattenShort(this.packageName, this.activityName);
        this.legacyKey = legacyFlattenShort(this.packageName, this.activityName);
        this.searchLabel = AppSearch.normalize(this.label);
        this.searchPackage = AppSearch.normalize(this.packageName);
        this.searchClass = AppSearch.normalize(this.activityName);
    }

    public ComponentName component() {
        return new ComponentName(packageName, activityName);
    }

    /** True if a stored pin/hidden/count key refers to this app (either format). */
    public boolean matchesStoredKey(String storedKey) {
        return storedKey != null && (key.equals(storedKey) || legacyKey.equals(storedKey));
    }

    /** True if any stored key in {@code storedKeys} refers to this app. */
    public boolean matchesAny(Collection<String> storedKeys) {
        if (storedKeys == null) return false;
        return storedKeys.contains(key) || storedKeys.contains(legacyKey);
    }

    /**
     * Same output as ComponentName.flattenToShortString(), without Android
     * calls: the class is shortened only when it is in the package or a
     * sub-package (package prefix followed by a dot).
     */
    static String flattenShort(String pkg, String cls) {
        if (pkg == null) pkg = "";
        if (cls == null) cls = "";
        StringBuilder sb = new StringBuilder(pkg.length() + cls.length() + 1);
        sb.append(pkg).append('/');
        if (cls.startsWith(pkg) && cls.length() > pkg.length()
                && cls.charAt(pkg.length()) == '.') {
            sb.append(cls, pkg.length(), cls.length());
        } else {
            sb.append(cls);
        }
        return sb.toString();
    }

    /** The old, collision-prone shortening; only for matching stored keys. */
    static String legacyFlattenShort(String pkg, String cls) {
        if (pkg == null) pkg = "";
        if (cls == null) cls = "";
        StringBuilder sb = new StringBuilder(pkg.length() + cls.length() + 1);
        sb.append(pkg).append('/');
        if (cls.startsWith(pkg)) {
            sb.append(cls, pkg.length(), cls.length());
        } else {
            sb.append(cls);
        }
        return sb.toString();
    }

    @Override
    public String toString() {
        return label + " (" + key + ")";
    }
}
