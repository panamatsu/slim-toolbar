package panamatsu.slimtoolbar;

import bitwig.obf.Sxr; // a size in interface units
import bitwig.obf.aCf; // the window toolbar
import bitwig.obf.aCp; // a project window
import bitwig.obf.aBW; // a project window's content panel
import bitwig.obf.dWr; // a holder that rebuilds its widget when a value changes
import bitwig.obf.dWs; // the base of dWr (its disposal, iy_())
import bitwig.obf.dwh; // a window with a header (tabs, logo, window buttons)
import bitwig.obf.aql; // the key (root note and scale) field in the transport display
import bitwig.obf.dWa; // a widget's stretch weight in a row
import bitwig.obf.dWb; // a row or column of widgets
import bitwig.obf.dWh; // a separator line
import bitwig.obf.doq; // a window body: the header above, the content below
import bitwig.obf.dYc; // a row of three slots: left, middle, right
import bitwig.obf.dXD; // a stack: each child over the one before, all the same size
import bitwig.obf.dqs; // a layer that places each of its children where it is told
import bitwig.obf.dLC; // the text box a number field opens to type its value
import bitwig.obf.duG; // the base of all windows
import bitwig.obf.dAa; // a push button
import bitwig.obf.dAd; // a toggle button (also the face of the toolbar's menus)
import bitwig.obf.eeM; // a button's frame painter
import bitwig.obf.dsp; // a toolbar menu with its quick buttons (Edit: undo, redo, duplicate, delete)
import bitwig.obf.dsj; // one of a menu's quick buttons
import bitwig.obf.dWo; // a row a menu makes its quick buttons in
import bitwig.obf.iok; // a colour
import bitwig.obf.dnF; // a widget with margins around it
import bitwig.obf.dve; // the base of all widgets
import bitwig.obf.JY2; // a minimum size in interface units
import bitwig.obf.svm; // a size
import bml.api.Arg;
import bml.api.At;
import bml.api.Bml;
import bml.api.Hook;
import bml.api.Return;
import bml.api.This;

import java.util.Collections;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * A lower window toolbar. The toolbar is built once per window in aCf.MRY(aBW, aCp, boolean), on the UI thread:
 * <ul>
 * <li>a left row: the File menu, the transport buttons (with the Play menu), a separator;</li>
 * <li>the transport display, in the middle;</li>
 * <li>a right row: the Add menu, the Edit menu with the edit buttons, a separator;</li>
 * </ul>
 * each row wrapped in margins (dnF), the three together in one row, wrapped in the toolbar's own margins.
 *
 * <p>The calls that add those widgets to their rows are replaced: the transport buttons and the display go into the
 * middle row side by side, centred together, and the Add menu goes into the left row, after File. The vertical margins are
 * trimmed and the toolbar buttons' height (aCf.ERO(), used by the toolbar only) is lowered.
 */
public final class SlimToolbar {
    /** Toolbar button height, in interface units (Bitwig: 37). */
    private static final long BUTTON_HEIGHT = 22;
    /** Toolbar button width, in interface units (Bitwig: 41). */
    private static final long BUTTON_WIDTH = 24;
    /** Largest vertical margin kept around the toolbar's rows and around the toolbar (Bitwig: 2, and 1 / 5). */
    private static final int MAX_V_MARGIN = 1;

    /** Extra room after the right row, so its last button isn't cut by the window's edge. */
    private static final int RIGHT_EXTRA = 12;

    private static final Sxr BUTTON = new Sxr(BUTTON_HEIGHT);
    private static final JY2 BUTTON_W = new JY2(BUTTON_WIDTH);

    private static final Bml.Mod MOD = Bml.mod("slim-toolbar");
    private static final Set<String> SAID = new HashSet<>();
    private static int errors;

    /** The toolbar being built: its left row and its transport buttons, held until the middle row is filled. */
    private static dWb left;
    private static dve transport;
    /** The left row's stretching spacer: added after the Add menu, so the menus stay together. */
    private static dve spacer;

    private SlimToolbar() {
    }

    private static void once(String what) {
        if (SAID.size() < 120 && SAID.add(what)) MOD.log(what);
    }

    private static void error(String where, Throwable t) {
        if (errors++ < 10) MOD.log(where + " failed", t);
    }

    // ---- button height ----

    @Hook(id = "button-height", target = aCf.class, method = "ERO()Lsvm;", at = At.WRAP_RETURN)
    public static svm buttonHeight(@Return svm original) {
        once("button height lowered");
        return BUTTON;
    }

    @Hook(id = "button-width", target = aCf.class, method = "BNq()Lsvm;", at = At.WRAP_RETURN)
    public static svm buttonWidth(@Return svm original) {
        once("button width lowered");
        return BUTTON_W;
    }

    // ---- the rows: which widget goes where ----

    /** 1st add: the File menu, into the left row. The left row is noted. */
    @Hook(id = "add-file", target = aCf.class, method = "MRY(LaBW;LaCp;Z)V", at = At.REPLACE_CALL,
            callOwner = dWb.class, call = "HL(Ldve;)V", occurrence = 1)
    public static void addFile(dWb row, dve widget) {
        left = row;
        transport = null;
        spacer = null;
        editMenu = null;
        afterEdit = null;
        menuButton(widget, "show-file");
        row.HL(widget);
    }

    /** 2nd add: the transport buttons. Held back, for the middle row. */
    @Hook(id = "add-transport", target = aCf.class, method = "MRY(LaBW;LaCp;Z)V", at = At.REPLACE_CALL,
            callOwner = dWb.class, call = "HL(Ldve;)V", occurrence = 2)
    public static void addTransport(dWb row, dve widget) {
        if (left == row && widget != null) {
            transport = widget;
            once("transport buttons held for the middle");
        } else {
            row.HL(widget);
        }
    }

    /** 3rd add: the left row's spacer. Held back until the Add menu is in. */
    @Hook(id = "add-spacer", target = aCf.class, method = "MRY(LaBW;LaCp;Z)V", at = At.REPLACE_CALL,
            callOwner = dWb.class, call = "HL(Ldve;)V", occurrence = 3)
    public static void addSpacer(dWb row, dve widget) {
        if (left == row && widget != null) {
            spacer = widget;
        } else {
            row.HL(widget);
        }
    }

    /** 4th add: the Add menu, into the left row instead of the right one. */
    @Hook(id = "add-add-menu", target = aCf.class, method = "MRY(LaBW;LaCp;Z)V", at = At.REPLACE_CALL,
            callOwner = dWb.class, call = "HL(Ldve;)V", occurrence = 4)
    public static void addAddMenu(dWb row, dve widget) {
        menuButton(widget, "show-add");
        toLeft(row, widget);
        placePlayMenu(left != null ? left : row);
        dve held = spacer;
        spacer = null;
        if (held != null) {
            if (left != null) left.HL(held); else row.HL(held);
        }
    }

    /** The right row's Edit menu (with its edit buttons) and the widget after it, held until its spacer comes. */
    private static dve editMenu;
    private static dve afterEdit;

    /** 5th add: the Edit menu with its buttons. Held back: the right row's spacer goes first. */
    @Hook(id = "add-edit-menu", target = aCf.class, method = "MRY(LaBW;LaCp;Z)V", at = At.REPLACE_CALL,
            callOwner = dWb.class, call = "HL(Ldve;)V", occurrence = 5)
    public static void addEditMenu(dWb row, dve widget) {
        editMenu = widget;
    }

    /** 6th add: the widget after the Edit menu. Held back too. */
    @Hook(id = "add-after-edit", target = aCf.class, method = "MRY(LaBW;LaCp;Z)V", at = At.REPLACE_CALL,
            callOwner = dWb.class, call = "HL(Ldve;)V", occurrence = 6)
    public static void addAfterEdit(dWb row, dve widget) {
        afterEdit = widget;
    }

    /** 7th add: the right row's spacer, then the held widgets: the group ends at the right edge of the window. */
    @Hook(id = "add-right-spacer", target = aCf.class, method = "MRY(LaBW;LaCp;Z)V", at = At.REPLACE_CALL,
            callOwner = dWb.class, call = "HL(Ldve;)V", occurrence = 7)
    public static void addRightSpacer(dWb row, dve widget) {
        flushRight(row);
        row.HL(widget);
        once("edit group kept next to the display");
    }

    private static void flushRight(dWb row) {
        dve a = editMenu, b = afterEdit;
        editMenu = null;
        afterEdit = null;
        if (a != null) row.HL(a);
        if (b != null) row.HL(b);
    }

    private static void toLeft(dWb row, dve widget) {
        try {
            if (left != null && left != row) {
                left.HL(widget);
                once("menu moved next to File");
                return;
            }
        } catch (Throwable t) {
            error("moving a menu", t);
        }
        row.HL(widget);
    }

    /** The Play menu ("Play" with its dropdown), held from the transport group until the left row has the Add menu. */
    private static dve playMenu;

    /** The transport group's first add (aCf.cfM(aBF, lBQ)): the Play menu. Held, for the left row with File and Add. */
    @Hook(id = "play-menu-left", target = aCf.class, method = "cfM(LaBF;Lcom/bitwig/ramona/core/lBQ;)Ldve;",
            at = At.REPLACE_CALL, callOwner = bitwig.obf.dWY.class, call = "HL(Ldve;)V", occurrence = 1)
    public static void playMenuLeft(bitwig.obf.dWY group, dve menu) {
        if (menu == null) { group.HL(menu); return; }
        playMenu = menu;
        menuButton(menu, "show-play");
        playMenuWidth(menu);
        once("play menu held for the left row");
    }

    /**
     * The Play menu is made with the transport's button width (aCf.BNq(), Slim's slim width for icons), so its box
     * came as narrow as its word: its button gets Bitwig's toolbar width (w3.TMF), the one File and Add keep.
     */
    private static void playMenuWidth(dve menu) {
        try {
            java.util.List<?> kids = menu instanceof bitwig.obf.dvW c ? c.jm_() : menu.vJT();
            if (kids != null) for (Object k : kids) if (k instanceof dAd b) b.a_(bitwig.obf.w3.TMF);
            once("play menu as wide as File and Add");
        } catch (Throwable t) { error("the play menu's width", t); }
    }

    /** Puts the held Play menu at the end of a row, if there is one held. */
    private static void placePlayMenu(dWb row) {
        dve menu = playMenu;
        playMenu = null;
        if (menu == null || row == null) return;
        try {
            menu.E3(0.5f);
            row.HL(menu);
            once("play menu moved next to Add");
        } catch (Throwable t) {
            error("placing the play menu", t);
        }
    }

    /** The left and right groups, held for the three-slot row; its right slot, until the right group comes. */
    private static dve leftGroup;
    private static dWb rightSlot;

    /** The toolbar row's first add: the left group. Held for the three-slot row. */
    @Hook(id = "add-left-group", target = aCf.class, method = "MRY(LaBW;LaCp;Z)V", at = At.REPLACE_CALL,
            callOwner = dWb.class, call = "cfM(Ldve;F)V", occurrence = 1)
    public static void addLeftGroup(dWb row, dve group, float weight) {
        leftGroup = group;
        rightSlot = null;
    }

    /** The toolbar row's last add: the right group, into the three-slot row's right slot. */
    @Hook(id = "add-right-group", target = aCf.class, method = "MRY(LaBW;LaCp;Z)V", at = At.REPLACE_CALL,
            callOwner = dWb.class, call = "cfM(Ldve;F)V", occurrence = 2)
    public static void addRightGroup(dWb row, dve group, float weight) {
        dWb slot = rightSlot;
        rightSlot = null;
        if (slot != null) {
            try {
                dWa.cfM(group, 0.0f);
                group.E3(0.5f);
                slot.HL(group);
                RIGHT_GROUPS.add(group);
                slot.JJY(); // free space after: the group sits against the display
                return;
            } catch (Throwable t) {
                error("placing the right group", t);
            }
        }
        row.cfM(group, weight);
    }

    /**
     * 8th add: the transport display. The toolbar row gets one three-slot row instead: on the left the left group,
     * free space and the transport buttons (so they sit against the display), the display in the middle, the right
     * group on the right. Its middle is kept centred (see centreMiddle).
     */
    @Hook(id = "add-display", target = aCf.class, method = "MRY(LaBW;LaCp;Z)V", at = At.REPLACE_CALL,
            callOwner = dWb.class, call = "HL(Ldve;)V", occurrence = 8)
    public static void addDisplay(dWb row, dve display) {
        dve buttons = transport, group = leftGroup;
        transport = null;
        leftGroup = null;
        if (spacer != null && left != null) left.HL(spacer); // the Add menu never came: keep the spacer left
        spacer = null;
        left = null;
        try {
            dWb leftSlot = dWb.IwV(0);
            leftSlot.E3(0.5f);
            if (group != null) { dWa.cfM(group, 0.0f); group.E3(0.5f); leftSlot.HL(group); }
            placePlayMenu(leftSlot); // the Add menu never came
            leftSlot.JJY();
            if (buttons != null) { dWa.cfM(buttons, 0.0f); buttons.E3(0.5f); leftSlot.HL(buttons); }
            dWb right = dWb.IwV(0);
            right.E3(0.5f);
            // the display between two invisible pads: they make up for the header's uneven sides (see centreMiddle)
            dWh padL = dWh.cfM(0L, CLEAR), padR = dWh.cfM(0L, CLEAR);
            dWb middle = dWb.IwV(0);
            middle.E3(0.5f);
            middle.HL(padL);
            middle.HL(display);
            middle.HL(padR);
            dYc three = dYc.cfM(leftSlot, middle, right);
            CENTRED.add(three);
            PADS.put(three, new dWh[] {padL, padR});
            rightSlot = right;
            row.HL(three);
            once("display centred in a three-slot row");
        } catch (Throwable t) {
            error("building the three-slot row", t);
            if (group != null) row.cfM(group, 0.0f);
            if (buttons != null) row.HL(buttons);
            row.HL(display);
        }
    }

    // ---- centring ----
    // A three-slot row (dYc.iK_()) gives its middle up to the middle's largest size first, then shares what is
    // left between the sides. For the rows here (the header and the toolbar row) the middle's largest size is
    // capped so both sides can be as wide as the wider one: the middle then sits in the centre of the row, and
    // with the header row the width of the window, in the centre of the window.

    private static final Set<dYc> CENTRED = Collections.newSetFromMap(new WeakHashMap<>());
    /** Per toolbar row, the pads left and right of the display. */
    private static final Map<dYc, dWh[]> PADS = new WeakHashMap<>();
    /** Per header slot, its centre's offset from the window's centre (right side wider than the left: > 0). */
    private static final Map<dWb, Long> SLOT_SKEW = new WeakHashMap<>();

    /**
     * At the start of the header's layout: the header's skew from its sides, then every toolbar row under it gets
     * its pads, so they are right in this same pass (set during the toolbar row's own layout, they showed one
     * layout late: the display jumped to the centre at the first change).
     */
    private static void presetPads(dYc header) {
        try {
            com.bitwig.base.geom.IBe h = com.bitwig.base.geom.IBe.cfM;
            if (!(header.FzB instanceof dWb slot) || !HEADER_SLOTS.contains(slot)) return;
            slimMenus(slot, 0);
            long l = header.Hnt != null ? header.Hnt.TtY(h) : 0L;
            long r = header.IwV != null ? header.IwV.TtY(h) : 0L;
            SLOT_SKEW.put(slot, r - l);
            long slotW = Math.max(slot.TtY(h), header.TMF(h) - l - r);
            for (Map.Entry<dYc, dWh[]> e : new java.util.ArrayList<>(PADS.entrySet())) {
                dYc row = e.getKey();
                if (row == null || !attached(row, slot)) continue;
                dWh[] pads = e.getValue();
                long rl = row.Hnt != null ? row.Hnt.TtY(h) : 0L;
                long rr = row.IwV != null ? row.IwV.TtY(h) : 0L;
                long display = row.FzB != null ? row.FzB.TtY(h) - pads[0].TtY(h) - pads[1].TtY(h) : 0L;
                // the pads stay 0 wide: the display is placed on the window's centre by placeMiddle instead
            }
        } catch (Throwable t) {
            error("placing the display's pads", t);
        }
    }

    /** Menus already given the slim height. */
    private static final Set<bitwig.obf.dLh> SLIM_MENUS = Collections.newSetFromMap(new WeakHashMap<>());

    /**
     * The toolbar's menus (dLh: File, Add, Edit...) that Bitwig builds outside aCf get its own button height (37, w3.UNj)
     * instead of the slim one: they kept the toolbar 39 high, so it couldn't follow a lower header. They get BUTTON.
     */
    private static void slimMenus(dve d, int depth) {
        if (d instanceof bitwig.obf.dLh menu) {
            if (SLIM_MENUS.add(menu)) {
                try {
                    menu.MRY(textButtonHeight());
                    // centred in the row, it and its holders: at Bitwig's height they filled it, so they sat at the top
                    menu.E3(0.5f);
                    dve up = menu.RbC();
                    for (int i = 0; i < 2 && up != null; i++, up = up.RbC()) up.E3(0.5f);
                    once("menus at the slim height");
                } catch (Throwable t) { error("a menu's height", t); }
            }
            return;
        }
        if (depth > 24) return;
        java.util.List<?> kids = d instanceof bitwig.obf.dvW c ? c.jm_() : d.vJT();
        if (kids != null) for (Object k : kids) if (k instanceof dve x) slimMenus(x, depth + 1);
    }

    // ---- the display box on the window's centre ----
    // A three-slot row (dYc.iK_) places its left part from 0 to L, its middle from L to w - R and its right part
    // from w - R to w (dJY.cfM(child, start, end, axis, align)). In the toolbar row the middle (the display) is
    // moved so its box sits on the window's centre, whatever the header holds at its sides (the logo, the menus,
    // the icons): the left part then ends where the middle starts (the transport buttons stay against the display)
    // and the right part starts where it ends. The middle keeps its size; it is not moved past either part's minimum.

    /** The right part's start worked out when the middle was placed, for the right part's own placement. */
    private static long middleEnd = -1;

