package dev.murph.aurora;

import android.content.ComponentName;
import android.graphics.drawable.Drawable;

/** One launchable app shown by Aurora. */
public final class AppEntry {
    public final String packageName;
    public final String activityName;
    public final String category;
    public final String label;
    public final Drawable icon;
    /** Component key in the same format as Aurora v1: e.g. "com.foo/.MainActivity". */
    public final String key;
    public final String searchLabel;
    public final String searchPackage;
    public final String searchClass;

    public AppEntry(String packageName, String activityName, String category, String label, Drawable icon) {
        this.packageName = packageName;
        this.activityName = activityName;
        this.category = category;
        this.label = label == null ? "" : label;
        this.icon = icon;
        this.key = flattenShort(packageName, activityName);
        this.searchLabel = AppSearch.normalize(this.label);
        this.searchPackage = AppSearch.normalize(packageName);
        this.searchClass = AppSearch.normalize(activityName);
    }

    public ComponentName component() {
        return new ComponentName(packageName, activityName);
    }

    /** Same output as ComponentName.flattenToShortString(), without Android calls. */
    static String flattenShort(String pkg, String cls) {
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
