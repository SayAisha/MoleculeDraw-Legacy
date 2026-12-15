package com.moldraw;

import java.util.ArrayList;
import java.util.List;

import com.moldraw.render.TooltipImage;

// Placeholder lines: invisible colour codes carrying a renderer id, padded with spaces to reserve room.
public final class MoleculeLines {

    private static final String PREFIX = "§r§r§r";
    private static final int HEADER = PREFIX.length() + 2;

    private static final List<TooltipImage> RENDERERS = new ArrayList<>();
    private static boolean failed;
    private static boolean announced;
    private static boolean drawnByHook;

    private MoleculeLines() {}

    public static int register(TooltipImage renderer) {
        int id = renderer.id;
        if (id >= 0 && id < RENDERERS.size() && RENDERERS.get(id) == renderer) return id;
        RENDERERS.add(renderer);
        return renderer.id = RENDERERS.size() - 1;
    }

    static void clear() {
        RENDERERS.clear();
    }

    public static String make(int id, boolean first, int spaces) {
        StringBuilder sb = new StringBuilder(PREFIX).append('§').append(first ? 'a' : 'b');
        for (char c : Integer.toString(id).toCharArray()) sb.append('§').append(c);
        sb.append("§r");
        for (int i = 0; i < spaces; i++) sb.append(' ');
        return sb.toString();
    }

    // other mods and vanilla may put colour codes in front of our line
    private static int start(String line) {
        if (line == null) return -1;
        for (int i = line.indexOf(PREFIX); i >= 0 && i <= 16; i = line.indexOf(PREFIX, i + 1)) {
            if (line.length() <= i + HEADER || line.charAt(i + PREFIX.length()) != '§') continue;
            char kind = line.charAt(i + PREFIX.length() + 1);
            if (kind != 'a' && kind != 'b') continue;
            boolean clean = true;
            for (int k = 0; k < i; k += 2) {
                if (line.charAt(k) != '§' || k + 1 >= i) {
                    clean = false;
                    break;
                }
            }
            if (clean) return i;
        }
        return -1;
    }

    public static boolean isPlaceholder(String line) {
        return start(line) >= 0;
    }

    public static boolean isFirst(String line) {
        int i = start(line);
        return i >= 0 && line.charAt(i + PREFIX.length() + 1) == 'a';
    }

    public static TooltipImage rendererOf(String line) {
        int i = start(line);
        if (i < 0) return null;
        int p = i + HEADER, id = 0, digits = 0;
        while (p + 1 < line.length() && line.charAt(p) == '§' && Character.isDigit(line.charAt(p + 1))) {
            id = id * 10 + (line.charAt(p + 1) - '0');
            p += 2;
            if (++digits > 6) return null;
        }
        return digits > 0 && id < RENDERERS.size() ? RENDERERS.get(id) : null;
    }

    static void resetHook() {
        drawnByHook = false;
    }

    static boolean drawnByHook() {
        return drawnByHook;
    }

    public static boolean isDisabled() {
        return failed;
    }

    static void disable(Throwable t) {
        failed = true;
        MolDraw.LOG.error("drawing failed, molecule drawings disabled for this session", t);
    }

    public static void drawIfPlaceholder(String line, int x, int y) {
        if (failed || !isFirst(line)) return;
        try {
            TooltipImage mr = rendererOf(line);
            if (mr == null) return;
            if (!announced) {
                announced = true;
                MolDraw.LOG.info("Obscure Tooltips hook is active");
            }
            mr.draw(x, y);
            drawnByHook = true;
        } catch (Throwable t) {
            disable(t);
        }
    }
}