    @Hook(id = "middle-on-centre", target = dYc.class, method = "iK_()V", at = At.REPLACE_CALL,
            callOwner = bitwig.obf.dJY.class, call = "cfM(Ldve;JJLcom/bitwig/base/geom/IBe;F)V", occurrence = 3)
    public static void middleOnCentre(dve middle, long start, long end, com.bitwig.base.geom.IBe axis, float align) {
        middleEnd = -1;
        try {
            dve parent = middle.RbC();
            if (parent instanceof dYc row && PADS.containsKey(row) && axis == com.bitwig.base.geom.IBe.cfM) {
                long w = row.TMF(axis), m = end - start;
                long rowX = 0;
                dve top = row;
                for (dve d = row; d != null; d = d.RbC()) { rowX += d.zab(); top = d; }
                long window = top.Sxo();
                // the box's centre inside the middle, as the last layout placed it (half the middle before that)
                long boxCentre = m / 2;
                for (dnF box : BOXES.keySet()) {
                    if (box == null || !attached(box, middle) || box.Sxo() <= 0) continue;
                    long x = 0;
                    for (dve d = box; d != null && d != middle; d = d.RbC()) x += d.zab();
                    boxCentre = x + box.Sxo() / 2;
                    break;
                }
                long p = window / 2 - rowX - boxCentre;
                long lo = row.Hnt != null ? row.Hnt.TtY(axis) : 0L;
                long hi = w - m - (row.IwV != null ? row.IwV.TtY(axis) : 0L);
                if (window > 0 && hi >= lo) {
                    p = Math.max(lo, Math.min(hi, p));
                    if (row.Hnt != null) bitwig.obf.dJY.cfM(row.Hnt, 0L, p, axis, 0f); // the left part ends at the middle
                    bitwig.obf.dJY.cfM(middle, p, p + m, axis, align);
                    middleEnd = p + m;
                    once("display box on the window's centre");
                    return;
                }
            }
        } catch (Throwable t) {
            error("placing the display on the centre", t);
        }
        bitwig.obf.dJY.cfM(middle, start, end, axis, align);
    }

    @Hook(id = "right-after-middle", target = dYc.class, method = "iK_()V", at = At.REPLACE_CALL,
            callOwner = bitwig.obf.dJY.class, call = "cfM(Ldve;JJLcom/bitwig/base/geom/IBe;F)V", occurrence = 5)
    public static void rightAfterMiddle(dve right, long start, long end, com.bitwig.base.geom.IBe axis, float align) {
        long from = middleEnd;
        middleEnd = -1;
        if (from >= 0 && from <= end && right.RbC() instanceof dYc row && PADS.containsKey(row)) {
            bitwig.obf.dJY.cfM(right, from, end, axis, align);
            return;
        }
        bitwig.obf.dJY.cfM(right, start, end, axis, align);
    }

    /** Moves the display back to the window's centre: a pad as wide as the skew on the side it would move away from. */
    private static void unskew(dYc row, long spare) {
        dWh[] pads = PADS.get(row);
        if (pads == null) return;
        long skew = 0;
        for (dve p = row.RbC(); p != null; p = p.RbC()) {
            if (p instanceof dWb slot && HEADER_SLOTS.contains(slot)) { skew = SLOT_SKEW.getOrDefault(slot, 0L); break; }
        }
        try {
            if (Math.abs(skew) > Math.max(0L, spare)) skew = 0; // no room: centred in the toolbar, as before
            long l = Math.max(0L, skew), r = Math.max(0L, -skew);
            if (pads[0].TtY(com.bitwig.base.geom.IBe.cfM) != l) pads[0].UNj(l); // the pad's width
            if (pads[1].TtY(com.bitwig.base.geom.IBe.cfM) != r) pads[1].UNj(r);
        } catch (Throwable t) {
            error("keeping the display in the window's centre", t);
        }
    }
    /** The header slots that hold a toolbar: they stretch across the header's centred room. */
    private static final Set<dWb> HEADER_SLOTS = Collections.newSetFromMap(new WeakHashMap<>());

    @Hook(id = "centre-middle", target = dYc.class, method = "iK_()V", at = At.REPLACE_CALL,
            callOwner = dve.class, call = "fJR(Lcom/bitwig/base/geom/IBe;)J", occurrence = 1)
    public static long centreMiddle(dve middle, com.bitwig.base.geom.IBe axis) {
        long max = middle.fJR(axis);
        try {
            if (middle.RbC() instanceof dYc row && CENTRED.contains(row)) {
                long w = row.TMF(axis);
                long l = row.Hnt != null ? row.Hnt.TtY(axis) : 0L;
                long r = row.IwV != null ? row.IwV.TtY(axis) : 0L;
                long room = w - 2L * Math.max(l, r);
                if (room >= middle.TtY(axis)) {
                    // the header's toolbar slot takes all the centred room (its menus go left, next to the logo)
                    // (all the room between the logo and the icons, so the menus sit right after the logo)
                    if (middle instanceof dWb slot && HEADER_SLOTS.contains(slot)) {
                        SLOT_SKEW.put(slot, r - l);
                        return Math.max(middle.TtY(axis), w - l - r);
                    }

                    return Math.min(max, room);
                }
            }
        } catch (Throwable t) {
            error("centring", t);
        }
        return max;
    }

    // ---- fitting a narrow window ----
    // A one-line header can't wrap: when its preferred width is more than the window's, parts of the transport
    // display are hidden, least needed first, one per layout pass, and shown again (last hidden first) when the
    // window has room for them. The display's main row (13 children: meters, tempo and signature, position and
    // time, two button groups, key, scale; separators between) is found by walking the header's toolbar.

    private static final Set<dYc> HEADER_ROWS = Collections.newSetFromMap(new WeakHashMap<>());
    private static final Set<dve> LABELS = Collections.newSetFromMap(new WeakHashMap<>());
    /** Children of the display's main row to hide, in order (each with the separator before it). */
    private static final int[] HIDE_ORDER = {12, 10, 8, 6, 0};
    private static final int FIT_SLACK = 8;
    /** Parts shown and hidden again within this time (nanoseconds) are the same layout going round. */
    private static final long SAME_LAYOUT = 500_000_000L;
    private static int fitTraces;

    /** What is hidden for one header row: each step's widgets and the width they gave back. */
    private static final class Fit {
        final java.util.ArrayDeque<java.util.List<dve>> steps = new java.util.ArrayDeque<>();
        final java.util.ArrayDeque<Long> widths = new java.util.ArrayDeque<>();
        dWb main;
        /** The last time parts were shown again: when, the window's width and what the header wanted before it. */
        long shownAt, shownWindow = -1, shownWanted;
        /** Where showing them again didn't fit: not tried again at this width, unless the header wants less. */
        long blockedWindow = -1, blockedWanted;
    }

    /** Every display row built, those of hidden project tabs too. */
    private static final Set<dWb> MAINS = Collections.newSetFromMap(new WeakHashMap<>());

    private static final Map<dYc, Fit> FITS = new WeakHashMap<>();

    @Hook(id = "fit-window", target = dYc.class, method = "iK_()V", at = At.ENTRY)
    public static void fitWindow(@This dYc row) {
        if (HEADER_ROWS.contains(row)) {
            // a layout with new parts at the sides (the header fills in over several passes): the parts the settings hide are hidden now, as a setting's change would, so the
            // centring is measured without them (it was measured with them, and jumped at the first change)
            com.bitwig.base.geom.IBe h = com.bitwig.base.geom.IBe.cfM;
            long sides = (row.Hnt != null ? row.Hnt.fJR(h) : 0L) * 100000L + (row.IwV != null ? row.IwV.fJR(h) : 0L);
            Long before = SET_UP.put(row, sides);
            if (before == null || before != sides) {
                try {
                    applyVisibility();
                    applyDisplay(displayRow(row), true);
                } catch (Throwable t) { error("the first layout's parts", t); }
            }
            markTall(row);
            presetPads(row);
        }
        if (HEADER_ROWS.isEmpty() || !HEADER_ROWS.contains(row)) return;
        try {
            dve top = row;
            while (top.RbC() != null) top = top.RbC();
            long window = top.Sxo();
            long wanted = Math.max(row.fJR(com.bitwig.base.geom.IBe.cfM), row.TtY(com.bitwig.base.geom.IBe.cfM));
            if (fitTraces < 3 || (wanted > window && fitTraces < 6)) {
                fitTraces++;
                once("fit: window " + window + " (" + top.getClass().getName() + "), header wants " + wanted);
            }
            if (window <= 0) return;
            Fit fit = FITS.computeIfAbsent(row, k -> new Fit());
            if (fit.main == null || !attached(fit.main, row)) {
                fit.main = displayRow(row);
                fit.steps.clear();
                fit.widths.clear();
                fit.shownWindow = fit.blockedWindow = -1;
            }
            if (fit.main == null) return;
            if (wanted > window) {
                // parts shown again a moment ago in this same window didn't fit after all: shown and hidden in turns,
                // the layout would never settle, and Bitwig gives up on it and leaves the window empty
                if (fit.shownWindow == window && System.nanoTime() - fit.shownAt < SAME_LAYOUT) {
                    fit.blockedWindow = window;
                    fit.blockedWanted = fit.shownWanted;
                    once("fit: parts shown again didn't fit, left hidden at this width");
                }
                fit.shownWindow = -1;
                // hide as many steps as the overflow needs, in this one pass (widths are preferred widths:
                // a window that opens narrow has nothing laid out yet)
                long freed = 0;
                while (freed < wanted - window) {
                    java.util.List<dve> step = nextStep(row, fit);
                    if (step.isEmpty()) break;
                    long w = width(step, fit.main);
                    for (dve d : step) d.Dah(false);
                    fit.steps.push(step);
                    fit.widths.push(w);
                    freed += w;
                }
                if (freed > 0) once("narrow window: parts of the display hidden");
            } else if (window != fit.blockedWindow || wanted < fit.blockedWanted) {
                // show back what fits, last hidden first
                long room = window - wanted - FIT_SLACK;
                while (!fit.steps.isEmpty() && fit.widths.peek() <= room) {
                    room -= fit.widths.pop();
                    for (dve d : fit.steps.pop()) d.Dah(true);
                    fit.shownAt = System.nanoTime();
                    fit.shownWindow = window;
                    fit.shownWanted = wanted;
                    once("wider window: parts of the display shown again");
                }
            }
            applyDisplay(fit.main, false); // only hides: showing here would undo the fit (an endless layout loop)
            fitSeparators(fit.main);
        } catch (Throwable t) {
            error("fitting the window", t);
        }
    }

    /**
     * A narrow window (aCp.jKQ()) rebuilds Bitwig's toolbar in its two-line form (aCf.cfM(aBW, aCp, true): the Edit
     * group on a second line). In the header it is always built on one line: fitWindow makes it fit.
     */
    @Hook(id = "one-line-toolbar", target = aCf.class, method = "cfM(LaBW;LaCp;Z)LaCf;", at = At.REPLACE_CALL,
            callOwner = aCf.class, call = "MRY(LaBW;LaCp;Z)V", occurrence = 1)
    public static void oneLineToolbar(aCf toolbar, aBW panel, aCp window, boolean twoLines) {
        if (twoLines) once("toolbar kept on one line in a narrow window");
        toolbar.MRY(panel, window, false);
    }

    /**
     * The header's minimum width becomes the window's minimum (Bitwig passes it to the window system: 1616 wide
     * with the whole display), so a window made narrower from outside (half the screen) stays wide and is cut.
     * The header's minimum is given without the parts fitWindow can hide.
     */
    @Hook(id = "header-min-width", target = dYc.class, method = "mL_()Lcom/bitwig/base/geom/tfK;", at = At.WRAP_RETURN)
    public static com.bitwig.base.geom.tfK headerMinWidth(@Return com.bitwig.base.geom.tfK min, @This dYc row) {
        if (min == null || CENTRED.isEmpty() || !CENTRED.contains(row)) return min;
        if (HEADER_ROWS.contains(row)) min = withHeight(min, row);
        else if (PADS.containsKey(row)) min = toolbarRowHeight(min);
        // a centred row's minimum (dYc.MRY(KgP)) keeps room for centring: twice the wider side. In a narrow
        // window the middle may sit off-centre instead (iK_ then gives the sides what is left): the minimum is the
        // three parts side by side.
        try {
            com.bitwig.base.geom.IBe h = com.bitwig.base.geom.IBe.cfM;
            long sum = 0;
            for (dve part : new dve[] {row.Hnt, row.FzB, row.IwV}) if (part != null && part.uev()) sum += part.TtY(h);
            if (sum < min.FzB()) {
                com.bitwig.base.geom.tfK side = min.Hnt();
                side.cfM(h, sum);
                min = side;
                once("centred rows: minimum width without the centring room");
            }
        } catch (Throwable t) {
            error("a centred row's minimum width", t);
        }
        if (HEADER_ROWS.isEmpty() || !HEADER_ROWS.contains(row)) return min;
        try {
            Fit fit = FITS.get(row);
            dWb main = fit != null && fit.main != null && attached(fit.main, row) ? fit.main : displayRow(row);
            if (main == null) return min;
            long hideable = 0;
            java.util.Set<dve> none = java.util.Set.of();
            for (java.util.List<dve> u : units(row, main)) if (hideable(u, none)) hideable += width(u, main);
            if (hideable <= 0) return min;
            com.bitwig.base.geom.tfK less = min.Hnt(); // a copy (width FzB(), height IwV())
            less.cfM(com.bitwig.base.geom.IBe.cfM, Math.max(0L, min.FzB() - hideable));
            once("header minimum width without the parts that can hide (" + hideable + " less)");
            return less;
        } catch (Throwable t) {
            error("the header's minimum width", t);
            return min;
        }
    }

    // ---- the header's height (Settings: Toolbar height) ----
    // The header row's minimum (mL_) and preferred (iH_) heights are HEADER_HEIGHT plus the setting's steps, never
    // less than its toolbar's minimum; the toolbar and its display box fill it. Not nj_: that is its maximum, unbounded.

    /** The header's height at the setting's 0: what it was with Bitwig's menu height (37 + the toolbar's margins). */
    private static final long HEADER_HEIGHT = 41;
    /** Interface units per step of the Toolbar height setting. */
    private static final long HEIGHT_STEP = 2;

    private static com.bitwig.base.geom.tfK withHeight(com.bitwig.base.geom.tfK size, dYc row) {
        if (size == null || size.IwV() >= Long.MAX_VALUE / 4) return size; // unbounded: leave it
        if (row.FzB != null) slimMenus(row.FzB, 0); // before measuring: a menu still 37 high would set the floor
        long floor = toolbarMinHeight(row);
        if (floor <= 0) return size; // no toolbar in this header yet
        com.bitwig.base.geom.tfK out = size.Hnt(); // a copy (width FzB(), height IwV())
        // the height is set here, not taken from the content: the content's own height came from the text menus
        // (Bitwig's 37-unit buttons), and with them slim it would drop. Never lower than the toolbar it holds:
        // lower, the toolbar is cut, and the display box and its outline with it.
        out.MRY(Math.max(floor, HEADER_HEIGHT + SlimToolbarSettings.heightStep() * HEIGHT_STEP));
        return out;
    }

    /**
     * The toolbar row (the three-slot row the display sits in) gets the header's height less the toolbar's margins,
     * so it and the display box fill the header: centred at their own minimum, the box stayed at its smallest.
     * Worked out from the row's own size, not the header's: the header's floor asks the row, so asking the header
     * here would go round in a circle.
     */
    private static com.bitwig.base.geom.tfK toolbarRowHeight(com.bitwig.base.geom.tfK size) {
        if (size == null || size.IwV() >= Long.MAX_VALUE / 4) return size;
        long margins = 2L * MAX_V_MARGIN;
        long natural = size.IwV();
        long header = Math.max(natural + margins, HEADER_HEIGHT + SlimToolbarSettings.heightStep() * HEIGHT_STEP);
        com.bitwig.base.geom.tfK out = size.Hnt(); // a copy (width FzB(), height IwV())
        out.MRY(Math.max(natural, header - margins));
        return out;
    }

    /**
     * The lowest the header may be: its toolbar row's minimum height plus the toolbar's own margins (1 + 1).
     * Every layout of the header passes here, so the toolbar's margins, the display box's sides and the display's
     * separators are set here too: that reaches toolbars and boxes already built.
     */
    private static long toolbarMinHeight(dYc header) {
        long most = 0;
        try {
            com.bitwig.base.geom.IBe v = com.bitwig.base.geom.IBe.cfM.Hnt();
            for (dYc row : new java.util.ArrayList<>(PADS.keySet())) {
                if (row == null || !attached(row, header)) continue;
                trimToolbarMargins(row, header);
                most = Math.max(most, row.TtY(v) + 2L * MAX_V_MARGIN);
            }
            widenDisplayBoxes(header);
            fitSeparators(displayRow(header));
        } catch (Throwable t) {
            error("the toolbar's lowest height", t);
        }
        return most;
    }

    /**
     * The margin widgets between a toolbar row and its header keep at most MAX_V_MARGIN above and below. Bitwig's
     * toolbar margins are 1 above and 5 below, which left the toolbar 2 units high. Not trimmed where they are made
     * (a REPLACE_CALL in aCf.MRY): that call is panel-management-framework's transport-row-padding's too.
     */
    private static final Map<dnF, java.lang.ref.WeakReference<dYc>> FRAMES = new WeakHashMap<>();

    private static void trimToolbarMargins(dYc row, dYc header) {
        for (dve x = row.RbC(); x != null && x != header; x = x.RbC()) {
            if (!(x instanceof dnF m)) continue;
            FRAMES.putIfAbsent(m, new java.lang.ref.WeakReference<>(row));
            if (m.NGa() > MAX_V_MARGIN) m.dEI(MAX_V_MARGIN); // top
            if (m.bnN() > MAX_V_MARGIN) { m.OzW(MAX_V_MARGIN); once("toolbar's bottom margin trimmed"); } // bottom
        }
    }

    /** The display box's room at its left and right (Bitwig: 5, in dnF.cfM(dve, 5, 5, -1, -1)). */
    private static final int BOX_SIDE = 8;

