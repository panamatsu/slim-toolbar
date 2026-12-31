package panamatsu.slimtoolbar;

import bitwig.obf.aEJ; // a level meter
import bitwig.obf.aoD; // the tempo field
import bitwig.obf.dAd; // a toggle button
import bitwig.obf.dND; // a number field
import bitwig.obf.dWb; // a row
import bitwig.obf.dWh; // a line of a given width: a separator
import bitwig.obf.dnF; // a widget with margins around it
import bitwig.obf.dqT; // an SVG image
import bitwig.obf.dve; // the base of all widgets
import bitwig.obf.iok; // a colour
import com.bitwig.graphics.BrJ; // an image ready to draw
import com.bitwig.graphics.SYo; // what widgets draw on

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * The Islands style (Settings: Style): soft capsules behind each group of the toolbar instead of the display's dark
 * box, a round play button, one set of line icons, the CPU load as a ring and the levels as two bars.
 *
 * <p>Bitwig's widgets stay the ones they are. The capsules are painted under them, the icons are swapped as they are
 * drawn, and only three things change in the layout: the display's separators are wider (they are the gaps between the
 * capsules), the meters go after the key, and the long meters are hidden. So the style changes at once, both ways.
 * The hooks are in {@link SlimToolbar}; each asks {@link #on()} first.
 */
final class Islands {
    private Islands() {
    }

    static boolean on() { return SlimToolbarSettings.islands(); }

    // ---- sizes, in interface units ----

    /** Between two capsules. */
    private static final double GAP = 6;
    /** A separator's width: a gap and some room inside the capsules on both of its sides. */
    private static final long SEPARATOR = 14;
    /** The display box's room at its left and right: the room inside its first and last capsule. */
    static final int BOX_SIDE = 11;
    /** The room between the transport buttons and the display, of which the transport's capsule takes a part. */
    static final int DISPLAY_LEFT = 11;
    private static final double TRANSPORT_RIGHT = 5;
    private static final double PLAY_MARGIN = 3;

    // ---- colours ----

    private static final iok CAPSULE = new iok(1f, 1f, 1f, 0.06f); // over the header, whatever its colour is
    private static final iok PLAY_IDLE = new iok(0.925f, 0.925f, 0.925f, 1f);
    private static final iok PLAY_ICON = new iok(0.10f, 0.10f, 0.10f, 1f);
    private static final iok TRACK = new iok(1f, 1f, 1f, 0.18f);
    private static final iok LEVEL = new iok(0.86f, 0.86f, 0.86f, 1f);
    private static final iok HOT = new iok(0.94f, 0.33f, 0.30f, 1f);

    /** Interface units to pixels for a widget. */
    private static double px(dve w, double units) { return units * com.bitwig.base.geom.MVg.cfM(w.bbz()); }

    /** A widget's place in one of the widgets it is in: x, y. */
    private static double[] place(dve w, dve in) {
        double x = 0, y = 0;
        for (dve d = w; d != null && d != in; d = d.RbC()) {
            com.bitwig.base.geom.DlD b = d.NGT();
            x += b.eLY();
            y += b.fJR();
        }
        return new double[] {x, y};
    }

    /**
     * A rounded bar, or a disc when it is as wide as high. Its own path: Bitwig's rounded rectangle flattens its
     * corners, so with a radius of half the height neither came out round.
     */
    private static void capsule(SYo g, double x, double y, double w, double h, iok colour) {
        if (w <= 0 || h <= 0) return;
        double r = Math.min(w, h) / 2;
        int steps = Math.max(6, (int) Math.ceil(r)); // of a quarter turn
        g.qoU();
        g.nVd();
        for (int i = 0; i < 4 * (steps + 1); i++) {
            int corner = i / (steps + 1);
            double a = Math.PI / 2 * (corner + 2 + (double) (i % (steps + 1)) / steps);
            double cx = corner == 1 || corner == 2 ? x + w - r : x + r, cy = corner >= 2 ? y + h - r : y + r;
            if (i == 0) g.MRY(cx + r * Math.cos(a), cy + r * Math.sin(a)); else g.cfM(cx + r * Math.cos(a), cy + r * Math.sin(a));
        }
        g.E3(); // close
        g.Hnt(colour);
        g.wGc();
        g.ucQ();
    }

    // ---- the display: one capsule per group ----

    /** The capsules of the display, in its box: they end around each separator that shows. */
    static void display(dnF box, dWb main, SYo g) {
        double w = box.Sxo(), h = box.yiX(), half = px(box, GAP) / 2, start = 0;
        double mainX = place(main, box)[0];
        for (Object k : main.jm_()) {
            if (!(k instanceof dWh separator) || !separator.uev()) continue;
            double middle = mainX + separator.zab() + separator.Sxo() / 2.0;
            capsule(g, start, 0, middle - half - start, h, CAPSULE);
            start = middle + half;
        }
        capsule(g, start, 0, w - start, h, CAPSULE);
    }

    // ---- the transport: a capsule, and a round play button ----

    /**
     * Painted by the margins around the whole toolbar row, so under the buttons and not cut by them. With the audio
     * engine off the buttons give their place to its button, of the same size: then no play disc.
     */
    static void transport(dnF frame, dWb buttons, dnF box, dAd play, boolean playing, SYo g) {
        double h = box.yiX(), y = place(box, frame)[1];
        if (!buttons.uev()) { // the engine is off: "Activate audio engine" is in their place, in one capsule of its own
            double side = px(frame, TRANSPORT_RIGHT);
            capsule(g, place(buttons, frame)[0] - side, y, buttons.Sxo() + 2 * side, h, new iok(1f, 1f, 1f, 0.12f));
            return;
        }
        double[] p = place(play, frame);
        double cx = p[0] + play.Sxo() / 2.0, cy = y + h / 2;
        double left = cx - h / 2, right = place(buttons, frame)[0] + buttons.Sxo() + px(frame, TRANSPORT_RIGHT);
        capsule(g, left, y, right - left, h, CAPSULE);
        double r = h / 2 - px(frame, PLAY_MARGIN);
        capsule(g, cx - r, cy - r, 2 * r, 2 * r, playing ? play.PEn().z().cfM(play) : PLAY_IDLE);
    }

    // ---- the layout ----

    /** Display rows whose meters were moved after the key. */
    private static final Set<dWb> METERS_LAST = Collections.newSetFromMap(new WeakHashMap<>());
    /** Bitwig's own width of the separators made wider. */
    private static final Map<dWh, Long> WIDTHS = new WeakHashMap<>();
    /** Meters this style hid: only these are shown again. */
    private static final Set<aEJ> HIDDEN = Collections.newSetFromMap(new WeakHashMap<>());
    /** Where the meters and their separator go: after the key, before the master recorder. */
    private static final int AFTER_KEY = 9;

    /** The display row's children in Bitwig's order (meters first), wherever the style put them. */
    static List<?> parts(dWb main) {
        List<?> kids = main.jm_();
        if (!METERS_LAST.contains(main) || kids.size() <= AFTER_KEY + 1) return kids;
        List<Object> own = new ArrayList<>(kids.size());
        own.add(kids.get(AFTER_KEY + 1));
        own.add(kids.get(AFTER_KEY));
        for (int i = 0; i < kids.size(); i++) if (i != AFTER_KEY && i != AFTER_KEY + 1) own.add(kids.get(i));
        return own;
    }

    /** Sets a display row up for the style chosen now. Never called while it is laid out. */
    static void arrange(dWb main) {
        boolean on = on();
        if (on != METERS_LAST.contains(main) && main.jm_().size() > AFTER_KEY + 1) {
            List<?> own = parts(main);
            if (own.get(0) instanceof dve meters && own.get(1) instanceof dWh separator) {
                main.MJ(meters);
                main.MJ(separator);
                main.IwV(on ? separator : meters, on ? AFTER_KEY : 0);
                main.IwV(on ? meters : separator, on ? AFTER_KEY + 1 : 1);
                if (on) METERS_LAST.add(main); else METERS_LAST.remove(main);
            }
        }
        // Bitwig's boxes fill their whole rectangle and paint their corners over it, in the colour behind them. Told
        // that they are see-through, they fill a rounded shape: the display's is then left out (SlimToolbar.boxFill)
        // and the fields leave no corners on the capsules.
        if (main.RbC() instanceof dnF box) { box.kFU(on); box.jbi(); }
        for (Object f : main.E3(dnF.class)) if (f instanceof dnF field) field.kFU(on);
        for (Object k : main.jm_()) if (k instanceof dWh separator) width(separator);
        if (parts(main).get(0) instanceof dve cell) {
            for (Object m : cell.E3(aEJ.class)) if (m instanceof aEJ meter) {
                follow(meter, cell);
                if (on && meter.uev()) { HIDDEN.add(meter); meter.Dah(false); }
                else if (!on && HIDDEN.remove(meter)) meter.Dah(true);
            }
            cell.Liq();
        }
        main.Liq();
        main.jbi();
    }

    private static void width(dWh separator) {
        Long own = WIDTHS.computeIfAbsent(separator, s -> s.iAj());
        long want = on() ? SEPARATOR : own;
        if (separator.iAj() != want) separator.UNj(want);
    }

    // ---- the meters ----

    private static final Set<aEJ> FOLLOWED = Collections.newSetFromMap(new WeakHashMap<>());

    /** A hidden meter doesn't repaint: its cell, where the ring and the bars are, follows its value instead. */
    private static void follow(aEJ meter, dve cell) {
        if (!FOLLOWED.add(meter)) return;
        java.lang.ref.WeakReference<dve> ref = new java.lang.ref.WeakReference<>(cell);
        double[] shown = {-1};
        meter.emh().addListener(event -> {
            if (!on()) return;
            dve c = ref.get();
            double now = level(meter);
            if (c == null || Math.abs(now - shown[0]) < 0.03) return; // less than a step to see: no repaint
            shown[0] = now;
            bitwig.obf.dpN.TVZ().runAtEndOfCurrentEvent(c::jbi);
        });
    }

    /** How full a meter is, 0 to 1. */
    private static double level(aEJ meter) {
        double v = meter.ucQ.MRY(meter.BDm());
        return Double.isNaN(v) ? 0 : Math.max(0, Math.min(1, v));
    }

    /** The meters beside an icon: the CPU's is the first of the display's three, the levels are the others. */
    private static List<aEJ> meters(dve icon) {
        List<aEJ> found = new ArrayList<>();
        for (dve d = icon.RbC(); d != null && !(d instanceof dnF); d = d.RbC()) {
            found.clear();
            for (Object m : d.E3(aEJ.class)) if (m instanceof aEJ meter) found.add(meter);
            if (found.size() >= 3) break;
        }
        return found;
    }

    private static void ring(dqT icon, SYo g) {
        List<aEJ> meters = meters(icon);
        double v = meters.isEmpty() ? 0 : level(meters.get(0));
        double cx = icon.Sxo() / 2.0, cy = icon.yiX() / 2.0, line = px(icon, 2);
        double r = Math.min(px(icon, 6), Math.min(cx, cy) - line / 2);
        g.qoU();
        g.IwV(line);
        arc(g, cx, cy, r, 1, TRACK);
        if (v > 0.01) arc(g, cx, cy, r, v, v > 0.9 ? HOT : LEVEL);
        g.ucQ();
    }

    /** Three quarters of a circle, open at the bottom, filled to a share. */
    private static void arc(SYo g, double cx, double cy, double r, double share, iok colour) {
        int steps = Math.max(2, (int) Math.ceil(28 * share));
        g.nVd();
        for (int i = 0; i <= steps; i++) {
            double a = Math.PI * (0.75 + 1.5 * share * i / steps), x = cx + r * Math.cos(a), y = cy + r * Math.sin(a);
            if (i == 0) g.MRY(x, y); else g.cfM(x, y);
        }
        g.Hnt(colour);
        g.hbP();
    }

    private static void bars(dqT icon, SYo g) {
        List<aEJ> meters = meters(icon);
        double w = px(icon, 3), h = Math.min(px(icon, 14), icon.yiX()), gap = px(icon, 2);
        double x = (icon.Sxo() - 2 * w - gap) / 2, y = (icon.yiX() - h) / 2;
        for (int i = 0; i < 2; i++, x += w + gap) {
            capsule(g, x, y, w, h, TRACK);
            double v = meters.size() > i + 1 ? level(meters.get(i + 1)) : 0;
            if (v * h >= 1) capsule(g, x, y + h * (1 - v), w, h * v, LEVEL);
        }
    }

    // ---- the icons ----

    private static final String DOT = "' fill='black' stroke='none'/>";
    private static final String AUTOMATION = "<path d='M4.4 10.4L8.6 5'/><circle cx='3.4' cy='11.6' r='1.4" + DOT
            + "<circle cx='9.6' cy='3.8' r='1.4" + DOT;
    /** Bitwig's icon (its file's name) to ours, drawn in a 16 x 16 square with round lines. */
    private static final Map<String, String> ART = new HashMap<>();

    static {
        ART.put("transport_play", "<path d='M5 3.4L12.6 8L5 12.6Z' fill='black'/>");
        ART.put("transport_stop", "<path d='M4.6 4.6H11.4V11.4H4.6Z' fill='black'/>");
        ART.put("transport_record", "<circle cx='8' cy='8' r='4.9" + DOT);
        ART.put("automation_write", AUTOMATION + "<path d='M9 10.4L10.2 13.8L11.6 11L13 13.8L14.2 10.4'/>");
        ART.put("automation_follow", AUTOMATION + "<path d='M10.2 10.2L8.6 12L10.2 13.8M12.8 10.2L14.4 12L12.8 13.8'/>");
        ART.put("abort_automation_override", "<path d='M5 2.4L2 5.4L5 8.4M2 5.4H9.4M6.6 12.6L12 10.2'/><circle cx='5.4' cy='13' r='1.3"
                + DOT + "<circle cx='13.2' cy='9.7' r='1.3" + DOT);
        ART.put("capture_midi", "<path d='M4.1 4.3A5.4 5.4 0 1 1 2.6 8M4 1.8V4.5H6.7'/><circle cx='8' cy='8' r='1.4" + DOT);
        ART.put("metronome", "<path d='M6 2.8H10L12.8 13.2H3.2ZM8 10.2L12.6 4.4'/>");
        ART.put("loop", "<path d='M7 12H5.2A4 4 0 0 1 5.2 4H10.8A4 4 0 0 1 10.8 12H9.6M11.4 10L9.4 12L11.4 14'/>");
        ART.put("punch_in", "<path d='M1.6 5.4H5.6L10.4 10.6H14.4'/>");
        ART.put("punch_out", "<path d='M1.6 10.6H5.6L10.4 5.4H14.4'/>");
        ART.put("join", "<path d='M3.2 4.4H12.8A1.4 1.4 0 0 1 14.2 5.8V10.2A1.4 1.4 0 0 1 12.8 11.6H3.2A1.4 1.4 0 0 1 1.8 10.2V5.8A1.4 1.4 0 0 1 3.2 4.4Z'/>"
                + "<path d='M8 4.4V11.6' stroke-opacity='0.5'/>");
        ART.put("legato", "<circle cx='4' cy='9.4' r='1.3" + DOT + "<circle cx='10.4' cy='7.8' r='1.3" + DOT
                + "<path d='M5.3 9.4V3.8M11.7 7.8V2.2M3.6 13.2C6.6 14.4 10 13.7 12.2 11.3'/>");
        ART.put("reverse", "<path d='M6.2 3.4V12.6H2Z' fill='black'/><path d='M9.8 3.4V12.6H14Z'/>");
    }

    private static final Map<String, BrJ> DRAWN = new HashMap<>();
    private static final Set<String> BROKEN = Collections.synchronizedSet(new java.util.HashSet<>());

    /** Draws our icon in place of Bitwig's, in the colour set by the button; false when there is none for it. */
    static boolean icon(dqT image, SYo g, boolean play) {
        String name = image.Hnt;
        if (name == null || !name.endsWith(".svg")) return false;
        name = name.substring(name.lastIndexOf('/') + 1, name.length() - 4);
        if (name.equals("meter_label_dsp")) { ring(image, g); return true; }
        if (name.equals("meter_label_io")) { bars(image, g); return true; }
        String art = ART.get(name);
        if (art == null || BROKEN.contains(name)) return false;
        BrJ drawn;
        try {
            double scale = px(image, play ? 0.875 : 1);
            String key = name + "@" + Math.round(scale * 1000);
            drawn = DRAWN.get(key);
            if (drawn == null) {
                String svg = "<svg xmlns='http://www.w3.org/2000/svg' width='16' height='16' viewBox='0 0 16 16'>"
                        + "<g fill='none' stroke='black' stroke-width='1.4' stroke-linecap='round' stroke-linejoin='round'>"
                        + art + "</g></svg>";
                drawn = image.kI_().hUR().cfM(new ByteArrayInputStream(svg.getBytes(StandardCharsets.UTF_8)), null, scale);
                DRAWN.put(key, drawn);
            }
        } catch (Throwable t) {
            BROKEN.add(name); // Bitwig's own from now on
            throw t;
        }
        if (play) g.Hnt(PLAY_ICON);
        drawn.cfM(g, Math.rint((image.Sxo() - drawn.UNj()) / 2.0), Math.rint((image.yiX() - drawn.IwV()) / 2.0));
        return true;
    }

    // ---- the tempo: its decimals smaller and dimmer ----

    private static final double SMALL = 0.74;
    private static dND painting;
    private static boolean decimals;

    static void numberStarts(dND field) {
        painting = field;
        decimals = false;
    }

    /**
     * Draws a part of the tempo, which comes as "120." and "00", with a thin space at each side of the point; false for
     * any other field. The point goes next to the decimals and the whole part next to it, without those spaces.
     */
    static boolean number(SYo g, double x, double y, String text, iok colour) {
        dND field = painting;
        if (field == null || field.TMF(aoD.class) == null) return false;
        if (decimals) {
            small(g, x, y, text, colour);
            return true;
        }
        int dot = text.indexOf('.');
        if (dot < 0) return false;
        decimals = true;
        int end = dot;
        while (end > 0 && !Character.isDigit(text.charAt(end - 1))) end--;
        String whole = text.substring(0, end);
        double point = x + g.cfM(text).IwV() - SMALL * g.cfM(".").IwV();
        small(g, point, y, ".", colour);
        g.cfM(point - g.cfM(whole).IwV(), y, whole, colour);
        return true;
    }

    private static void small(SYo g, double x, double y, String text, iok colour) {
        g.qoU();
        g.FzB(x, y); // move
        g.Hnt(SMALL, SMALL); // scale
        g.cfM(0.0, 0.0, text, colour.cfM(0.6f));
        g.ucQ();
    }

    // ---- automation: a dot before the value, not over its last digit ----

    static void automationDot(dve field, SYo g, iok colour) {
        double r = px(field, 2.5);
        g.qoU();
        g.nVd();
        g.MRY(r + px(field, 0.5), field.yiX() / 2.0, r);
        g.Hnt(colour);
        g.wGc();
        g.ucQ();
    }
}
