package com.moldraw.model;

import java.io.Reader;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

public final class Molecule {
    private static final double COS30 = Math.sqrt(3) / 2;

    public static final class Atom {
        public int index;
        public Element.Label main = Element.INVISIBLE.one();
        public Element.Label above, right, below, left;
        public float x, y;

        public boolean isInvisible() {
            return main.element.invisible;
        }
    }

    public enum Line {
        SOLID(false),
        DOTTED(false),
        THICK(true),
        INWARD(true),
        OUTWARD(true);

        public final boolean thick;

        Line(boolean thick) {
            this.thick = thick;
        }
    }

    public static final class Bond {
        public int a, b;
        public boolean centered;
        public Line[] lines;
    }

    public static final class Parens {
        public String sub = "", sup = "";
        public int[] atoms;
    }

    public static final class Circle {
        public float m00, m01, m10, m11;
        public int[] atoms;
    }

    public static final class Ring {
        public int[] indices;
        public float firstX, firstY, nextX, nextY;
        public float angle;
    }

    public final List<Object> contents = new ArrayList<>();

    public static Molecule parse(Reader reader) {
        Molecule m = new Molecule();
        JsonObject root = new JsonParser().parse(reader).getAsJsonObject();
        for (JsonElement el : root.getAsJsonArray("contents")) {
            JsonObject o = el.getAsJsonObject();
            String type = o.get("type").getAsString();
            switch (type) {
                case "atom":
                    m.contents.add(parseAtom(o));
                    break;
                case "bond":
                    m.contents.add(parseBond(o));
                    break;
                case "parens":
                    m.contents.add(parseParens(o));
                    break;
                case "circle":
                    m.contents.add(parseCircle(o));
                    break;
                case "benzene":
                    m.contents.add(parseRing(o));
                    break;
                default:
                    throw new JsonParseException("unknown molecule element type '" + type + "'");
            }
        }
        return m;
    }

    private static float[] position(JsonObject o, String x, String y, String u, String v) {
        if (o.has(u) && o.has(v)) {
            float uu = o.get(u).getAsFloat(), vv = o.get(v).getAsFloat();
            return new float[] { (float) ((uu + vv) * COS30), (uu - vv) * 0.5f };
        }
        if (o.has(x) && o.has(y)) return new float[] { o.get(x).getAsFloat(), o.get(y).getAsFloat() };
        throw new JsonParseException("missing coordinates (" + x + "/" + y + " or " + u + "/" + v + ")");
    }

    private static int[] intArray(JsonArray arr) {
        int[] out = new int[arr.size()];
        for (int i = 0; i < out.length; i++) out[i] = arr.get(i).getAsInt();
        return out;
    }

    private static int parseColor(JsonElement e) {
        if (e.isJsonPrimitive() && e.getAsJsonPrimitive().isString()) {
            return java.awt.Color.decode(e.getAsString()).getRGB() | 0xFF000000;
        }
        return e.getAsInt();
    }

    private static Element parseElement(JsonElement e) {
        if (e.isJsonPrimitive()) return Element.create(e.getAsString());
        if (e.isJsonObject()) {
            JsonObject o = e.getAsJsonObject();
            String symbol = o.get("symbol").getAsString();
            boolean invisible = o.has("invisible") && o.get("invisible").getAsBoolean();
            if (o.has("color") && !o.get("color").isJsonNull()) {
                JsonElement c = o.get("color");
                if (c.isJsonObject()) {
                    JsonObject co = c.getAsJsonObject();
                    boolean optional = !co.has("optional") || co.get("optional").getAsBoolean();
                    return Element.create(symbol, invisible,
                            optional ? Element.ColorKind.OPTIONAL : Element.ColorKind.ALWAYS,
                            parseColor(co.get("color")));
                }
                return Element.create(symbol, invisible, Element.ColorKind.ALWAYS, parseColor(c));
            }
            return Element.create(symbol, invisible, Element.ColorKind.NONE, 0);
        }
        throw new JsonParseException("invalid element");
    }

    private static Element.Label parseLabel(JsonElement e) {
        if (e.isJsonArray()) {
            JsonArray arr = e.getAsJsonArray();
            return new Element.Label(parseElement(arr.get(0)), arr.get(1).getAsInt());
        }
        return new Element.Label(parseElement(e), 1);
    }

    private static Atom parseAtom(JsonObject o) {
        Atom a = new Atom();
        a.index = o.get("index").getAsInt();
        float[] p = position(o, "x", "y", "u", "v");
        a.x = p[0];
        a.y = p[1];
        if (o.has("element")) a.main = parseLabel(o.get("element"));
        if (o.has("above")) a.above = parseLabel(o.get("above"));
        if (o.has("right")) a.right = parseLabel(o.get("right"));
        if (o.has("below")) a.below = parseLabel(o.get("below"));
        if (o.has("left")) a.left = parseLabel(o.get("left"));
        return a;
    }

