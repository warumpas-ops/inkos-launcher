package com.inkos.launcher;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class InkPrefs {

    private static final String PREF_NAME = "inkos_prefs";
    private static final String KEY_INVERTED = "inverted";
    private static final String KEY_SHOW_ICONS = "show_icons";
    private static final String KEY_SHOW_CLOCK = "show_clock";
    private static final String KEY_PINNED_SLOTS = "pinned_slots";
    private static final String KEY_PINNED_LIST = "pinned_list";
    private static final String KEY_PINNED_SEEDED = "pinned_seeded";
    private static final String KEY_HIDDEN_SET = "hidden_set";
    private static final String KEY_MINDFUL_SET = "mindful_set";
    private static final String KEY_SHOW_HIDDEN = "show_hidden";
    private static final String KEY_HIDE_STATUS_BAR = "hide_status_bar";
    private static final String KEY_HIDE_NAV_BAR = "hide_nav_bar";

    private final SharedPreferences prefs;

    public InkPrefs(Context ctx) {
        this.prefs = ctx.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }

    public boolean isInverted() {
        return prefs.getBoolean(KEY_INVERTED, false);
    }

    public void setInverted(boolean v) {
        prefs.edit().putBoolean(KEY_INVERTED, v).apply();
    }

    public boolean isShowIcons() {
        return prefs.getBoolean(KEY_SHOW_ICONS, false);
    }

    public void setShowIcons(boolean v) {
        prefs.edit().putBoolean(KEY_SHOW_ICONS, v).apply();
    }

    public boolean isShowClock() {
        return prefs.getBoolean(KEY_SHOW_CLOCK, true);
    }

    public void setShowClock(boolean v) {
        prefs.edit().putBoolean(KEY_SHOW_CLOCK, v).apply();
    }

    public int getPinnedSlots() {
        return prefs.getInt(KEY_PINNED_SLOTS, 8);
    }

    public void setPinnedSlots(int slots) {
        prefs.edit().putInt(KEY_PINNED_SLOTS, slots).apply();
    }

    public boolean isShowHidden() {
        return prefs.getBoolean(KEY_SHOW_HIDDEN, false);
    }

    public void setShowHidden(boolean v) {
        prefs.edit().putBoolean(KEY_SHOW_HIDDEN, v).apply();
    }

    public boolean isHideStatusBar() {
        return prefs.getBoolean(KEY_HIDE_STATUS_BAR, true);
    }

    public void setHideStatusBar(boolean v) {
        prefs.edit().putBoolean(KEY_HIDE_STATUS_BAR, v).apply();
    }

    public boolean isHideNavBar() {
        return prefs.getBoolean(KEY_HIDE_NAV_BAR, true);
    }

    public void setHideNavBar(boolean v) {
        prefs.edit().putBoolean(KEY_HIDE_NAV_BAR, v).apply();
    }

    public boolean isPinnedSeeded() {
        return prefs.getBoolean(KEY_PINNED_SEEDED, false);
    }

    public void markPinnedSeeded() {
        prefs.edit().putBoolean(KEY_PINNED_SEEDED, true).apply();
    }

    public List<String> getPinnedPackages() {
        String raw = prefs.getString(KEY_PINNED_LIST, "");
        List<String> out = new ArrayList<>();
        if (raw != null && !raw.trim().isEmpty()) {
            for (String p : raw.split(",")) {
                String trimmed = p.trim();
                if (!trimmed.isEmpty() && !out.contains(trimmed)) {
                    out.add(trimmed);
                }
            }
        }
        return out;
    }

    public void savePinnedPackages(List<String> list) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < list.size(); i++) {
            if (i > 0) sb.append(",");
            sb.append(list.get(i));
        }
        prefs.edit().putString(KEY_PINNED_LIST, sb.toString()).apply();
    }

    public void togglePin(String pkg) {
        List<String> list = getPinnedPackages();
        if (list.contains(pkg)) {
            list.remove(pkg);
        } else {
            list.add(pkg);
        }
        savePinnedPackages(list);
    }

    public void movePinned(String pkg, int delta) {
        List<String> list = getPinnedPackages();
        int idx = list.indexOf(pkg);
        if (idx < 0) return;
        int next = idx + delta;
        if (next < 0 || next >= list.size()) return;
        list.remove(idx);
        list.add(next, pkg);
        savePinnedPackages(list);
    }

    public Set<String> getHiddenPackages() {
        return new HashSet<>(prefs.getStringSet(KEY_HIDDEN_SET, new HashSet<String>()));
    }

    public void toggleHidden(String pkg) {
        Set<String> set = getHiddenPackages();
        if (set.contains(pkg)) {
            set.remove(pkg);
        } else {
            set.add(pkg);
        }
        prefs.edit().putStringSet(KEY_HIDDEN_SET, set).apply();
    }

    public Set<String> getMindfulPackages() {
        return new HashSet<>(prefs.getStringSet(KEY_MINDFUL_SET, new HashSet<String>()));
    }

    public void toggleMindful(String pkg) {
        Set<String> set = getMindfulPackages();
        if (set.contains(pkg)) {
            set.remove(pkg);
        } else {
            set.add(pkg);
        }
        prefs.edit().putStringSet(KEY_MINDFUL_SET, set).apply();
    }

    public static List<String> getPreferredSeedNames() {
        return Arrays.asList(
            "phone", "dialer", "messages", "messaging", "whatsapp",
            "orbit", "notevault", "nowbb", "camera", "settings"
        );
    }
}