    private static void widenDisplayBoxes(dYc header) {
        for (dnF box : new java.util.ArrayList<>(BOXES.keySet())) {
            if (box == null || !attached(box, header)) continue;
            int side = Islands.on() ? Islands.BOX_SIDE : BOX_SIDE;
            if (box.Wbp() != side) box.iCS(side); // left
            if (box.ESa() != side) { box.ERO(side); once("display box's sides widened"); } // right
        }
    }

    /**
     * The display row's separators follow what they stand between: one is shown only with a part shown before it
     * and after it, and no other separator shown since the last part. Hidden parts (by a setting, by Bitwig or by
     * the narrow-window fit) otherwise left a separator at an end of the box, or two together. Overrides Bitwig's
     * own choice for them.
     */
    private static void fitSeparators(dWb main) {
        if (main == null) return;
        java.util.List<?> kids = new java.util.ArrayList<>(main.jm_());
        boolean partBefore = false, sepSince = false;
        for (int i = 0; i < kids.size(); i++) {
            if (!(kids.get(i) instanceof dve d)) continue;
            if (!(d instanceof dWh sep)) {
                if (d.uev()) { partBefore = true; sepSince = false; }
                continue;
            }
            boolean partAfter = false;
            for (int j = i + 1; j < kids.size() && !partAfter; j++) {
                if (kids.get(j) instanceof dve n && !(n instanceof dWh) && n.uev()) partAfter = true;
            }
            boolean show = partBefore && partAfter && !sepSince;
            if (show) sepSince = true;
            if (sep.uev() != show) {
                sep.Dah(show);
                main.jbi();
                if (!show) once("a separator at an end of the display hidden");
            }
        }
    }

    /**
     * The window body (doq) lays its header out at the header's own height, dve.NVA(), not at its preferred height:
     * that stayed at the content's height (the setting's 0), so taller settings did nothing. A header holding one of
     * our header rows gets the height the setting asks for, never less than its own.
     */
    @Hook(id = "header-layout-height", target = doq.class, method = "iK_()V", at = At.REPLACE_CALL,
            callOwner = dve.class, call = "NVA()J", occurrence = 1)
    public static long headerLayoutHeight(dve header) {
        long own = header.NVA();
        if (HEADER_ROWS.isEmpty()) return own;
        try {
            for (dYc row : new java.util.ArrayList<>(HEADER_ROWS)) {
                if (row == null || !attached(row, header)) continue;
                long floor = toolbarMinHeight(row);
                if (floor <= 0) return own;
                long want = Math.max(floor, HEADER_HEIGHT + SlimToolbarSettings.heightStep() * HEIGHT_STEP);
                if (want != own) once("header laid out at the setting's height");
                return want;
            }
        } catch (Throwable t) {
            error("the header's layout height", t);
        }
        return own;
    }

    /**
     * The widgets between a header and its toolbar row (its slot, the toolbar and their holders), and the row.
     * A row lays a child out at the room it has, never above the child's maximum height (dve.iHb, in dJY.cfM), and their
     * maximum came from their slim content: the header grew and the toolbar stayed. Theirs is raised to the
     * header's height, so they take the room.
     */
    private static final Set<dve> TALL = Collections.newSetFromMap(new WeakHashMap<>());

    /** Transport buttons hidden by the "button after automation write" setting. */
    private static final Set<dve> HIDDEN_EXTRA = Collections.newSetFromMap(new WeakHashMap<>());
    /** Lines of the menu (Clip) and its pinned edit buttons already given {@link #PINNED_GAP}. */
    private static final Set<dve> SPACED_LINES = Collections.newSetFromMap(new WeakHashMap<>());
    /** Room between the menu (Clip) and its pinned edit buttons: Bitwig's own left them 7 pixels apart. */
    private static final int PINNED_GAP = 12;
    /** Transport buttons already given the slim width. */
    private static final Set<dve> EVEN_BUTTONS = Collections.newSetFromMap(new WeakHashMap<>());

    /**
     * The transport's icon buttons all get the width of play, stop and record (aCf.BNq(), slim): the automation
     * write button and the one after it (aok) came 35 wide, their icons further apart than the others.
     * Groups (dWY, dXD) are left as they are: their buttons inside are set one by one.
     */
    private static void evenTransport() {
        com.bitwig.base.geom.IBe h = com.bitwig.base.geom.IBe.cfM;
        for (dWb row : new java.util.ArrayList<>(TRANSPORT_ROWS)) {
            if (row == null) continue;
            java.util.List<?> kids = row.jm_();
            if (kids == null) continue;
            for (Object k : kids) {
                if (!(k instanceof dve d)) continue;
                if (d instanceof bitwig.obf.dWY group) {
                    java.util.List<?> in = group.jm_();
                    if (in != null) for (Object i : in) if (i instanceof dve x) evenButton(x, h);
                } else if (d instanceof bitwig.obf.dAd || d instanceof bitwig.obf.aok) {
                    evenButton(d, h);
                }
                if (d instanceof bitwig.obf.aok holder) { // Fill: a holder sized by its button (dzO, a dAd)
                    dve inner = holder.Lcd();
                    if (inner != null) evenButton(inner, h);
                }
                if (d instanceof bitwig.obf.aok) { // the button after automation write: a setting may leave it out
                    // only what the setting hid is shown again: Bitwig keeps another of these hidden on its own
                    boolean show = SlimToolbarSettings.showTransportExtra();
                    if (!show && d.uev()) { HIDDEN_EXTRA.add(d); d.Dah(false); once("the button after automation write left out"); }
                    else if (show && HIDDEN_EXTRA.remove(d)) d.Dah(true);
                }
            }
        }
    }

    private static void evenButton(dve d, com.bitwig.base.geom.IBe h) {
        if (EVEN_BUTTONS.contains(d)) return;
        if (!(d instanceof bitwig.obf.dAd) && !(d instanceof bitwig.obf.dAa) && !(d instanceof bitwig.obf.aok)) return;
        if (d.fJR(h) <= BUTTON_WIDTH + 3) return; // already as wide as play (not noted: it may be measured before its icon)
        EVEN_BUTTONS.add(d);
        // its sizes are cached (dve.PNt keeps iH_ in Nnn): emptied (Liq) after this event, then laid out again
        bitwig.obf.dpN.TVZ().runAtEndOfCurrentEvent(() -> {
            try {
                // the whole transport row: its groups (dWY) keep their own cached width too
                dve top = d;
                for (dve x = d; x != null; x = x.RbC()) if (x instanceof dWb r && TRANSPORT_ROWS.contains(r)) top = x;
                top.Liq();
                for (dve x = d; x != null; x = x.RbC()) x.jbi();
            } catch (Throwable t) { error("resizing a transport button", t); }
        });
        once("transport buttons evenly spaced");
    }

    /** Play's width: the slim button and its padding. */
    private static final long EVEN_WIDTH = BUTTON_WIDTH + 3;

    private static com.bitwig.base.geom.tfK evenWidth(com.bitwig.base.geom.tfK pref, dve d) {
        if (pref == null || EVEN_BUTTONS.isEmpty() || !EVEN_BUTTONS.contains(d)) return pref;
        com.bitwig.base.geom.IBe h = com.bitwig.base.geom.IBe.cfM;
        if (pref.FzB() <= EVEN_WIDTH) return pref;
        com.bitwig.base.geom.tfK out = pref.Hnt(); // a copy (width FzB(), height IwV())
        out.cfM(h, EVEN_WIDTH);
        return out;
    }

    /**
     * Its minimum width (icon and style padding): the button's width spec (aCf.BNq(), JY2) is the larger of the slim
     * width and this minimum, so this is what made the automation button 35 wide.
     */
    @Hook(id = "even-button-min-width", target = bitwig.obf.dAd.class, method = "mL_()Lcom/bitwig/base/geom/tfK;", at = At.WRAP_RETURN)
    public static com.bitwig.base.geom.tfK evenButtonMinWidth(@Return com.bitwig.base.geom.tfK min, @This bitwig.obf.dAd d) {
        try { return evenWidth(min, d); } catch (Throwable t) { error("a transport button's width", t); return min; }
    }

    /** A transport icon button's preferred width (its icon and its style's padding): play's. */
    @Hook(id = "even-button-width", target = bitwig.obf.dAd.class, method = "iH_()Lcom/bitwig/base/geom/tfK;", at = At.WRAP_RETURN)
    public static com.bitwig.base.geom.tfK evenButtonWidth(@Return com.bitwig.base.geom.tfK pref, @This bitwig.obf.dAd d) {
        try { return evenWidth(pref, d); } catch (Throwable t) { error("a transport button's width", t); return pref; }
    }


    private static void markTall(dYc header) {
        try { // the pinned edit buttons: never squeezed below their width, and some room after the menu before them
            com.bitwig.base.geom.IBe hz = com.bitwig.base.geom.IBe.cfM;
            java.util.List<dve> quick;
            synchronized (QUICK) { quick = new java.util.ArrayList<>(QUICK.keySet()); }
            for (dve q : quick) {
                if (q == null || !attached(q, header)) continue;
                long pref = q.fJR(hz);
                if (q.TtY(hz) < pref) { q.a_(new JY2(pref)); q.Liq(); once("pinned edit buttons kept at their width"); }
                dve strip = q.RbC(); // button < (a holder <) the strip: up to the first strip, however deep
                for (int depth = 0; strip != null && !(strip instanceof dWo) && depth < 4; depth++) strip = strip.RbC();
                if (strip instanceof dWo && strip.RbC() instanceof dWb line && SPACED_LINES.add(line)) {
                    line.TMF(PINNED_GAP);
                    line.Liq();
                    once("room between the menu and its pinned edit buttons");
                }
            }
        } catch (Throwable t) { error("spacing the pinned edit buttons", t); }
        try { evenTransport(); } catch (Throwable t) { error("spacing the transport buttons", t); }
        // the header and its wrappers, up to the window body (doq) that lays them out
        for (dve x = header; x != null && !(x instanceof doq); x = x.RbC()) TALL.add(x);
        for (dYc row : new java.util.ArrayList<>(PADS.keySet())) {
            if (row == null || !attached(row, header)) continue;
            for (dve x = row; x != null && x != header; x = x.RbC()) TALL.add(x);
        }
        dnF[] boxes;
        synchronized (DISPLAY_BOXES) { boxes = DISPLAY_BOXES.toArray(new dnF[0]); }
        for (dnF b : boxes) {
            if (b == null || !attached(b, header)) continue;
            for (dve x = b; x != null && x != header; x = x.RbC()) TALL.add(x);
        }
    }

    @Hook(id = "toolbar-max-height", target = bitwig.obf.dJY.class,
            method = "cfM(Ldve;JJLcom/bitwig/base/geom/IBe;F)V", at = At.REPLACE_CALL,
            callOwner = dve.class, call = "iHb(Lcom/bitwig/base/geom/IBe;)J", occurrence = 1)
    public static long toolbarMaxHeight(dve d, com.bitwig.base.geom.IBe axis) {
        long max = d.iHb(axis);
        if (TALL.isEmpty() || axis != com.bitwig.base.geom.IBe.MRY || !TALL.contains(d)) return max;
        long want = HEADER_HEIGHT + SlimToolbarSettings.heightStep() * HEIGHT_STEP;
        if (max >= want) return max;
        once("toolbar's maximum height raised");
        return want;
    }

    @Hook(id = "header-pref-height", target = dYc.class, method = "iH_()Lcom/bitwig/base/geom/tfK;", at = At.WRAP_RETURN)
    public static com.bitwig.base.geom.tfK headerPrefHeight(@Return com.bitwig.base.geom.tfK pref, @This dYc row) {
        if (pref == null || HEADER_ROWS.isEmpty()) return pref;
        try {
            if (PADS.containsKey(row)) return toolbarRowHeight(pref);
            if (!HEADER_ROWS.contains(row)) return pref;
            return withHeight(pref, row);
        } catch (Throwable t) {
            error("the header's height", t);
            return pref;
        }
    }

    private static boolean attached(dve d, dve ancestor) {
        for (dve x = d; x != null; x = x.RbC()) if (x == ancestor) return true;
        return false;
    }

    private static final Set<dWb> TRANSPORT_ROWS = Collections.newSetFromMap(new WeakHashMap<>());
    private static final Set<dve> RIGHT_GROUPS = Collections.newSetFromMap(new WeakHashMap<>());
    private static final Set<dWb> POSITION_ROWS = Collections.newSetFromMap(new WeakHashMap<>());
    /** Transport buttons always kept: play, stop, record. */
    private static final int TRANSPORT_KEPT = 3;

    /**
     * What can be hidden, in order: the labels; the display's scale, key, punch group, automation group and meters (their
     * separators follow them, see fitSeparators); the time beside the position; the Edit group; the transport buttons after record.
     */
    private static java.util.List<java.util.List<dve>> units(dve header, dWb main) {
        java.util.List<java.util.List<dve>> units = new java.util.ArrayList<>();
        java.util.List<dve> labels = new java.util.ArrayList<>();
        for (dve l : LABELS) if (attached(l, main)) labels.add(l);
        units.add(labels);
        java.util.List<?> kids = Islands.parts(main);
        for (int i : HIDE_ORDER) {
            java.util.List<dve> u = new java.util.ArrayList<>();
            if (i < kids.size() && kids.get(i) instanceof dve part) u.add(part);
            units.add(u);
        }
        java.util.List<dve> time = new java.util.ArrayList<>();
        for (dWb r : POSITION_ROWS) {
            if (attached(r, main) && r.Wby() >= 4 && r.n_(3) instanceof dve t) time.add(t); // the time: the row's 4th child
        }
        units.add(time);
        java.util.List<dve> edit = new java.util.ArrayList<>();
        for (dve g : RIGHT_GROUPS) if (attached(g, header)) edit.add(g);
        units.add(edit);
        java.util.List<dve> extra = new java.util.ArrayList<>();
        units.add(shownIn(WINDOW_BUTTONS, header));
        for (dWb r : TRANSPORT_ROWS) {
            if (!attached(r, header)) continue;
            for (int i = TRANSPORT_KEPT; i < r.Wby(); i++) if (r.n_(i) instanceof dve b) extra.add(b);
        }
        units.add(extra);
        return units;
    }

    /** A unit that can still be hidden: none of it hidden by the fit, and some of it shown. */
    private static boolean hideable(java.util.List<dve> unit, java.util.Set<dve> hidden) {
        boolean any = false;
        for (dve d : unit) {
            if (hidden.contains(d)) return false;
            if (d.uev()) any = true;
        }
        return any;
    }

    /**
     * The width a unit gives back when hidden. A part of the display's row takes one separator with it, whichever is
     * shown now: counted only when its own was shown, a part looked narrower than it is, by the 14 of Islands'
     * separators and a gap, and was shown again where it didn't fit.
     */
    private static long width(java.util.List<dve> unit, dWb main) {
        long w = 0, separator = 0;
        for (Object k : main.jm_()) if (k instanceof dWh s) separator = Math.max(separator, s.iAj());
        for (dve d : unit) {
            if (!d.uev()) continue;
            w += d.fJR(com.bitwig.base.geom.IBe.cfM) + 7;
            if (d.RbC() == main) w += separator + 7;
        }
        return w;
    }

    /** The next widgets to hide, in the order of units(). */
    private static java.util.List<dve> nextStep(dve header, Fit fit) {
        java.util.Set<dve> hidden = new java.util.HashSet<>();
        for (java.util.List<dve> s : fit.steps) hidden.addAll(s);
        for (java.util.List<dve> u : units(header, fit.main)) {
            if (!hideable(u, hidden)) continue;
            java.util.List<dve> step = new java.util.ArrayList<>();
            for (dve d : u) if (d.uev()) step.add(d);
            return step;
        }
        return java.util.List.of();
    }

    /** The display's main row under a header: a visible row of at least 11 children with separators among them. */
    private static dWb displayRow(dve under) {
        if (!under.uev()) return null;
        if (under instanceof dWb r && r.Wby() >= 11) {
            int seps = 0;
            for (Object o : r.jm_()) if (o instanceof dWh) seps++;
            if (seps >= 4) return r;
        }
        if (under instanceof bitwig.obf.dvW c) {
            for (Object o : c.jm_()) {
                if (o instanceof dve d) {
                    dWb found = displayRow(d);
                    if (found != null) return found;
                }
            }
        }
        return null;
    }

    // ---- labels in the display ----
    // In aCf's display method the 3rd and 4th dWb.HL adds put the tempo and the time signature into their row, the
    // 19th puts the key field into the display's row. A small label in the theme's text colour, dimmed, goes before
    // each: BPM, SIG, KEY.

    private static final float LABEL_ALPHA = 0.45f;

    private static dve label(dve near, String text) {
        bitwig.obf.dut l = bitwig.obf.dut.eLY(text);
        l.LaE("Bold Smaller");
        try {
            iok c = near.PEn().MYI().cfM(near); // the theme's text colour
            l.cfM(c.cfM(LABEL_ALPHA));
        } catch (Throwable t) {
            error("colouring a label", t);
        }
        l.E3(0.5f);
        LABELS.add(l);
        return l;
    }

    @Hook(id = "label-bpm", target = aCf.class, method = DISPLAY_EARLY, at = At.REPLACE_CALL,
            callOwner = dWb.class, call = "HL(Ldve;)V", occurrence = 3)
    public static void labelBpm(dWb row, dve tempo) {
        try { row.HL(label(row, "BPM")); once("display labels added"); } catch (Throwable t) { error("BPM label", t); }
        row.HL(tempo);
    }

    /** The time signature's cell: {metronome, signature}. It becomes "SIG 4/4" with the metronome after it. */
    @Hook(id = "sig-row", target = aCf.class, method = DISPLAY_EARLY, at = At.REPLACE_CALL,
            callOwner = dWb.class, call = "cfM(I[Ldve;)LdWb;", occurrence = 3)
    public static dWb sigRow(int spacing, dve[] widgets) {
        try {
            if (widgets != null && widgets.length == 2) {
                dWb r = dWb.IwV(4);
                r.E3(0.5f);
                r.HL(label(widgets[1], "SIG"));
                widgets[1].E3(0.5f);
                r.HL(widgets[1]);
                widgets[0].E3(0.5f);
                r.HL(widgets[0]);
                once("SIG next to the signature, metronome after it");
                return r;
            }
        } catch (Throwable t) {
            error("the signature cell", t);
        }
        return dWb.cfM(spacing, widgets);
    }