    private static Line parseLine(String name) {
        return Line.valueOf(name.toUpperCase(Locale.ROOT));
    }

    private static Bond parseBond(JsonObject o) {
        Bond b = new Bond();
        b.a = o.get("a").getAsInt();
        b.b = o.get("b").getAsInt();
        if (o.has("bond_type")) { // the original's legacy format
            b.centered = false;
            Line[] solid = { Line.SOLID };
            switch (o.get("bond_type").getAsString()) {
                case "single":
                    b.lines = solid;
                    break;
                case "double":
                    b.lines = new Line[] { Line.SOLID, Line.SOLID };
                    break;
                case "double_centered":
                    b.centered = true;
                    b.lines = new Line[] { Line.SOLID, Line.SOLID };
                    break;
                case "triple":
                    b.lines = new Line[] { Line.SOLID, Line.SOLID, Line.SOLID };
                    break;
                case "outward":
                    b.lines = new Line[] { Line.OUTWARD };
                    break;
                case "inward":
                    b.lines = new Line[] { Line.INWARD };
                    break;
                case "thick":
                    b.lines = new Line[] { Line.THICK };
                    break;
                case "one_and_half":
                    b.lines = new Line[] { Line.SOLID, Line.DOTTED };
                    break;
                case "quadruple":
                    b.lines = new Line[] { Line.SOLID, Line.SOLID, Line.SOLID, Line.SOLID };
                    break;
                case "quadruple_centered":
                    b.centered = true;
                    b.lines = new Line[] { Line.SOLID, Line.SOLID, Line.SOLID, Line.SOLID };
                    break;
                case "dotted":
                    b.centered = true;
                    b.lines = new Line[] { Line.DOTTED };
                    break;
                default:
                    throw new JsonParseException("invalid legacy bond type");
            }
            return b;
        }
        b.centered = o.has("centered") && o.get("centered").getAsBoolean();
        if (o.has("lines")) {
            JsonArray arr = o.getAsJsonArray("lines");
            b.lines = new Line[arr.size()];
            for (int i = 0; i < b.lines.length; i++) b.lines[i] = parseLine(arr.get(i).getAsString());
        } else {
            b.lines = new Line[] { Line.SOLID };
        }
        return b;
    }

    private static Parens parseParens(JsonObject o) {
        Parens p = new Parens();
        if (o.has("sub")) p.sub = o.get("sub").getAsString();
        if (o.has("sup")) p.sup = o.get("sup").getAsString();
        p.atoms = intArray(o.getAsJsonArray("atoms"));
        return p;
    }

    private static Circle parseCircle(JsonObject o) {
        Circle c = new Circle();
        if (o.has("x") && o.has("y")) {
            c.m00 = o.get("x").getAsFloat();
            c.m11 = o.get("y").getAsFloat();
        } else if (o.has("a00") && o.has("a01") && o.has("a10") && o.has("a11")) {
            c.m00 = o.get("a00").getAsFloat();
            c.m01 = o.get("a01").getAsFloat();
            c.m10 = o.get("a10").getAsFloat();
            c.m11 = o.get("a11").getAsFloat();
        } else {
            throw new JsonParseException("circle needs x and y, or a00, a01, a10, a11");
        }
        c.atoms = intArray(o.getAsJsonArray("atoms"));
        return c;
    }

    private static Ring parseRing(JsonObject o) {
        Ring r = new Ring();
        if (o.has("indices")) {
            r.indices = intArray(o.getAsJsonArray("indices"));
        } else if (o.has("start_index")) {
            int count = o.has("count") ? o.get("count").getAsInt() : 6;
            r.indices = new int[count];
            for (int i = 0; i < count; i++) r.indices[i] = o.get("start_index").getAsInt() + i;
        } else {
            throw new JsonParseException("benzene needs indices or start_index");
        }
        if (r.indices.length < 3) throw new JsonParseException("benzene needs at least 3 atoms");
        float[] first = position(o, "x0", "y0", "u0", "v0");
        float[] next = position(o, "x1", "y1", "u1", "v1");
        r.firstX = first[0];
        r.firstY = first[1];
        r.nextX = next[0];
        r.nextY = next[1];
        r.angle = o.has("angle") ? o.get("angle").getAsFloat() :
                o.has("clockwise") ? (o.get("clockwise").getAsBoolean() ? (float) Math.PI : 0f) : (float) Math.PI;
        return r;
    }
}
