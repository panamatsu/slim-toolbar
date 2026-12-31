package panamatsu.slimtoolbar;

import bml.api.Bml;
import bml.api.Settings;
import bml.preferences.Page;
import bml.preferences.PreferenceProvider;
import bml.preferences.Preferences;
import bml.preferences.Section;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Settings > Mods > Toolbar: Slim (through Framework: Settings): which parts of the toolbar are shown. The parts are
 * always built and only shown or hidden, so a change applies at once.
 */
public final class SlimToolbarSettings implements PreferenceProvider {
    private static final Settings STORE = Bml.mod("slim-toolbar").settings();

    /** Each setting: id to its label and default (true = shown). In menu order. */
    private static final Map<String, Object[]> ALL = new LinkedHashMap<>();
    private static final Map<String, Boolean> VALUES = new ConcurrentHashMap<>();

    private static void add(String id, String label, boolean def) { ALL.put(id, new Object[] {label, def}); }

    static {
        add("show-button-boxes", "Boxes around the text buttons", true);
        add("text-buttons-box-height", "Text buttons as tall as the display box", false);
        add("show-file", "File menu", true);
        add("show-add", "Add menu", true);
        add("show-play", "Play menu", true);
        add("show-window-buttons", "Window buttons", false);
        add("show-recorder", "Master recorder", false);
        add("show-transport-extra", "Transport: Fill button", true);
        add("show-meters", "Display: CPU and level meters", true);
        add("show-tempo", "Display: tempo and time signature", true);
        add("show-position", "Display: position", true);
        add("show-time", "Display: time", true);
        add("show-punch", "Display: punch buttons", true);
        add("show-loop", "Display: automation buttons", true);
        add("show-key", "Display: key and scale", true);
        add("show-labels", "Display: BPM, SIG and KEY labels", true);
        add("show-transport-outline", "Display: coloured outline while playing or recording", true);
        // the Edit menu's quick buttons, by their icon
        boolean dupDel = STORE.getBoolean("show-duplicate-delete", false); // the earlier single setting
        add("edit-undo", "Edit: undo", true);
        add("edit-redo", "Edit: redo", true);
        add("edit-cut", "Edit: cut", true);
        add("edit-copy", "Edit: copy", true);
        add("edit-paste", "Edit: paste", true);
        add("edit-duplicate", "Edit: duplicate", dupDel);
        add("edit-delete", "Edit: delete", dupDel);
        for (Map.Entry<String, Object[]> e : ALL.entrySet()) {
            VALUES.put(e.getKey(), STORE.getBoolean(e.getKey(), (Boolean) e.getValue()[1]));
        }
    }

    private static volatile int height = Math.max(-6, Math.min(3, STORE.getInt("height", 0)));

    /** The Toolbar height setting: steps of 2 units, from -6 (lower) to +3 (taller). */
    static int heightStep() { return height; }

    /** The Style setting: the first is the look the toolbar always had. */
    private static final String[] STYLES = {"Classic", "Islands"};
    private static volatile boolean islands = STORE.getInt("style", 0) == 1;

    static boolean islands() { return islands; }

    static boolean shown(String id) { return VALUES.getOrDefault(id, true); }

    static boolean showRecorder() { return shown("show-recorder"); }
    static boolean showWindowButtons() { return shown("show-window-buttons"); }
    /** The Bitwig logo is always shown: the toolbar keeps Bitwig's own look. */
    static boolean showLogo() { return true; }
    static boolean showTransportExtra() { return shown("show-transport-extra"); }
    static boolean showTransportOutline() { return shown("show-transport-outline"); }
    static boolean textButtonsBoxHeight() { return shown("text-buttons-box-height"); }

    /** A quick button of the Edit menu, by its icon ("undo.svg"): shown unless its setting is off; others always. */
    static boolean showQuick(String icon) {
        if (icon == null || !icon.endsWith(".svg")) return true;
        String id = "edit-" + icon.substring(0, icon.length() - 4);
        return !ALL.containsKey(id) || shown(id);
    }

    private static void set(String id, Boolean v) {
        boolean next = v != null && v;
        VALUES.put(id, next);
        STORE.putBoolean(id, next);
        SlimToolbar.applySettings();
    }

    @Override
    public void declare(final Preferences preferences) {
        final Page mods = preferences.page("mods", "Mods"); // the page every mod shares: this exact ID
        final Section section = preferences.section(mods, "slim-toolbar", "Toolbar: Slim");
        preferences.dropdown("style", "Style", STYLES)
                   .in(section)
                   .value(() -> islands ? 1 : 0, v -> {
                       if (islands == (v == 1)) return;
                       islands = v == 1;
                       STORE.putInt("style", islands ? 1 : 0);
                       SlimToolbar.applySettings();
                   });
        preferences.slider("height", "Toolbar height", -6, 3)
                   .in(section)
                   .wholeNumbers()
                   .value(() -> height, v -> {
                       int next = (int) Math.max(-6, Math.min(3, Math.round(v)));
                       if (next == height) return;
                       height = next;
                       STORE.putInt("height", next);
                       SlimToolbar.applySettings();
                   });
        for (Map.Entry<String, Object[]> e : ALL.entrySet()) {
            String id = e.getKey();
            preferences.checkbox(id, (String) e.getValue()[0])
                       .in(section)
                       .value(() -> shown(id), v -> set(id, v));
        }
    }
}