    @Hook(id = "label-key", target = aCf.class, method = DISPLAY_EARLY, at = At.REPLACE_CALL,
            callOwner = dWb.class, call = "HL(Ldve;)V", occurrence = 19)
    public static void labelKey(dWb row, dve key) {
        try {
            dWb pair = dWb.IwV(4);
            pair.E3(0.5f);
            pair.HL(label(row, "KEY"));
            key.E3(0.5f);
            pair.HL(key);
            row.HL(pair);
            return;
        } catch (Throwable t) {
            error("KEY label", t);
        }
        row.HL(key);
    }

    /** Position and time (the 4th and 5th display font lookups): the theme's smaller transport font. */
    @Hook(id = "position-font", target = aCf.class, method = DISPLAY_EARLY, at = At.REPLACE_CALL,
            callOwner = bitwig.obf.egs.class, call = "ODA()Legp;", occurrence = 4)
    public static bitwig.obf.egp positionFont(bitwig.obf.egs fonts) { return smallFont(fonts); }

    @Hook(id = "time-font", target = aCf.class, method = DISPLAY_EARLY, at = At.REPLACE_CALL,
            callOwner = bitwig.obf.egs.class, call = "ODA()Legp;", occurrence = 5)
    public static bitwig.obf.egp timeFont(bitwig.obf.egs fonts) {
        try {
            if (slimTimeFont == null) {
                bitwig.obf.egp base = smallFont(fonts);
                bitwig.obf.egp f = (bitwig.obf.egp) base.clone();
                f.MRY(bitwig.obf.efu.cfM("Slim Transport Time", bitwig.obf.efs.FzB, TIME_FONT_SIZE));
                f.IwV(TIME_FONT_HEIGHT);
                slimTimeFont = f;
            }
            once("time in a " + TIME_FONT_SIZE + " pt transport font");
            return slimTimeFont;
        } catch (Throwable t) {
            error("the time font", t);
        }
        return smallFont(fonts);
    }

    /** The time, under the position in the hierarchy: a point smaller. */
    private static final float TIME_FONT_SIZE = 11f;
    private static final int TIME_FONT_HEIGHT = 13;
    private static bitwig.obf.egp slimTimeFont;

    /** Position and time: Bitwig's transport face (bold), smaller than its "Transport Small" (15 pt, 17 high). */
    private static final float POSITION_FONT_SIZE = 12f;
    private static final int POSITION_FONT_HEIGHT = 14;
    private static bitwig.obf.egp slimFont;

    private static bitwig.obf.egp smallFont(bitwig.obf.egs fonts) {
        try {
            if (slimFont == null) {
                bitwig.obf.egp base = fonts.cfM("Small Transport");
                if (base == null) return fonts.ODA();
                bitwig.obf.egp f = (bitwig.obf.egp) base.clone();
                f.MRY(bitwig.obf.efu.cfM("Slim Transport", bitwig.obf.efs.FzB, POSITION_FONT_SIZE));
                f.IwV(POSITION_FONT_HEIGHT);
                slimFont = f;
            }
            once("position and time in a " + POSITION_FONT_SIZE + " pt transport font");
            return slimFont;
        } catch (Throwable t) {
            error("the small transport font", t);
        }
        return fonts.ODA();
    }

    /**
     * The position field's largest value (bft.HL, 1st in the display method; Bitwig: 39992 bars) also sizes the field:
     * the room for "39992.4.4.99" shows as a gap before "1.1.1.00". 9999 bars keeps one digit less.
     */
    private static final double POSITION_MAX_BARS = 9999.0;

    @Hook(id = "position-max", target = aCf.class, method = DISPLAY_EARLY, at = At.REPLACE_CALL,
            callOwner = bitwig.obf.bft.class, call = "HL(D)V", occurrence = 1)
    public static void positionMax(bitwig.obf.bft field, double max) {
        field.HL(Math.min(max, POSITION_MAX_BARS));
        once("position field sized for " + (int) POSITION_MAX_BARS + " bars");
    }

    /** The free space between position and time (the display's 2nd spacer) is left out: they sit together. */
    @Hook(id = "position-time-together", target = aCf.class, method = DISPLAY_EARLY, at = At.REPLACE_CALL,
            callOwner = dWb.class, call = "JJY()LdXA;", occurrence = 2)
    public static bitwig.obf.dXA positionTimeTogether(dWb row) {
        bitwig.obf.dXA space = row.JJY();
        try { space.Dah(false); } catch (Throwable t) { error("joining position and time", t); }
        return space;
    }

    /** ...and their cell keeps its own width, not Bitwig's fixed one (the display's 2nd dWb.a_). */
    @Hook(id = "position-time-width", target = aCf.class, method = DISPLAY_EARLY, at = At.REPLACE_CALL,
            callOwner = dWb.class, call = "a_(Lsvm;)V", occurrence = 2)
    public static void positionTimeWidth(dWb row, svm width) {
    }

    /** The display's separators (the 1st to 5th; the 6th is left out with the recorder), lighter. */
    private static final float SEPARATOR_LIGHTEN = 0.06f;
    /** The separators' painted length, centred in their row (Bitwig: the row's full height). */
    private static final double SEPARATOR_LENGTH = 14;
    private static final Set<dWh> SEPARATORS = Collections.newSetFromMap(new WeakHashMap<>());

    private static dWh separator(long width, iok colour) {
        try {
            dWh s = dWh.cfM(width, colour.cfM(iok.MRY, SEPARATOR_LIGHTEN));
            SEPARATORS.add(s);
            return s;
        } catch (Throwable t) {
            error("lightening a separator", t);
            return dWh.cfM(width, colour);
        }
    }

    @Hook(id = "separator-1", target = aCf.class, method = DISPLAY_EARLY, at = At.REPLACE_CALL,
            callOwner = dWh.class, call = "cfM(JLiok;)LdWh;", occurrence = 1)
    public static dWh separator1(long width, iok colour) { return separator(width, colour); }

    @Hook(id = "separator-2", target = aCf.class, method = DISPLAY_EARLY, at = At.REPLACE_CALL,
            callOwner = dWh.class, call = "cfM(JLiok;)LdWh;", occurrence = 2)
    public static dWh separator2(long width, iok colour) { return separator(width, colour); }

    @Hook(id = "separator-3", target = aCf.class, method = DISPLAY_EARLY, at = At.REPLACE_CALL,
            callOwner = dWh.class, call = "cfM(JLiok;)LdWh;", occurrence = 3)
    public static dWh separator3(long width, iok colour) { return separator(width, colour); }

    @Hook(id = "separator-4", target = aCf.class, method = DISPLAY_EARLY, at = At.REPLACE_CALL,
            callOwner = dWh.class, call = "cfM(JLiok;)LdWh;", occurrence = 4)
    public static dWh separator4(long width, iok colour) { return separator(width, colour); }

    @Hook(id = "separator-5", target = aCf.class, method = DISPLAY_EARLY, at = At.REPLACE_CALL,
            callOwner = dWh.class, call = "cfM(JLiok;)LdWh;", occurrence = 5)
    public static dWh separator5(long width, iok colour) { return separator(width, colour); }

    /** The separator being painted (dWh.cfM(SYo) fills its whole clip), when it is one of ours. */
    private static dWh paintingSeparator;

    @Hook(id = "separator-paint", target = dWh.class, method = "cfM(Lcom/bitwig/graphics/SYo;)V", at = At.ENTRY)
    public static void separatorPaint(@This dWh separator) {
        paintingSeparator = SEPARATORS.contains(separator) ? separator : null;
    }

    /** ...so ours fill a centred stretch of SEPARATOR_LENGTH instead. */
    @Hook(id = "separator-length", target = dWh.class, method = "cfM(Lcom/bitwig/graphics/SYo;)V", at = At.REPLACE_CALL,
            callOwner = com.bitwig.graphics.SYo.class, call = "cfM(Lcom/bitwig/base/geom/OMB;)V", occurrence = 1)
    public static void separatorLength(com.bitwig.graphics.SYo g, com.bitwig.base.geom.OMB clip) {
        dWh s = paintingSeparator;
        if (s != null) {
            if (Islands.on()) return; // the gap between two capsules
            try {
                double h = s.yiX(), len = Math.min(h, SEPARATOR_LENGTH);
                g.MRY(0.0, Math.floor((h - len) / 2), (double) s.Sxo(), len);
                once("separators shortened to " + (int) SEPARATOR_LENGTH);
                return;
            } catch (Throwable t) {
                error("shortening a separator", t);
            }
        }
        g.cfM(clip);
    }

    private static final String DISPLAY_EARLY =
            "cfM(LaCp;Lcom/bitwig/flt/document/core/iface/pHd;Lcom/bitwig/ramona/core/lBQ;)Ldve;";

    // ---- phase 2: the transport display on one line ----
    // In aCf.cfM(aCp, pHd, lBQ) the display's cells are columns made with dWb.UNj(spacing): 1st the meters,
    // 2nd tempo over time signature, 3rd position over time, 4th the punch-in / punch-out buttons. The 2nd to 4th
    // become rows, so each cell is one line high.

    private static final String DISPLAY = "cfM(LaCp;Lcom/bitwig/flt/document/core/iface/pHd;Lcom/bitwig/ramona/core/lBQ;)Ldve;";

    @Hook(id = "tempo-row", target = aCf.class, method = DISPLAY, at = At.REPLACE_CALL,
            callOwner = dWb.class, call = "UNj(I)LdWb;", occurrence = 2)
    public static dWb tempoRow(int spacing) {
        return row(spacing, "tempo and time signature on one line");
    }

    @Hook(id = "position-row", target = aCf.class, method = DISPLAY, at = At.REPLACE_CALL,
            callOwner = dWb.class, call = "UNj(I)LdWb;", occurrence = 3)
    public static dWb positionRow(int spacing) {
        dWb r = row(spacing, "position and time on one line");
        POSITION_ROWS.add(r);
        return r;
    }

    @Hook(id = "punch-row", target = aCf.class, method = DISPLAY, at = At.REPLACE_CALL,
            callOwner = dWb.class, call = "UNj(I)LdWb;", occurrence = 4)
    public static dWb punchRow(int spacing) {
        return row(spacing, "punch buttons on one line");
    }

    /** The position over the time: built in its own method, aCf.cfM(pHd, QSF, dOu), as its one column. */
    @Hook(id = "play-position-row", target = aCf.class,
            method = "cfM(Lcom/bitwig/flt/document/core/iface/pHd;LQSF;LdOu;)Ldve;", at = At.REPLACE_CALL,
            callOwner = dWb.class, call = "UNj(I)LdWb;", occurrence = 1)
    public static dWb playPositionRow(int spacing) {
        // the one the display shows: its time is the one the "time beside the position" setting hides
        dWb r = row(spacing, "play position and time on one line");
        POSITION_ROWS.add(r);
        return r;
    }

    /** The meters: the DSP and the in / out meters, one over the other. */
    @Hook(id = "meters-row", target = aCf.class, method = DISPLAY, at = At.REPLACE_CALL,
            callOwner = dWb.class, call = "UNj(I)LdWb;", occurrence = 1)
    public static dWb metersRow(int spacing) {
        return row(spacing, "meters on one line");
    }

    /** The automation override and follow buttons, one over the other (dWb.MRY(spacing, widgets) = a column). */
    @Hook(id = "automation-row", target = aCf.class, method = DISPLAY, at = At.REPLACE_CALL,
            callOwner = dWb.class, call = "MRY(I[Ldve;)LdWb;", occurrence = 2)
    public static dWb automationRow(int spacing, dve[] widgets) {
        try {
            dWb row = dWb.cfM(Math.max(spacing, 2), widgets);
            row.E3(0.5f);
            once("automation buttons on one line");
            return row;
        } catch (Throwable t) {
            error("automation buttons on one line", t);
            return dWb.MRY(spacing, widgets);
        }
    }

    // ---- the key field on one line ----
    // aql paints itself, in a box of 60 x 35 units (iH_): the key name at the top, the scale's twelve dots below
    // (from x = 4 units, at 85 % / 70 % of the height), the menu arrow at the right, half way down. The box
    // becomes one line, wider, the name a little lower, and the dots go between the name and the arrow.

    /** The key field's size, in interface units (Bitwig: 60 x 35). */
    private static final long KEY_W = 113, KEY_H = 18;
    /**
     * From the dots' start to the field's right edge: the dots (48 units) and a little room. No menu arrow: the
     * room is as wide as the box's own on the left (4 pixels inside its outline).
     */
    private static final long DOTS_FROM_RIGHT = 53;

    private static final Set<aql> KEYS = Collections.newSetFromMap(new WeakHashMap<>());
    /** Islands: each key field's width for the names it shows, in interface units. */
    private static final Map<aql, Long> KEY_WIDTHS = new WeakHashMap<>();
    /** Islands: the room between the scale's name and its dots. */
    private static final long KEY_GAP = 11;

    /** Islands: the key field is as wide as its names and dots (measured as the names are drawn). */
    private static void fitKey(aql field, double nameEnd) {
        double unit = field.eLY(100L) / 100.0;
        long want = (long) Math.ceil(nameEnd / unit) + KEY_GAP + DOTS_FROM_RIGHT;
        if (Long.valueOf(want).equals(KEY_WIDTHS.put(field, want))) return;
        bitwig.obf.dpN.TVZ().runAtEndOfCurrentEvent(() -> {
            try { relayout(field); } catch (Throwable t) { error("the key's width", t); }
        });
    }

    /** The key field's menu arrow is left out: the field still opens its menu on a click. */
    @Hook(id = "key-no-arrow", target = aql.class, method = "cfM(Lcom/bitwig/graphics/SYo;)V", at = At.REPLACE_CALL,
            callOwner = aql.class, call = "cfM(Lcom/bitwig/graphics/SYo;Liok;)V", occurrence = 1)
    public static void keyNoArrow(aql field, com.bitwig.graphics.SYo g, iok colour) {
        once("key field without its menu arrow");
    }

    @Hook(id = "key-size", target = aql.class, method = "iH_()Lcom/bitwig/base/geom/tfK;", at = At.REPLACE_CALL,
            callOwner = aql.class, call = "IwV(JJ)Lcom/bitwig/base/geom/tfK;", occurrence = 1)
    public static com.bitwig.base.geom.tfK keySize(aql field, long w, long h) {
        once("key field on one line");
        KEYS.add(field);
        return field.IwV(Islands.on() ? KEY_WIDTHS.getOrDefault(field, KEY_W) : KEY_W, KEY_H);
    }

    /** The key name's baseline (Bitwig: 14 units from the top). */
    @Hook(id = "key-text-baseline", target = aql.class, method = "cfM(Lcom/bitwig/graphics/SYo;)V",
            at = At.REPLACE_CALL, callOwner = aql.class, call = "eLY(J)J", occurrence = 1)
    public static long keyTextBaseline(aql field, long units) {
        return field.eLY(units); // Bitwig's own baseline (14): the scale name keeps it, see keyTextWhole
    }

    /**
     * The key and the scale names are drawn at whole pixels. Bitwig puts the scale right after the key, at the key's
     * text width + 3: a fraction of a pixel, which changes with the key. At a fraction the glyphs were placed one by
     * one and some landed a pixel lower ("ayor" below the "M" of "Major"), and they moved as the key changed.
     */
    @Hook(id = "key-text-whole", target = aql.class, method = "cfM(Lcom/bitwig/graphics/SYo;)V", at = At.REPLACE_CALL,
            callOwner = com.bitwig.graphics.SYo.class, call = "cfM(DDLjava/lang/String;Liok;)V", occurrence = 1)
    public static void keyTextWhole(com.bitwig.graphics.SYo g, double x, double y, String text, iok colour) {
        // The two names need different baselines to stay put when the mouse repaints part of the field: the scale
        // name Bitwig's (14 units, not rounded), the key name one unit lower (15), rounded.
        double down = 1.0;
        aql field = paintingKey;
        if (field != null) try { down = field.eLY(15L) - field.eLY(14L); } catch (Throwable t) { down = 1.0; }
        g.cfM(Math.rint(x), Math.rint(y + down), text, colour);
    }

    @Hook(id = "scale-text-whole", target = aql.class, method = "cfM(Lcom/bitwig/graphics/SYo;)V", at = At.REPLACE_CALL,
            callOwner = com.bitwig.graphics.SYo.class, call = "cfM(DDLjava/lang/String;Liok;)V", occurrence = 2)
    public static void scaleTextWhole(com.bitwig.graphics.SYo g, double x, double y, String text, iok colour) {
        // Bitwig places the scale name after the measured key name, and that measure changed under the mouse (the
        // name moved). It is set against the dots instead: a place that does not depend on the key name.
        aql field = paintingKey;
        if (field != null && text != null) {
            try {
                double end = field.Sxo() - field.eLY(DOTS_FROM_RIGHT) - field.eLY(4L);
                double right = end - g.cfM(text).Hnt();
                if (false && right > x) x = right; // off: Bitwig's own place, after the key name

            } catch (Throwable t) { error("placing the scale name", t); }
        }
        // y as Bitwig gives it: rounded, a partial repaint (under the mouse) put part of the name a pixel higher
        if (Islands.on() && field != null) {
            try {
                fitKey(field, x + g.cfM(text).IwV());
                colour = colour.cfM(0.66f);
            } catch (Throwable t) { error("fitting the key", t); }
        }
        g.cfM(x, y, text, colour); // not rounded: rounded, a repaint under the mouse moved it
    }

    /** The key field being painted (noted by keyTextRoom, read by scaleTextWhole in the same paint). */
    private static aql paintingKey;

    /** The room the name may use before it is shortened ("Maj" for "Major"): up to the dots. */
    @Hook(id = "key-text-room", target = aql.class, method = "cfM(Lcom/bitwig/graphics/SYo;)V",
            at = At.REPLACE_CALL, callOwner = aql.class, call = "Sxo()J", occurrence = 1)
    public static long keyTextRoom(aql field) {
        paintingKey = field;
        if (Islands.on()) return field.eLY(400L); // the field grows with the name: never shortened
        return field.Sxo() - field.eLY(DOTS_FROM_RIGHT + 3L);
    }

    /** Where the dots start: right of the name, before the arrow. */
    @Hook(id = "key-dots-x", target = aql.class, method = "cfM(Lcom/bitwig/graphics/SYo;ILlWI;)V",
            at = At.REPLACE_CALL, callOwner = aql.class, call = "eLY(J)J", occurrence = 1)
    public static long keyDotsX(aql field, long units) {
        return field.Sxo() - field.eLY(DOTS_FROM_RIGHT);
    }

    /** The field's height, as the dots method reads it (it places white keys at 85 %, black keys at 70 %). */
    private static long dotsHeight;

    @Hook(id = "key-dots-y", target = aql.class, method = "cfM(Lcom/bitwig/graphics/SYo;ILlWI;)V",
            at = At.REPLACE_CALL, callOwner = aql.class, call = "yiX()J", occurrence = 1)
    public static long keyDotsY(aql field) {
        dotsHeight = field.yiX();
        return dotsHeight;
    }

    /** How far the two rows of dots sit from the middle, as a share of the field's height. */
    private static final double DOTS_SPREAD = 0.17;

    /** Each dot: white keys a little below the middle, black keys a little above, like a keyboard. */
    @Hook(id = "key-dot", target = aql.class, method = "cfM(Lcom/bitwig/graphics/SYo;ILlWI;)V",
            at = At.REPLACE_CALL, callOwner = com.bitwig.graphics.SYo.class, call = "MRY(DDD)V", occurrence = 1)
    public static void keyDot(com.bitwig.graphics.SYo g, double x, double y, double r) {
        double h = dotsHeight;
        if (h > 0) {
            boolean black = y < h * 0.775; // 0.70 h for black keys, 0.85 h for white
            y = h * (0.5 + (black ? -DOTS_SPREAD : DOTS_SPREAD));
        }
        g.MRY(x, y, r);
    }

    // Islands: the root's dot in the play colour. Bitwig strokes it in the text's colour and fills it with half of that.

    @Hook(id = "key-root-line", target = aql.class, method = "cfM(Lcom/bitwig/graphics/SYo;ILlWI;)V",
            at = At.REPLACE_CALL, callOwner = com.bitwig.graphics.SYo.class, call = "Grk()V", occurrence = 1)
    public static void keyRootLine(com.bitwig.graphics.SYo g) {
        if (!Islands.on()) g.Grk();
    }

    @Hook(id = "key-root-fill", target = aql.class, method = "cfM(Lcom/bitwig/graphics/SYo;ILlWI;)V",
            at = At.REPLACE_CALL, callOwner = com.bitwig.graphics.SYo.class, call = "Hnt(Liok;)V", occurrence = 2)
    public static void keyRootFill(com.bitwig.graphics.SYo g, iok colour) {
        aql field = paintingKey;
        g.Hnt(Islands.on() && field != null ? field.PEn().z().cfM(field) : colour);
    }

    // ---- no master recorder ----
    // The display ends with the master recorder (record button over a folder button, with its level bar), after
    // a separator: the 6th dWh.cfM(width, colour) and aCf.LzO(). Both become an empty, zero-width separator.

    private static final iok CLEAR = new iok(0f, 0f, 0f, 0f);

    @Hook(id = "no-recorder-separator", target = aCf.class, method = DISPLAY, at = At.REPLACE_CALL,
            callOwner = dWh.class, call = "cfM(JLiok;)LdWh;", occurrence = 6)
    public static dWh noRecorderSeparator(long width, iok colour) {
        dWh separator = dWh.cfM(width, colour);
        return (dWh) optional(RECORDER, separator, SlimToolbarSettings.showRecorder());
    }

    @Hook(id = "no-recorder", target = aCf.class, method = DISPLAY, at = At.REPLACE_CALL,
            callOwner = aCf.class, call = "LzO()Ldve;", occurrence = 1)
    public static dve noRecorder(aCf toolbar) {
        once("master recorder built (shown by its setting)");
        return optional(RECORDER, recorderOriginal(toolbar), SlimToolbarSettings.showRecorder());
    }

    // ---- parts a setting shows or hides: always built, their visibility follows the setting (live) ----

    private static final java.util.Set<dve> RECORDER = java.util.Collections.newSetFromMap(new WeakHashMap<>());
    private static final java.util.Set<dve> WINDOW_BUTTONS = java.util.Collections.newSetFromMap(new WeakHashMap<>());
    private static final java.util.Set<dve> LOGO = java.util.Collections.newSetFromMap(new WeakHashMap<>());
    /** The File, Add and Play menu buttons, with the setting that shows each. */
    private static final Map<dve, String> MENU_BUTTONS = new WeakHashMap<>();

    /** Notes a menu button and sets its visibility by its setting. */
    private static void menuButton(dve button, String setting) {
        if (button == null) return;
        try {
            synchronized (MENU_BUTTONS) { MENU_BUTTONS.put(button, setting); }
            button.Dah(SlimToolbarSettings.shown(setting));
        } catch (Throwable t) { error("a menu button", t); }
    }

    /** The Edit menu's quick buttons, with their icon. */
    private static final Map<dve, String> QUICK = new WeakHashMap<>();
    /** The display's main row: child index to the setting that shows it. Each goes with the separator before it. */
    private static final int[] DISPLAY_PARTS = {0, 2, 4, 6, 8, 10}; // 12 is the master recorder: RECORDER
    private static final String[] DISPLAY_IDS = {"show-meters", "show-tempo", "show-position", "show-loop", "show-punch", "show-key"};

    /** Shows or hides the display's parts and labels by their settings (only where that changes something). */
    private static void applyDisplay(dWb main, boolean mayShow) {
        if (main == null) return;
        java.util.List<?> kids = Islands.parts(main);
        for (int k = 0; k < DISPLAY_PARTS.length; k++) {
            int i = DISPLAY_PARTS[k];
            // the position's cell holds the position and the time, each with its own setting: shown with either
            boolean on = DISPLAY_IDS[k].equals("show-position")
                    ? SlimToolbarSettings.shown("show-position") || SlimToolbarSettings.shown("show-time")
                    : SlimToolbarSettings.shown(DISPLAY_IDS[k]);
            if (i < kids.size() && kids.get(i) instanceof dve part) {
                // a part the narrow-window fit hid stays hidden; a part this setting hid comes back only here
                if (!on && part.uev()) part.Dah(false);
                else if (mayShow && on && !part.uev() && !fitHidden(part)) part.Dah(true);
                // its separator is left to fitSeparators (shown only between two shown parts): hiding it here too
                // fought with that, one hiding what the other showed, and the layout never settled
            }
        }
        // the time beside the position: the position row is [a 3-unit pad, the position, a spacer, the time,
        // (in one of them, a part Bitwig hides), a 4-unit pad], so the time is its 4th child (index 3), not its last
        boolean time = SlimToolbarSettings.shown("show-time");
        boolean position = SlimToolbarSettings.shown("show-position");
        for (dWb r : POSITION_ROWS) {
            if (!attached(r, main) || r.Wby() < 4 || !(r.n_(3) instanceof dve t)) continue; // the time (see above)
            if (!time && t.uev()) t.Dah(false);
            else if (mayShow && time && !t.uev() && !fitHidden(t)) t.Dah(true);
            // the position itself (the row's 2nd child)
            if (r.n_(1) instanceof dve pos) {
                if (!position && pos.uev()) pos.Dah(false);
                else if (mayShow && position && !pos.uev()) pos.Dah(true);
            }
        }
        boolean labels = SlimToolbarSettings.shown("show-labels");
        for (dve l : LABELS) {
            if (!attached(l, main)) continue;
            if (!labels && l.uev()) l.Dah(false);
            else if (mayShow && labels && !l.uev() && !fitHidden(l)) l.Dah(true);
        }
    }

    /** Whether the narrow-window fit has this part hidden now. */
    private static boolean fitHidden(dve part) {
        for (Fit f : FITS.values()) for (java.util.List<dve> step : f.steps) if (step.contains(part)) return true;
        return false;
    }

    /** Notes a part of a group and sets its visibility; returns it. */
    private static dve optional(java.util.Set<dve> group, dve part, boolean shown) {
        if (part == null) return null;
        try { synchronized (group) { group.add(part); } part.Dah(shown); } catch (Throwable t) { error("an optional part", t); }
        return part;
    }

    /** The parts of a group under this header that a setting shows (the narrow-window fit may hide them). */
    private static java.util.List<dve> shownIn(java.util.Set<dve> group, dve header) {
        java.util.List<dve> u = new java.util.ArrayList<>();
        synchronized (group) { for (dve d : group) if (d != null && d.uev() && attached(d, header)) u.add(d); }
        return u;
    }

    /** Called by the settings: shows or hides every part already built, in every window. */
    /** Shows or hides the optional parts as the settings say (no relayout of its own). */
    private static void applyVisibility() {
        try { // the Fill setting: a setting's change does not lay the header out again, so it is applied here
            evenTransport();
            for (dWb row : new java.util.ArrayList<>(TRANSPORT_ROWS)) if (row != null) row.jbi();
        } catch (Throwable t) { error("the transport's buttons", t); }
        show(RECORDER, SlimToolbarSettings.showRecorder());
        show(WINDOW_BUTTONS, SlimToolbarSettings.showWindowButtons());
        show(LOGO, SlimToolbarSettings.showLogo());
        java.util.List<Map.Entry<dve, String>> menus;
        synchronized (MENU_BUTTONS) { menus = new java.util.ArrayList<>(MENU_BUTTONS.entrySet()); }
        for (Map.Entry<dve, String> e : menus) {
            try { e.getKey().Dah(SlimToolbarSettings.shown(e.getValue())); e.getKey().jbi(); } catch (Throwable t) { error("a menu button", t); }
        }
        java.util.List<Map.Entry<dve, String>> quick;
        synchronized (QUICK) { quick = new java.util.ArrayList<>(QUICK.entrySet()); }
        for (Map.Entry<dve, String> e : quick) {
            try { e.getKey().Dah(SlimToolbarSettings.showQuick(e.getValue())); e.getKey().jbi(); } catch (Throwable t) { error("a quick button", t); }
        }
    }

    /** Each header row's sides' widths when its parts were last set as the settings say. */
    private static final Map<dYc, Long> SET_UP = new WeakHashMap<>();

    /** Every toolbar already built, set up for the style chosen now (see Islands). */
    private static void applyStyle() {
        dnF[] boxes;
        synchronized (DISPLAY_BOXES) { boxes = DISPLAY_BOXES.toArray(new dnF[0]); }
        for (dnF b : boxes) try { b.iCS(displayLeft()); } catch (Throwable t) { error("the display's left room", t); }
        for (dWb main : new java.util.ArrayList<>(MAINS)) {
            if (main == null) continue;
            try {
                Islands.arrange(main);
                for (aql key : new java.util.ArrayList<>(KEYS)) if (attached(key, main)) relayout(key);
            } catch (Throwable t) { error("the toolbar's style", t); }
        }
        for (dnF frame : new java.util.ArrayList<>(FRAMES.keySet())) try { frame.jbi(); } catch (Throwable t) { error("the toolbar's style", t); }
    }

    /** Asks a widget and all it is in for their sizes again. */
    private static void relayout(dve d) {
        for (dve x = d; x != null; x = x.RbC()) { x.Liq(); if (x instanceof dYc row && HEADER_ROWS.contains(row)) break; }
        d.jbi();
    }

    static void applySettings() {
        int m = displayMargin();
        dnF[] boxes;
        synchronized (DISPLAY_BOXES) { boxes = DISPLAY_BOXES.toArray(new dnF[0]); }
        for (dnF b : boxes) try { b.dEI(m); b.OzW(m); } catch (Throwable t) { error("the display's room", t); }
        applyStyle();
        for (dYc row : new java.util.ArrayList<>(HEADER_ROWS)) try { row.jbi(); } catch (Throwable t) { error("the toolbar's height", t); }
        try { bml.preferences.Preferences.refreshBitwig(); } catch (Throwable t) { error("relaying out for the height", t); }
        applyVisibility();
        applyTextButtonHeight();
        for (dYc row : new java.util.ArrayList<>(HEADER_ROWS)) {
            try { applyDisplay(displayRow(row), true); row.jbi(); } catch (Throwable t) { error("the display's parts", t); }
        }
        once("settings applied live");
    }

    private static void show(java.util.Set<dve> group, boolean shown) {
        dve[] parts;
        synchronized (group) { parts = group.toArray(new dve[0]); }
        for (dve d : parts) try { if (shown && fitHidden(d)) continue; d.Dah(shown); d.jbi(); } catch (Throwable t) { error("showing an optional part", t); }
    }

    /** The recorder's record button over its folder button (aCf.LzO(): dWb.MRY = a column): side by side instead. */
    @Hook(id = "recorder-row", target = aCf.class, method = "LzO()Ldve;", at = At.REPLACE_CALL,
            callOwner = dWb.class, call = "MRY(I[Ldve;)LdWb;", occurrence = 1)
    public static dWb recorderRow(int spacing, dve[] widgets) {
        try {
            dWb row = dWb.cfM(Math.max(spacing, 2), widgets);
            row.E3(0.5f);
            once("recorder buttons on one line");
            return row;
        } catch (Throwable t) {
            error("recorder buttons on one line", t);
            return dWb.MRY(spacing, widgets);
        }
    }

    /** The recorder's level bar has 5 units above and below it: none, so it is no taller than the display. */
    @Hook(id = "recorder-level-margin", target = aCf.class, method = "LzO()Ldve;", at = At.REPLACE_CALL,
            callOwner = dnF.class, call = "cfM(Ldve;IIII)LdnF;", occurrence = 2)
    public static dnF recorderLevelMargin(dve bar, int left, int right, int top, int bottom) {
        once("recorder level bar without vertical room");
        return dnF.cfM(bar, left, right, 0, 0);
    }

    private static java.lang.reflect.Method recorderMethod;

    /**
     * Bitwig's own recorder block (aCf.LzO()), by reflection: it is private and the widget base class (dve) has a
     * private LzO() too, so the build refuses to open it (writing.md, "Non-public members").
     */
    private static dve recorderOriginal(aCf toolbar) {
        try {
            if (recorderMethod == null) {
                recorderMethod = aCf.class.getDeclaredMethod("LzO");
                recorderMethod.setAccessible(true);
            }
            return (dve) recorderMethod.invoke(toolbar);
        } catch (Throwable t) {
            error("showing the master recorder", t);
            return dWh.cfM(0L, CLEAR);
        }
    }

    /** Gap between the two values of a cell, in interface units. */
    private static final int CELL_GAP = 8;

    private static dWb row(int spacing, String what) {
        try {
            dWb row = dWb.IwV(Math.max(spacing, CELL_GAP));
            row.E3(0.5f); // vertically centred
            once(what);
            return row;
        } catch (Throwable t) {
            error(what, t);
            return dWb.UNj(spacing);
        }
    }

    // ---- phase 3: the toolbar in the header row ----
    // A project window (aCp) has a header row (dwh.h2a(): tabs on the left, the logo in the middle (nfq()), icons and
    // the window buttons on the right) over its content. The content's panel (aBW.H_()) makes the toolbar's holder,
    // a dWr that rebuilds the toolbar when the project changes, and adds it to its column. Here a second, empty
    // dWr goes into the column instead (the add itself is left alone, other mods hook it), the real holder takes
    // the logo's place in the header, and the window buttons (the five adds in dwh.MRY(dWb)) are left out.

    /** The project window whose header is being built, while dwh.h2a() runs. */
    private static aCp headerOf;
    /**
     * Per project panel (one per project tab), the toolbar holder it made; per project window, the header slot. All
     * the window's toolbars sit in its slot and only the active tab's is visible: one slot per window, not per tab,
     * used to show every tab's toolbar at once (a doubled toolbar, buttons of another project).
     */
    private static final Map<aBW, dWr> HOLDERS = new WeakHashMap<>();
    private static final Map<aCp, dWb> SLOTS = new WeakHashMap<>();
    /** The panel being built, while aBW.H_() runs, and its real and stand-in toolbar holders. */
    private static aBW panel;
    private static dWr realHolder, standIn;

    @Hook(id = "panel-build", target = aBW.class, method = "H_()V", at = At.ENTRY)
    public static void panelBuild(@This aBW p) {
        panel = p;
        realHolder = null;
        standIn = null;
    }

    @Hook(id = "toolbar-holder", target = aBW.class, method = "H_()V", at = At.REPLACE_CALL,
            callOwner = dWr.class, call = "LzO()LdWr;", occurrence = 1)
    public static dWr toolbarHolder() {
        dWr real = dWr.LzO();
        try {
            aBW p = panel;
            aCp w = p != null ? p.uYs : null;
            if (w == null) return real;
            realHolder = real;
            standIn = dWr.LzO();
            REAL_OF.put(standIn, real);
            dWr before = HOLDERS.put(p, real);
            dWb slot = SLOTS.get(w);
            if (slot != null) {
                if (before != null && before.RbC() == slot) slot.MJ(before); // the panel was built again
                real.Dah(isActive(w, p));
                stretch(real);
                slot.HL(real);
                once("toolbar placed in the header (header first)");
            }
            return standIn;
        } catch (Throwable t) {
            error("taking the toolbar holder", t);
            realHolder = null;
            standIn = null;
            return real;
        }
    }

    // ---- the window menu (GUI scaling, midtones, black level, display profile) over the toolbar ----
    // Bitwig gives that menu to the free space of the window's title bar (dwh, with the Bitwig logo and the window
    // buttons): dwh.cfM(dKW). With Slim the toolbar fills that strip, so a right-click on the toolbar's background
    // (no button, no menu of its own) gets the title bar's menu.

    @Hook(id = "toolbar-title-menu", target = dve.class, method = "ucQ(DDLeoV;)LdKW;", at = At.REPLACE_CALL,
            callOwner = dve.class, call = "cfM(LdKW;DDLeoV;)V", occurrence = 1)
    public static void toolbarTitleMenu(dve w, bitwig.obf.dKW menu, double x, double y, bitwig.obf.eoV event) {
        w.cfM(menu, x, y, event);
        try {
            if (menu.FFu() > 0 || w instanceof dAa) return;
            if (!(w instanceof aCf || inToolbar(w))) return;
            bitwig.obf.dwh bar = null;
            boolean ancestor = false;
            for (dve a = w; a != null && bar == null; a = a.RbC()) if (a instanceof bitwig.obf.dwh t) { bar = t; ancestor = true; }
            if (bar == null) { // not an ancestor: the one shown in the window
                dve top = w;
                while (top.RbC() != null) top = top.RbC();
                java.util.ArrayDeque<dve> todo = new java.util.ArrayDeque<>();
                todo.push(top);
                for (int seen = 0; !todo.isEmpty() && bar == null && seen < 20000; seen++) {
                    dve d = todo.pop();
                    if (d instanceof bitwig.obf.dwh t && d.uev()) bar = t;
                    else if (d instanceof bitwig.obf.dvW c) for (Object o : c.jm_()) if (o instanceof dve k) todo.push(k);
                }
            }
            if (bar == null) { once("no title bar found for the toolbar's menu"); return; }
            bar.cfM(menu);
            once("title bar's menu on the toolbar's background (" + (ancestor ? "ancestor" : "found in the window")
                    + ", " + menu.FFu() + " items)");
        } catch (Throwable t) {
            error("adding the title bar's menu to the toolbar", t);
        }
    }

    /** The holder's toolbar maker goes to the real holder. */
    @Hook(id = "toolbar-maker", target = aBW.class, method = "H_()V", at = At.REPLACE_CALL,
            callOwner = dWr.class, call = "cfM(LdJV;)V", occurrence = 1)
    public static void toolbarMaker(dWr holder, bitwig.obf.dJV maker) {
        (holder == standIn && realHolder != null ? realHolder : holder).cfM(maker);
    }

    /** So does its "rebuild when the project changes" binding. */
    @Hook(id = "toolbar-binding", target = aBW.class, method = "H_()V", at = At.REPLACE_CALL,
            callOwner = dWr.class, call = "QOl()Lcom/bitwig/ramona/core/hgq;", occurrence = 1)
    public static com.bitwig.ramona.core.hgq toolbarBinding(dWr holder) {
        return (holder == standIn && realHolder != null ? realHolder : holder).QOl();
    }

    /** Whether p is the window's active tab; with no active tab known yet, every toolbar may show. */
    private static boolean isActive(aCp w, aBW p) {
        aBW active = w.Dah();
        return active == null || active == p;
    }

    /** The window switched to another project tab (or the active one closed): show that tab's toolbar only. */
    @Hook(id = "tab-switch", target = aCp.class, method = "cfM(LaBF;LaBF;)V", at = At.BEFORE_RETURN, allReturns = true)
    public static void tabSwitch(@This aCp w) {
        try {
            showActive(w);
        } catch (Throwable t) {
            error("switching the toolbar to the active tab", t);
        }
    }

    private static void showActive(aCp w) {
        dWb slot = SLOTS.get(w);
        if (slot == null) return;
        aBW active = w.Dah();
        int shown = 0;
        for (Map.Entry<aBW, dWr> e : new java.util.ArrayList<>(HOLDERS.entrySet())) {
            aBW p = e.getKey();
            dWr holder = e.getValue();
            if (p == null || p.uYs != w) continue;
            if (holder.RbC() != slot) moveTo(slot, holder); // the header was rebuilt: a new slot
            if (p.RbC() == null) { // the tab is closed: its toolbar leaves the header
                slot.MJ(holder);
                HOLDERS.remove(p);
                once("closed tab's toolbar removed");
                continue;
            }
            boolean visible = active == null || active == p;
            holder.Dah(visible);
            if (visible) shown++;
        }
        once("toolbar of the active tab shown (" + shown + " visible)");
    }

    /**
     * A toolbar takes the whole width the header gives its middle, not just its own: its menus then sit at the left,
     * next to the logo, and its transport and display stay in the centre.
     */
    private static void stretch(dWr holder) {
        try {
            dWa.cfM(holder, 1.0f);
        } catch (Throwable t) {
            error("stretching the toolbar", t);
        }
    }

    /**
     * Each stand-in (the holder the panel keeps) and the real holder it stands for. The panel only holds the
     * stand-in, so Bitwig's disposal of a closed panel never reached the real holder: left alive, it rebuilt the
     * closed tab's toolbar when the window crossed the narrow/wide limit, and that build reads the tab's project,
     * gone by then (Bitwig crashed: maximizing while resuming a project, which closes the stand-in "New 1" tab).
     */
    private static final Map<dWr, dWr> REAL_OF = new WeakHashMap<>();

    /**
     * Bitwig disposes a stand-in (dWs.iy_(), Bitwig's dVT.iz_()) with the rest of its panel, while the project is
     * still there: the real holder leaves the header and is disposed with it, as it would be in the panel.
     * Disposing it later, once the tab has closed, fails: the toolbar needs its project to let go of it.
     */
    @Hook(id = "toolbar-holder-dispose", target = dWs.class, method = "iy_()V", at = At.ENTRY)
    public static void holderDispose(@This dWs w) {
        if (REAL_OF.isEmpty() || !(w instanceof dWr standIn)) return;
        dWr real = REAL_OF.remove(standIn);
        if (real == null) return;
        try {
            HOLDERS.values().remove(real);
            if (real.RbC() instanceof dWb slot) slot.MJ(real);
            real.iy_();
            once("closed panel: its toolbar left the header and was disposed");
        } catch (Throwable t) {
            error("disposing a closed panel's toolbar", t);
        }
    }

    /** Takes a holder out of whatever holds it and puts it in the slot. */
    private static void moveTo(dWb slot, dWr holder) {
        dve parent = holder.RbC();
        if (parent instanceof dWb old) old.MJ(holder);
        else if (parent != null) {
            once("toolbar holder held by a " + parent.getClass().getName() + ", left there");
            return;
        }
        slot.HL(holder);
        once("toolbar moved into the current header slot");
    }

    @Hook(id = "header-build", target = dwh.class, method = "kFU(Ldve;)Ldve;", at = At.REPLACE_CALL,
            callOwner = dwh.class, call = "h2a()Ldve;", occurrence = 1)
    public static dve headerBuild(dwh w) {
        headerOf = w instanceof aCp project ? project : null;
        try {
            dve header = w.h2a();
            if (headerOf != null && header instanceof dYc row) {
                CENTRED.add(row);
                HEADER_ROWS.add(row);
                return withTextBoxLayer(header);
            }
            return header;
        } finally {
            headerOf = null;
        }
    }

    // ---- typing a value in the toolbar's number fields (tempo, position, time) ----
    // A number field opens its text box in a layer of the window (duG.sc()) that covers the content only, from below the
    // header. Bitwig's toolbar is in the content; Slim's is in the header, so its boxes opened above that layer's top
    // edge: they had the keyboard, but couldn't be seen. The header gets a layer of its own, stacked as Bitwig stacks
    // the window's (duG.AeR()), and the toolbar's boxes open there. An empty layer takes no clicks.

    /** The stacks made around our header rows: the row, and over it the layer for the text boxes. */
    private static final Set<dXD> HEADER_STACKS = Collections.newSetFromMap(new WeakHashMap<>());

    private static dve withTextBoxLayer(dve header) {
        try {
            dqs layer = dqs.LzO();
            dXD stack = dXD.d3();
            stack.MRY(false);
            stack.HL(header);
            stack.HL(layer);
            HEADER_STACKS.add(stack);
            once("a layer for text boxes over the header");
            return stack;
        } catch (Throwable t) {
            error("making the header's layer for text boxes", t);
            return header;
        }
    }

    /** The text box being placed, while dLC.xcy() runs. */
    private static dLC textBox;

    @Hook(id = "text-box-open", target = dLC.class, method = "xcy()V", at = At.ENTRY)
    public static void textBoxOpen(@This dLC box) {
        textBox = box;
    }

    /** The layer a text box opens in: the header's for a field in the header, else the window's. */
    @Hook(id = "text-box-layer", target = dLC.class, method = "xcy()V", at = At.REPLACE_CALL,
            callOwner = duG.class, call = "sc()Ldqs;", occurrence = 1)
    public static dqs textBoxLayer(duG window) {
        dLC box = textBox;
        textBox = null;
        if (box != null && !HEADER_STACKS.isEmpty()) {
            try {
                for (dve x = box.ELS(); x != null; x = x.RbC()) {
                    if (!(x instanceof dXD stack) || !HEADER_STACKS.contains(stack)) continue;
                    for (Object child : stack.jm_()) if (child instanceof dqs layer) {
                        once("text box opened over the header");
                        return layer;
                    }
                }
            } catch (Throwable t) {
                error("choosing the text box's layer", t);
            }
        }
        return window.sc();
    }

    /** The logo's place in a project window's header: a slot for the toolbar. */
    @Hook(id = "header-middle", target = dwh.class, method = "h2a()Ldve;", at = At.REPLACE_CALL,
            callOwner = dwh.class, call = "nfq()Ldve;", occurrence = 1)
    public static dve headerMiddle(dwh w) {
        if (headerOf == null || headerOf != w) return w.nfq();
        try {
            dWb slot = dWb.ELS();
            slot.E3(0.5f);
            SLOTS.put(headerOf, slot);
            HEADER_SLOTS.add(slot);
            for (Map.Entry<aBW, dWr> e : new java.util.ArrayList<>(HOLDERS.entrySet())) {
                aBW p = e.getKey();
                if (p == null || p.uYs != headerOf) continue;
                dWr real = e.getValue();
                real.Dah(isActive(headerOf, p));
                stretch(real);
                if (real.RbC() != null) moveTo(slot, real); // in the old header's slot: the header was rebuilt
                else slot.HL(real);
                once("toolbar placed in the header (panel first)");
            }
            once("logo left out");
            return slot;
        } catch (Throwable t) {
            error("making the header slot", t);
            return w.nfq();
        }
    }

    /**
     * The logo (aAt, a borderless toggle with bitwig.svg that shows the dashboard) goes first in the header's left row
     * (filled by aCp.cfM(dWb): the licence button and the tab strip), button-sized and centred vertically.
     */
    /** Room left and right of the logo, in interface units, so it doesn't sit against the window's edge. */
    private static final int LOGO_LEFT = 10;
    private static final int LOGO_RIGHT = 4;

    /** The logo buttons: their icon (bitwig.svg, 41 x 25) is drawn scaled down to fit the button. */
    private static final Set<dAd> LOGOS = Collections.newSetFromMap(new WeakHashMap<>());
    private static final double LOGO_FILL = 0.9;
    private static bitwig.obf.dqT scaling;

    /** Whether an image widget is the logo's: dqT (the image) in dqO (the button's icon) in a logo button. */
    private static boolean isLogoImage(dve image) {
        if (LOGOS.isEmpty()) return false;
        int depth = 0;
        for (dve x = image.RbC(); x != null && depth < 3; x = x.RbC(), depth++) {
            if (x instanceof dAd b && LOGOS.contains(b)) return true;
        }
        return false;
    }

    /**
     * The logo's image (bitwig.svg, 41 x 25) is drawn by dqT.cfM(SYo), the innermost of the button's icon widgets:
     * the drawing is scaled down about the image's centre so it fits the button.
     */
    @Hook(id = "logo-scale", target = bitwig.obf.dqT.class, method = "cfM(Lcom/bitwig/graphics/SYo;)V", at = At.ENTRY)
    public static void logoScale(@This bitwig.obf.dqT image, @Arg(0) com.bitwig.graphics.SYo g) {
        paintingImage = image;
        if (scaling != null || !isLogoImage(image)) return;
        try {
            dve b = image;
            for (int i = 0; i < 3 && !(b instanceof dAd); i++) b = b.RbC();
            double w = image.Sxo(), h = image.yiX();
            double k = Math.min(1.0, Math.min(b.Sxo() * LOGO_FILL / 41.0, b.yiX() * LOGO_FILL / 25.0));
            g.qoU(); // save
            g.FzB(w / 2, h / 2); // translate
            g.Hnt(k, k); // scale
            g.FzB(-w / 2, -h / 2);
            scaling = image;
            once("logo image scaled by " + k + " (image " + w + "x" + h + ", button " + b.Sxo() + "x" + b.yiX() + ")");
        } catch (Throwable t) {
            error("scaling the logo", t);
        }
    }

    @Hook(id = "logo-scale-end", target = bitwig.obf.dqT.class, method = "cfM(Lcom/bitwig/graphics/SYo;)V",
            at = At.BEFORE_RETURN, allReturns = true)
    public static void logoScaleEnd(@This bitwig.obf.dqT image, @Arg(0) com.bitwig.graphics.SYo g) {
        if (scaling != image) return;
        scaling = null;
        try { g.ucQ(); } catch (Throwable t) { error("restoring after the logo", t); } // restore
    }

    @Hook(id = "header-logo-left", target = aCp.class, method = "cfM(LdWb;)V", at = At.ENTRY)
    public static void headerLogoLeft(@This aCp w, @Arg(0) dWb left) {
        if (headerOf == null || headerOf != w) return;
        try {
            bitwig.obf.aAt logo = bitwig.obf.aAt.cfM(w);
            dAd button = logo.IwV;
            LOGOS.add(button);
            button.a_(BUTTON_W);
            button.MRY(BUTTON);
            button.E3(0.5f);
            logo.E3(0.5f);
            dnF framed = dnF.cfM(logo, LOGO_LEFT, LOGO_RIGHT, 0, 0); // left, right, top, bottom
            framed.E3(0.5f);
            optional(LOGO, framed, SlimToolbarSettings.showLogo());
            left.HL(framed);
            once("logo placed at the left of the header");
        } catch (Throwable t) {
            error("placing the logo", t);
        }
    }

    @Hook(id = "no-fullscreen-button", target = dwh.class, method = "MRY(LdWb;)V", at = At.REPLACE_CALL,
            callOwner = dWb.class, call = "HL(Ldve;)V", occurrence = 1)
    public static void noFullscreenButton(dWb row, dve button) { windowButton(row, button); }

    @Hook(id = "no-minimize-button", target = dwh.class, method = "MRY(LdWb;)V", at = At.REPLACE_CALL,
            callOwner = dWb.class, call = "HL(Ldve;)V", occurrence = 2)
    public static void noMinimizeButton(dWb row, dve button) { windowButton(row, button); }

    @Hook(id = "no-restore-button", target = dwh.class, method = "MRY(LdWb;)V", at = At.REPLACE_CALL,
            callOwner = dWb.class, call = "HL(Ldve;)V", occurrence = 3)
    public static void noRestoreButton(dWb row, dve button) { windowButton(row, button); }

    @Hook(id = "no-maximize-button", target = dwh.class, method = "MRY(LdWb;)V", at = At.REPLACE_CALL,
            callOwner = dWb.class, call = "HL(Ldve;)V", occurrence = 4)
    public static void noMaximizeButton(dWb row, dve button) { windowButton(row, button); }

    @Hook(id = "no-close-button", target = dwh.class, method = "MRY(LdWb;)V", at = At.REPLACE_CALL,
            callOwner = dWb.class, call = "HL(Ldve;)V", occurrence = 5)
    public static void noCloseButton(dWb row, dve button) { windowButton(row, button); }

    /** Window buttons are added only to windows whose header is not being hidden. */
    private static void windowButton(dWb row, dve button) {
        if (headerOf != null) optional(WINDOW_BUTTONS, button, SlimToolbarSettings.showWindowButtons());
        row.HL(button);
    }

    // ---- the transport buttons, vertically centred ----
    // They are a row (dWb.cfM(spacing, widgets)) in a stack (dWe) with the audio engine's button; a stack places a
    // child by the child's own alignment (E3 = vertical), which the row leaves at the top.

    private static final int TRANSPORT_SPACING = 3;

    // Hooked where the stack adds the row, not where the row is made: Capture MIDI (Superpowers) replaces that
    // call (dWb.cfM(I[Ldve;)) to append its button, and Patchbay can't chain two bridges on it.
    @Hook(id = "transport-centred", target = aCf.class, method = "cfM(LaBF;Lcom/bitwig/ramona/core/lBQ;)Ldve;",
            at = At.REPLACE_CALL, callOwner = bitwig.obf.dWe.class, call = "HL(Ldve;)V", occurrence = 2)
    public static void transportCentred(bitwig.obf.dWe stack, dve widget) {
        if (widget instanceof dWb row) {
            TRANSPORT_ROWS.add(row);
            try {
                row.TMF(TRANSPORT_SPACING); // Bitwig: 8
                row.E3(0.5f);
                once("transport buttons centred vertically");
            } catch (Throwable t) { error("centring the transport", t); }
        }
        stack.HL(widget);
    }

    // ---- the "Activate audio engine" button: as high as the other text buttons ----
    // aCf.cfM(aBF, lBQ) gives it a height of its own (kn.cfM()) with dAa.MRY(svm), its 2nd dAa.MRY there.

    @Hook(id = "engine-button-height", target = aCf.class, method = "cfM(LaBF;Lcom/bitwig/ramona/core/lBQ;)Ldve;",
            at = At.REPLACE_CALL, callOwner = dAa.class, call = "MRY(Lsvm;)V", occurrence = 2)
    public static void engineButtonHeight(dAa button, svm height) {
        try {
            synchronized (ENGINE_BUTTONS) { ENGINE_BUTTONS.add(button); }
            button.MRY(textButtonHeight());
            once("engine button as high as the others");
        } catch (Throwable t) {
            error("the engine button's height", t);
            button.MRY(height);
        }
    }

    // ---- room above and below the display ----

    /** The display's outer margins (Bitwig: 2, 2, 0, 0): some room above and below its box. */
    @Hook(id = "display-margins", target = aCf.class, method = DISPLAY, at = At.REPLACE_CALL,
            callOwner = dnF.class, call = "cfM(Ldve;IIII)LdnF;", occurrence = 2)
    public static dnF displayMargins(dve widget, int a, int b, int c, int d) {
        once("room above and below the display");
        // left room: as wide as the gap between the transport buttons, so the button before the display sits evenly
        int v = displayMargin();
        displayLeftOwn = a;
        dnF box = dnF.cfM(widget, displayLeft(), b, Math.max(c, v), Math.max(d, v));
        synchronized (DISPLAY_BOXES) { DISPLAY_BOXES.add(box); }
        return box;
    }

    // ---- the display box: a soft outline that follows the transport ----
    // The box is the display's first dnF (dnF.cfM(dve, 5, 5, -1, -1) in the display method), filled with Bitwig's
    // "Rounded (Large)" painter (radius 8, no stroke). After its fill (dnF.a_), a 1-unit outline is stroked a
    // little lighter than the fill, with a dark line just inside its top edge. Playing, the outline takes some of
    // the play button's colour and the position its colour; recording (and playing), the record colour.

    private static final double BOX_RADIUS = 8.0;           // the theme's "Rounded (Large)"
    private static final double OUTLINE_WIDTH = 1.0;
    /** The outline's width while playing or recording, when it takes the transport's colour. */
    private static final double ACTIVE_OUTLINE_WIDTH = 2.0;
    /** How long the outline takes to change colour and width when the transport starts or stops. */
    private static final long OUTLINE_FADE_NS = 120_000_000L;
    /** How far the display's content is moved up in its box, in units. */
    private static final int CONTENT_LIFT = 1;
    private static final float OUTLINE_LIGHTEN = 0.20f;     // #272727 fill -> #525252 (stands out from the header, #373737)
    private static final float PLAY_MIX = 0.55f, RECORD_MIX = 0.70f;
    private static final iok TOP_SHADE = new iok(0f, 0f, 0f, 0.35f);

    /** One display box, its position field and the transport values it follows. */
    private static final class Live {
        final java.lang.ref.WeakReference<dnF> box;
        final java.lang.ref.WeakReference<bitwig.obf.bft> position;
        final com.bitwig.ramona.core.lBQ playing, recording;
        /** The audio engine's connection state (NOT_CONNECTED, CONNECTING, CONNECTED), or null. */
        final com.bitwig.ramona.core.sQv engine;
        bitwig.obf.foz listener;
        volatile boolean queued;
        /** The outline's transition: the state it goes to, when it started, and the colour and width it left. */
        int shownState = -1;
        long changedAt;
        iok fromColour, lastColour;
        double fromWidth = OUTLINE_WIDTH, lastWidth = OUTLINE_WIDTH;
        boolean repaintQueued;

        Live(dnF box, bitwig.obf.bft position, bitwig.obf.QSF transport, com.bitwig.ramona.core.sQv engine) {
            this.engine = engine;
            this.box = new java.lang.ref.WeakReference<>(box);
            this.position = new java.lang.ref.WeakReference<>(position);
            this.playing = transport != null ? transport.luv() : null;
            this.recording = transport != null ? transport.iW2() : null;
        }

        /** 0 engine off, 1 connecting, 2 connected; -1 unknown. */
        int engineState() {
            try {
                Object v = engine != null ? engine.getValue() : null;
                if (v instanceof Enum<?> e) {
                    String n = e.name();
                    return n.equals("CONNECTED") ? 2 : n.equals("CONNECTING") ? 1 : n.equals("NOT_CONNECTED") ? 0 : -1;
                }
            } catch (Throwable t) { /* unknown */ }
            return -1;
        }

        /** 0 stopped, 1 playing, 2 recording while playing. */
        int state() {
            boolean play = playing != null && playing.getBoolValue();
            boolean rec = recording != null && recording.getBoolValue();
            return play ? (rec ? 2 : 1) : 0;
        }
    }

    private static final Map<dnF, Live> BOXES = new WeakHashMap<>();
    /** The transport and position field of the display being built (aCf.cfM(pHd, QSF, dOu) runs inside it). */
    private static bitwig.obf.QSF buildingTransport;
    private static bitwig.obf.bft buildingPosition;
    private static com.bitwig.ramona.core.sQv buildingEngine;

    @Hook(id = "position-transport", target = aCf.class,
            method = "cfM(Lcom/bitwig/flt/document/core/iface/pHd;LQSF;LdOu;)Ldve;", at = At.ENTRY)
    public static void positionTransport(@Arg(0) com.bitwig.flt.document.core.iface.pHd document,
                                         @Arg(1) bitwig.obf.QSF transport) {
        buildingTransport = transport;
        try { buildingEngine = document.FFu(); } catch (Throwable t) { buildingEngine = null; }
    }

    @Hook(id = "position-field", target = aCf.class,
            method = "cfM(Lcom/bitwig/flt/document/core/iface/pHd;LQSF;LdOu;)Ldve;", at = At.REPLACE_CALL,
            callOwner = bitwig.obf.bft.class, call = "zpW()Lbft;", occurrence = 1)
    public static bitwig.obf.bft positionField() {
        bitwig.obf.bft field = bitwig.obf.bft.zpW();
        buildingPosition = field;
        return field;
    }

    /** The time (the position method's dND.Hnt, its text colour): the same colour, dimmer. */
    private static final float TIME_DIM = 0.26f;
    private static bitwig.obf.eeY timeColour;

    @Hook(id = "time-colour", target = aCf.class,
            method = "cfM(Lcom/bitwig/flt/document/core/iface/pHd;LQSF;LdOu;)Ldve;", at = At.REPLACE_CALL,
            callOwner = bitwig.obf.dND.class, call = "Hnt(Lejt;)V", occurrence = 1)
    public static void timeColour(bitwig.obf.dND field, bitwig.obf.ejt colour) {
        try {
            if (colour instanceof bitwig.obf.eeY base) {
                if (timeColour == null) timeColour = bitwig.obf.eeY.cfM("Slim Time", base, 0f, 0f, -TIME_DIM);
                field.Hnt((bitwig.obf.ejt) timeColour);
                once("time dimmer than the position");
                return;
            }
        } catch (Throwable t) {
            error("dimming the time", t);
        }
        field.Hnt(colour);
    }

    @Hook(id = "display-box", target = aCf.class, method = DISPLAY, at = At.REPLACE_CALL,
            callOwner = dnF.class, call = "cfM(Ldve;IIII)LdnF;", occurrence = 1)
    public static dnF displayBox(dve row, int a, int b, int c, int d) {
        dnF box = dnF.cfM(row, a, b, c, d);
        if (row instanceof dWb main && main.Wby() >= 11) {
            MAINS.add(main);
            if (Islands.on()) try { Islands.arrange(main); } catch (Throwable t) { error("the toolbar's style", t); }
        } else once("the display's row not found: a " + (row == null ? "null" : row.getClass().getName()));
        try {
            // the content sat 1 unit low in the box (3 above the text, 1 below): it moves up one
            // (Bitwig's -1 and -1, used as they are: the content spans a unit past the box at the top and the bottom)
            box.dEI(box.NGa() - CONTENT_LIFT);
            box.OzW(box.bnN() + CONTENT_LIFT);
        } catch (Throwable t) {
            error("lifting the display's content", t);
        }
        try {
            Live live = new Live(box, buildingPosition, buildingTransport, buildingEngine);
            buildingEngine = null;
            buildingPosition = null;
            buildingTransport = null;
            BOXES.put(box, live);
            follow(live);
            once("display box outlined" + (live.playing != null ? ", following the transport" : ""));
        } catch (Throwable t) {
            error("outlining the display box", t);
        }
        return box;
    }

    private static void follow(Live live) {
        if (live.playing == null && live.engine == null) return;
        live.listener = event -> queue(live);
        if (live.playing != null) live.playing.addListener(live.listener);
        if (live.recording != null) live.recording.addListener(live.listener);
        if (live.engine != null) live.engine.addListener(live.listener);
        queue(live);
    }

    private static void queue(Live live) {
        if (live.queued) return;
        live.queued = true;
        bitwig.obf.dpN.TVZ().runAtEndOfCurrentEvent(() -> {
            live.queued = false;
            refresh(live);
        });
    }

    private static void refresh(Live live) {
        dnF box = live.box.get();
        if (box == null) { // the toolbar is gone: stop listening
            if (live.playing != null) live.playing.removeListener(live.listener);
            if (live.recording != null) live.recording.removeListener(live.listener);
            if (live.engine != null) live.engine.removeListener(live.listener);
            return;
        }
        try {
            int state = live.state();
            bitwig.obf.bft position = live.position.get();
            if (position != null) {
                position.hUR(state == 2 ? box.PEn().LIK() : state == 1 ? box.PEn().z() : null); // null: Bitwig's own
            }
            box.jbi();
            // the engine went on or off: the transport's capsule changes, and it is wider than the buttons
            if (Islands.on()) for (dnF frame : FRAMES.keySet()) if (frame != null && attached(box, frame)) frame.jbi();
        } catch (Throwable t) {
            error("following the transport", t);
        }
    }

    // ---- the play and record buttons light up ----
    // The toolbar's buttons have no box (no-box-toggle), and the box was what showed them on. Instead their icon
    // takes the colour: play (aCf.cfM(aBF, lBQ)'s 2nd dAd.gG, bound to QSF.luv()) the theme's playing colour,
    // record (the 1st dAd.gG, bound to QSF.iW2()) the record colour.

    private static final class Lit {
        final com.bitwig.ramona.core.lBQ on;
        final boolean record;
        boolean tinted;
        Lit(com.bitwig.ramona.core.lBQ on, boolean record) { this.on = on; this.record = record; }
    }

    private static final Map<dAd, Lit> LIT = new WeakHashMap<>();
    private static dAd buildingRecord, buildingPlay;

    @Hook(id = "record-button", target = aCf.class, method = "cfM(LaBF;Lcom/bitwig/ramona/core/lBQ;)Ldve;",
            at = At.REPLACE_CALL, callOwner = dAd.class, call = "gG()LdAd;", occurrence = 1)
    public static dAd recordButton() { return buildingRecord = dAd.gG(); }

    @Hook(id = "play-button", target = aCf.class, method = "cfM(LaBF;Lcom/bitwig/ramona/core/lBQ;)Ldve;",
            at = At.REPLACE_CALL, callOwner = dAd.class, call = "gG()LdAd;", occurrence = 2)
    public static dAd playButton() { return buildingPlay = dAd.gG(); }

    @Hook(id = "record-state", target = aCf.class, method = "cfM(LaBF;Lcom/bitwig/ramona/core/lBQ;)Ldve;",
            at = At.REPLACE_CALL, callOwner = bitwig.obf.QSF.class, call = "iW2()Lcom/bitwig/ramona/core/lBQ;", occurrence = 1)
    public static com.bitwig.ramona.core.lBQ recordState(bitwig.obf.QSF transport) {
        com.bitwig.ramona.core.lBQ v = transport.iW2();
        light(buildingRecord, v, true);
        buildingRecord = null;
        return v;
    }

    @Hook(id = "play-state", target = aCf.class, method = "cfM(LaBF;Lcom/bitwig/ramona/core/lBQ;)Ldve;",
            at = At.REPLACE_CALL, callOwner = bitwig.obf.QSF.class, call = "luv()Lcom/bitwig/ramona/core/lBQ;", occurrence = 1)
    public static com.bitwig.ramona.core.lBQ playState(bitwig.obf.QSF transport) {
        com.bitwig.ramona.core.lBQ v = transport.luv();
        light(buildingPlay, v, false);
        buildingPlay = null;
        return v;
    }

    private static void light(dAd button, com.bitwig.ramona.core.lBQ on, boolean record) {
        if (button == null || on == null) return;
        try {
            LIT.put(button, new Lit(on, record));
            java.lang.ref.WeakReference<dAd> ref = new java.lang.ref.WeakReference<>(button);
            bitwig.obf.foz[] listener = new bitwig.obf.foz[1];
            Runnable update = () -> {
                dAd b = ref.get();
                if (b == null) { on.removeListener(listener[0]); return; }
                try { refreshLit(b); } catch (Throwable t) { error("lighting a transport button", t); }
            };
            listener[0] = event -> bitwig.obf.dpN.TVZ().runAtEndOfCurrentEvent(update);
            on.addListener(listener[0]);
            bitwig.obf.dpN.TVZ().runAtEndOfCurrentEvent(update); // already playing or armed
            once((record ? "record" : "play") + " button lights up");
        } catch (Throwable t) {
            error("lighting a transport button", t);
        }
    }

    /** Sets the button's icon colour (dqU.FzB, which wins over its theme colour) while on; off, takes it back. */
    private static void refreshLit(dAd b) {
        Lit lit = LIT.get(b);
        if (lit == null) return;
        bitwig.obf.dqT icon = icon(b, 0);
        if (icon == null) return;
        if (lit.on.getBoolValue()) {
            icon.FzB((lit.record ? b.PEn().LIK() : b.PEn().z()).cfM(b));
            lit.tinted = true;
        } else if (lit.tinted) {
            icon.FzB(iok.wGc); // none: the theme colour again
            lit.tinted = false;
        }
        b.jbi();
        if (Islands.on()) for (dnF frame : FRAMES.keySet()) if (frame != null && attached(b, frame)) frame.jbi();
    }

    private static bitwig.obf.dqT icon(dve w, int depth) {
        if (w instanceof bitwig.obf.dqT i) return i;
        if (depth >= 3) return null;
        for (int i = 0; i < w.Wby(); i++) {
            bitwig.obf.dqT found = icon(w.n_(i), depth + 1);
            if (found != null) return found;
        }
        return null;
    }

    @Hook(id = "box-outline", target = dnF.class, method = "a_(Lcom/bitwig/graphics/SYo;)V", at = At.BEFORE_RETURN,
            allReturns = true)
    public static void boxOutline(@This dnF box, @Arg(0) com.bitwig.graphics.SYo g) {
        if (Islands.on() && FRAMES.containsKey(box)) paintTransport(box, g);
        Live live = BOXES.get(box);
        if (live == null) return;
        if (Islands.on()) {
            try {
                noteBoxHeight(box.yiX());
                dWb main = displayRow(box);
                if (main != null) Islands.display(box, main, g);
            } catch (Throwable t) { error("painting the display's capsules", t); }
            return;
        }
        try {
            double w = box.Sxo(), h = box.yiX();
            if (w <= 2 * BOX_RADIUS || h <= 2) return;
            noteBoxHeight(Math.round(h));
            iok fill = box.PEn().Ai().cfM(box);
            iok outline = fill.cfM(iok.MRY, OUTLINE_LIGHTEN);
            int state = SlimToolbarSettings.showTransportOutline() ? live.state() : 0; // the setting off: always the idle outline
            if (state == 1) outline = outline.cfM(box.PEn().z().cfM(box), PLAY_MIX);
            else if (state == 2) outline = outline.cfM(box.PEn().LIK().cfM(box), RECORD_MIX);
            // playing or recording, the coloured outline is twice as thick
            double sw = state != 0 ? ACTIVE_OUTLINE_WIDTH : OUTLINE_WIDTH;
            // a quick transition from the colour and width shown to the new ones
            long now = System.nanoTime();
            if (state != live.shownState) {
                boolean first = live.shownState < 0 || live.lastColour == null;
                live.shownState = state;
                live.changedAt = first ? now - OUTLINE_FADE_NS : now;
                live.fromColour = live.lastColour;
                live.fromWidth = live.lastWidth;
            }
            double t = Math.min(1.0, (now - live.changedAt) / (double) OUTLINE_FADE_NS);
            if (t < 1.0 && live.fromColour != null) {
                double e = 1.0 - (1.0 - t) * (1.0 - t); // ease out
                outline = live.fromColour.cfM(outline, (float) e);
                sw = live.fromWidth + (sw - live.fromWidth) * e;
                if (!live.repaintQueued) {
                    live.repaintQueued = true;
                    bitwig.obf.dpN.TVZ().runAtEndOfCurrentEvent(() -> {
                        live.repaintQueued = false;
                        try { box.jbi(); } catch (Throwable x) { error("the outline's transition", x); }
                    });
                }
            }
            live.lastColour = outline;
            live.lastWidth = sw;

            g.qoU();
            g.Hnt(TOP_SHADE); // a dark line inside the top edge: the box reads as a recess
            g.MRY(BOX_RADIUS * 0.6, sw, w - 1.2 * BOX_RADIUS, 1.0);
            g.wGc();
            g.ucQ();

            g.qoU();
            g.Hnt(fill); // the line just inside the bottom edge in the fill's colour: the fill's own light bottom edge
            // and the outline made a 2-pixel light band there (1 at the top): the bottom looked heavier
            g.MRY(BOX_RADIUS * 0.6, h - 2 * sw, w - 1.2 * BOX_RADIUS, sw);
            g.wGc();
            g.ucQ();

            g.qoU();
            g.Hnt(outline);
            // the stroke inside the box (half a line in from its edge), its corners following the fill's (no more
            // than half the box's height: a low box would get corners that don't meet the fill's)
            double in = 0.5 * sw, r = Math.min(BOX_RADIUS, h / 2.0) - in;
            g.cfM(in, in, w - 2 * in, h - 2 * in, Math.max(0.0, r),
                    EnumSet.allOf(com.bitwig.base.geom.hgq.class), sw);
            g.ucQ();
            engineDot(live, g, h);
        } catch (Throwable t) {
            error("painting the display outline", t);
        }
    }

    /** Islands: the transport's capsule and the round play button, under the toolbar row they are in. */
    private static void paintTransport(dnF frame, com.bitwig.graphics.SYo g) {
        try {
            java.lang.ref.WeakReference<dYc> ref = FRAMES.get(frame);
            dYc row = ref != null ? ref.get() : null;
            if (row == null || !attached(row, frame)) return;
            for (dve x = row.RbC(); x != frame; x = x.RbC()) if (x instanceof dnF) return; // the innermost paints it
            dnF box = null;
            for (dnF b : BOXES.keySet()) if (b != null && attached(b, row)) box = b;
            dAd play = null;
            boolean playing = false;
            for (Map.Entry<dAd, Lit> e : LIT.entrySet()) {
                if (e.getValue().record || !attached(e.getKey(), row)) continue;
                play = e.getKey();
                playing = e.getValue().on.getBoolValue();
            }
            if (box == null || play == null) return;
            for (dWb buttons : TRANSPORT_ROWS) {
                if (buttons == null || !attached(play, buttons)) continue;
                Islands.transport(frame, buttons, box, play, playing, g);
                once("islands: the transport's capsule");
                return;
            }
        } catch (Throwable t) { error("painting the transport's capsule", t); }
    }

    /** The display box being painted, when its own fill is left out (Islands). */
    private static dnF unfilled;

    @Hook(id = "box-paint", target = dnF.class, method = "a_(Lcom/bitwig/graphics/SYo;)V", at = At.ENTRY)
    public static void boxPaint(@This dnF box) {
        unfilled = Islands.on() && BOXES.containsKey(box) ? box : null;
    }

    @Hook(id = "box-fill", target = dnF.class, method = "a_(Lcom/bitwig/graphics/SYo;)V", at = At.REPLACE_CALL,
            callOwner = bitwig.obf.dyL.class, call = "MRY(Lcom/bitwig/graphics/SYo;DDDD)V", occurrence = 1)
    public static void boxFill(bitwig.obf.dyL painter, com.bitwig.graphics.SYo g, double x, double y, double w, double h) {
        if (unfilled == null) painter.MRY(g, x, y, w, h);
    }

    // ---- Islands: icons, the tempo's decimals, the automation dot ----

    /** The image being painted: noted by logoScale, the hook at the start of the same method. */
    private static bitwig.obf.dqT paintingImage;

    @Hook(id = "island-icon", target = bitwig.obf.dqT.class, method = "cfM(Lcom/bitwig/graphics/SYo;)V", at = At.REPLACE_CALL,
            callOwner = com.bitwig.graphics.BrJ.class, call = "cfM(Lcom/bitwig/graphics/SYo;DD)V", occurrence = 1)
    public static void islandIcon(com.bitwig.graphics.BrJ own, com.bitwig.graphics.SYo g, double x, double y) {
        bitwig.obf.dqT image = paintingImage;
        try {
            if (image != null && scaling == null && Islands.on() && inToolbar(image)) {
                boolean play = false;
                dve d = image;
                for (int i = 0; i < 4 && d != null && !play; i++, d = d.RbC()) play = d instanceof dAd b && LIT.containsKey(b) && !LIT.get(b).record;
                if (Islands.icon(image, g, play)) return;
            }
        } catch (Throwable t) { error("drawing an icon", t); }
        own.cfM(g, x, y);
    }

    @Hook(id = "number-paint", target = bitwig.obf.dND.class, method = "cfM(Lcom/bitwig/graphics/SYo;)V", at = At.ENTRY)
    public static void numberPaint(@This bitwig.obf.dND field) {
        Islands.numberStarts(field);
    }

    @Hook(id = "number-text", target = bitwig.obf.dND.class,
            method = "cfM(Ljava/lang/String;Lcom/bitwig/graphics/SYo;Lcom/bitwig/base/geom/FloatRectangle;)V", at = At.REPLACE_CALL,
            callOwner = com.bitwig.graphics.SYo.class, call = "cfM(DDLjava/lang/String;Liok;)V", occurrence = 1)
    public static void numberText(com.bitwig.graphics.SYo g, double x, double y, String text, iok colour) {
        try {
            if (Islands.on() && Islands.number(g, x, y, text, colour)) return;
        } catch (Throwable t) { error("drawing the tempo", t); }
        g.cfM(x, y, text, colour);
    }

    @Hook(id = "automation-dot", target = bitwig.obf.avb.class, method = "MRY(Lcom/bitwig/graphics/SYo;)V", at = At.REPLACE_CALL,
            callOwner = bitwig.obf.avb.class, call = "cfM(Lcom/bitwig/graphics/SYo;Liok;Liok;)V", occurrence = 1)
    public static void automationDot(bitwig.obf.avb field, com.bitwig.graphics.SYo g, iok line, iok fill) {
        try {
            if (Islands.on() && inToolbar(field)) { Islands.automationDot(field, g, fill); return; }
        } catch (Throwable t) { error("drawing an automation dot", t); }
        field.cfM(g, line, fill);
    }

    // ---- the audio engine's indicator ----
    // A small lamp at the display box's left edge, centred vertically: green with a soft halo while the engine runs,
    // amber while it connects, red when it is off (the "Activate audio engine" button also shows then).

    private static final double DOT_R = 2.0, DOT_X = 3.5;
    private static final iok DOT_ON = new iok(0.31f, 0.78f, 0.42f, 0.95f);
    private static final iok DOT_WAIT = new iok(0.93f, 0.66f, 0.22f, 0.95f);
    private static final iok DOT_OFF = new iok(0.86f, 0.30f, 0.27f, 0.95f);

    private static void engineDot(Live live, com.bitwig.graphics.SYo g, double h) {
        if (true) return; // removed: the lamp is no longer painted
        int state = live.engineState();
        if (state < 0) return;
        iok c = state == 2 ? DOT_ON : state == 1 ? DOT_WAIT : DOT_OFF;
        double cy = h / 2.0;
        @SuppressWarnings({"rawtypes", "unchecked"})
        EnumSet all = EnumSet.allOf((Class) com.bitwig.base.geom.hgq.class);
        if (state == 2) { // halo
            g.qoU();
            g.Hnt(c.cfM(0.2f));
            g.MRY(DOT_X - DOT_R - 1.5, cy - DOT_R - 1.5, 2 * (DOT_R + 1.5), 2 * (DOT_R + 1.5), DOT_R + 1.5, all);
            g.ucQ();
        }
        g.qoU();
        g.Hnt(c);
        g.MRY(DOT_X - DOT_R, cy - DOT_R, 2 * DOT_R, 2 * DOT_R, DOT_R, all);
        g.ucQ();
        once("audio engine lamp on the display box");
    }

    private static final int DISPLAY_V_MARGIN = 3;
    /** The display's margin frames: their room above and below follows the Toolbar height setting. */
    private static final Set<dnF> DISPLAY_BOXES = Collections.newSetFromMap(new WeakHashMap<>());

    /** Room above and below the display (fixed: the toolbar height setting acts on the header, see withHeight). */
    private static int displayMargin() {
        // the box fills the toolbar's height less this room; low toolbars give it less room, so the box keeps some size
        int step = SlimToolbarSettings.heightStep();
        return step >= -2 ? DISPLAY_V_MARGIN : step >= -4 ? DISPLAY_V_MARGIN - 1 : DISPLAY_V_MARGIN - 2;
    }
    private static final int DISPLAY_LEFT_EXTRA = 16;
    /** Bitwig's own room at the display's left. */
    private static int displayLeftOwn = 2;

    private static int displayLeft() { return Islands.on() ? Islands.DISPLAY_LEFT : displayLeftOwn + DISPLAY_LEFT_EXTRA; }

    // ---- the Edit menu's quick buttons ----
    // dsp.cfM(dsj, boolean) makes one quick button per action, at Bitwig's toolbar size (w3.TMF x w3.UNj, not
    // aCf's): they get the slim size, and duplicate and delete are left out.


    @Hook(id = "quick-button-out", target = dsp.class, method = "cfM(Ldsj;Z)Ldve;", at = At.WRAP_RETURN,
            allReturns = true)
    public static dve quickButtonOut(@Return dve button, @Arg(0) dsj item) {
        try {
            String icon = item.iHb().OzW();
            if (icon != null && button != null) {
                synchronized (QUICK) { QUICK.put(button, icon); }
                button.Dah(SlimToolbarSettings.showQuick(icon));
            }
            if (button != null) button.E3(0.5f); // vertically centred, like the other buttons
        } catch (Throwable t) {
            error("checking a quick button", t);
        }
        return button;
    }

    /** The strip the quick buttons are in sits next to the menu: vertically centred too. */
    @Hook(id = "quick-strip-centred", target = dsp.class, method = "IwV(Z)Ldve;", at = At.REPLACE_CALL,
            callOwner = dWo.class, call = "gfw()LdWo;", occurrence = 1)
    public static dWo quickStripCentred() {
        dWo strip = dWo.gfw();
        try { strip.E3(0.5f); once("quick buttons centred vertically"); } catch (Throwable t) { error("centring the quick buttons", t); }
        return strip;
    }

    @Hook(id = "quick-button-width", target = dsp.class, method = "cfM(Ldsj;Z)Ldve;", at = At.REPLACE_CALL,
            callOwner = dAa.class, call = "a_(Lsvm;)V", occurrence = 1)
    public static void quickButtonWidth(dAa button, svm width) {
        button.a_(BUTTON_W);
    }

    @Hook(id = "quick-button-height", target = dsp.class, method = "cfM(Ldsj;Z)Ldve;", at = At.REPLACE_CALL,
            callOwner = dAa.class, call = "MRY(Lsvm;)V", occurrence = 1)
    public static void quickButtonHeight(dAa button, svm height) {
        button.MRY(BUTTON);
        button.E3(0.5f);
    }

    // ---- no boxes around the toolbar's buttons ----
    // Push and toggle buttons (dAa, dAd; the menus' faces are toggles too) paint their frame with eeM, then their
    // "on" fill and their icon. In the toolbar the frame is left out: "on" still shows, hover lights the icon.

    /** The toolbars built so far (aCf), to tell a button in a toolbar from any other. */
    private static final Set<aCf> TOOLBAR_ROOTS = Collections.newSetFromMap(new WeakHashMap<>());
    /** Buttons already found in or out of a toolbar. */
    private static final Map<dve, Boolean> IN_TOOLBAR = new WeakHashMap<>();

    // ---- the display's context menu (Display, Audio Engine) ----
    // aCf.cfM(dKW, x, y, eoV) adds those items only if (x, y), in the toolbar's coordinates, falls in the display's
    // bounds (dve.NGT()), which are relative to the display's parent. Bitwig puts the display straight into the
    // toolbar's row; here it sits in a three-slot row (see addDisplay), so its bounds are given in that row's
    // coordinates: its parents' offsets up to the row are added.

    @Hook(id = "display-menu-bounds", target = aCf.class, method = "cfM(LdKW;DDLeoV;)V", at = At.REPLACE_CALL,
            callOwner = dve.class, call = "NGT()Lcom/bitwig/base/geom/DlD;", occurrence = 1)
    public static com.bitwig.base.geom.DlD displayMenuBounds(dve display) {
        com.bitwig.base.geom.DlD b = display.NGT();
        try {
            double dx = 0, dy = 0;
            dve v = display.RbC();
            boolean found = false; // up to and including the three-slot row, whose parent is the toolbar's row
            for (int depth = 0; v != null && depth < 40; depth++, v = v.RbC()) {
                com.bitwig.base.geom.DlD p = v.NGT();
                dx += p.eLY();
                dy += p.fJR();
                if (v instanceof dYc three && CENTRED.contains(three)) { found = true; break; }
            }
            if (!found) return b;
            once("display's context menu in the toolbar row's coordinates");
            return new com.bitwig.base.geom.DlD((long) Math.round(b.eLY() + dx), (long) Math.round(b.fJR() + dy),
                    (long) Math.round(b.wGc()), (long) Math.round(b.E3()));
        } catch (Throwable t) {
            error("the display's context menu", t);
            return b;
        }
    }

    @Hook(id = "toolbar-root", target = aCf.class, method = "MRY(LaBW;LaCp;Z)V", at = At.ENTRY)
    public static void toolbarRoot(@This aCf toolbar) {
        TOOLBAR_ROOTS.add(toolbar);
    }

    private static boolean inToolbar(dve w) {
        Boolean known = IN_TOOLBAR.get(w);
        if (known != null) return known;
        dve v = w.RbC();
        for (int depth = 0; v != null && depth < 40; depth++, v = v.RbC()) {
            if (v instanceof aCf t && TOOLBAR_ROOTS.contains(t)) { IN_TOOLBAR.put(w, true); return true; }
            if (v.RbC() == null) { IN_TOOLBAR.put(w, false); return false; } // reached the window: attached, not ours
        }
        return false; // not attached yet: ask again next time
    }

    @Hook(id = "no-box-push", target = dAa.class, method = "cfM(Lcom/bitwig/graphics/SYo;)V", at = At.REPLACE_CALL,
            callOwner = eeM.class, call = "cfM(Lcom/bitwig/graphics/SYo;Ldve;DDDDLjava/util/EnumSet;)V", occurrence = 1)
    public static void noBoxPush(eeM frame, com.bitwig.graphics.SYo g, dve w, double x, double y, double fw, double fh,
                                 EnumSet<?> corners) {
        frame(frame, g, w, x, y, fw, fh, corners);
    }

    @Hook(id = "no-box-toggle", target = dAd.class, method = "cfM(Lcom/bitwig/graphics/SYo;)V", at = At.REPLACE_CALL,
            callOwner = eeM.class, call = "cfM(Lcom/bitwig/graphics/SYo;Ldve;DDDDLjava/util/EnumSet;)V", occurrence = 1)
    public static void noBoxToggle(eeM frame, com.bitwig.graphics.SYo g, dve w, double x, double y, double fw, double fh,
                                   EnumSet<?> corners) {
        frame(frame, g, w, x, y, fw, fh, corners);
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static void frame(eeM frame, com.bitwig.graphics.SYo g, dve w, double x, double y, double fw, double fh,
                              EnumSet corners) {
        try {
            if (w != null && inToolbar(w)) {
                if (textButton(w) && SlimToolbarSettings.shown("show-button-boxes")) {
                    textButtonBox(g, w, x, y, fw, fh);
                } else {
                    once("button boxes left out");
                }
                return;
            }
        } catch (Throwable t) {
            error("checking a button", t);
        }
        frame.cfM(g, w, x, y, fw, fh, corners);
    }

    // ---- boxes for the text buttons ----
    // The menus (File, Add, Play, Edit) and the engine button show a word, not an icon: they get a hairline
    // outline with nearly square corners and no fill. Hover and "on" are drawn by the button after its frame.

    // ---- text buttons as tall as the display box (Settings: "Text buttons as tall as the display box") ----
    // The box's height is taken from its last paint (it follows the Toolbar height setting); when it changes, the
    // menus and the engine button get it and the header is laid out again, after the paint.

    private static final Set<dAa> ENGINE_BUTTONS = Collections.newSetFromMap(new WeakHashMap<>());
    /** The display box's height at its last paint; 0 before the first. */
    private static volatile long boxHeight;
    private static volatile boolean textHeightQueued;

    /** The text buttons' height: the display box's with the setting on (once it was painted), else the slim one. */
    private static Sxr textButtonHeight() {
        long h = boxHeight;
        return SlimToolbarSettings.textButtonsBoxHeight() && h > BUTTON_HEIGHT ? new Sxr(h) : BUTTON;
    }

    private static void noteBoxHeight(long h) {
        if (h == boxHeight) return;
        boxHeight = h;
        if (!SlimToolbarSettings.textButtonsBoxHeight() || textHeightQueued) return;
        textHeightQueued = true;
        bitwig.obf.dpN.TVZ().runAtEndOfCurrentEvent(() -> {
            textHeightQueued = false;
            applyTextButtonHeight();
        });
    }

    /** Gives the menus and the engine button the text buttons' height, and lays the header out again. */
    static void applyTextButtonHeight() {
        Sxr height = textButtonHeight();
        java.util.List<dve> buttons = new java.util.ArrayList<>(SLIM_MENUS);
        synchronized (ENGINE_BUTTONS) { buttons.addAll(ENGINE_BUTTONS); }
        for (dve b : buttons) {
            try {
                if (b instanceof bitwig.obf.dLh m) m.MRY(height); else if (b instanceof dAa a) a.MRY(height);
                b.Liq();
            } catch (Throwable t) { error("a text button's height", t); }
        }
        for (dYc row : new java.util.ArrayList<>(HEADER_ROWS)) try { row.jbi(); } catch (Throwable t) { error("the text buttons' height", t); }
        once("text buttons " + (height == BUTTON ? "at the slim height" : "as tall as the display box (" + boxHeight + ")"));
    }

    private static final double BUTTON_RADIUS = 5.0;
    private static final Map<dve, Boolean> TEXT_BUTTONS = new WeakHashMap<>();

    /** Whether a toolbar button shows a text label (a non-empty text widget inside it) and not an icon. */
    private static boolean textButton(dve w) {
        try {
            for (Object d : w.E3(bitwig.obf.dut.class)) {
                if (d instanceof bitwig.obf.duu t) {
                    String text = t.JhA();
                    if (text != null && !text.isBlank()) return true;
                }
            }
        } catch (Throwable t) { error("looking for a button's text", t); }
        return false;
    }

    /** Text buttons, the engine button included: a hairline outline with no fill. */
    @SuppressWarnings({"rawtypes", "unchecked"})
    private static void textButtonBox(com.bitwig.graphics.SYo g, dve w, double x, double y, double fw, double fh) {
        if (fw <= 4 || fh <= 4) return;
        double sw = 0.5; // a hairline border
        double r = Math.min(1.5, fh / 2.0), in = 0.5 * sw; // nearly square corners
        EnumSet all = EnumSet.allOf((Class) com.bitwig.base.geom.hgq.class);
        g.qoU();
        g.Hnt(new iok(1f, 1f, 1f, 0.20f));
        g.cfM(x + in, y + in, fw - 2 * in, fh - 2 * in, Math.max(0.0, r - in), all, sw);
        g.ucQ();
        once("text buttons outlined");
    }

    // ---- margins ----

    @Hook(id = "margins-left", target = aCf.class, method = "MRY(LaBW;LaCp;Z)V", at = At.REPLACE_CALL,
            callOwner = dnF.class, call = "cfM(Ldve;IIII)LdnF;", occurrence = 1)
    public static dnF marginsLeft(dve widget, int a, int b, int c, int d) {
        return margins(widget, a, b, c, d);
    }

    @Hook(id = "margins-right", target = aCf.class, method = "MRY(LaBW;LaCp;Z)V", at = At.REPLACE_CALL,
            callOwner = dnF.class, call = "cfM(Ldve;IIII)LdnF;", occurrence = 2)
    public static dnF marginsRight(dve widget, int a, int b, int c, int d) {
        return margins(widget, a, b + RIGHT_EXTRA, c, d); // the last button was cut at the window's edge
    }

    /** The last two margins are the vertical ones (Bitwig passes left, right, top, bottom). */
    private static dnF margins(dve widget, int a, int b, int c, int d) {
        once("vertical margins trimmed");
        return dnF.cfM(widget, a, b, Math.min(c, MAX_V_MARGIN), Math.min(d, MAX_V_MARGIN));
    }
}
