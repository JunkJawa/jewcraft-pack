package jewcraft.greetings;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;

/**
 * Turns easy text like "<gold><bold>Hi</bold></gold> <gradient:#FFD700:#4FA3FF>there</gradient>" into Minecraft text.
 * Tags: colour names and #RRGGBB, color:x, bold/b, italic/i, underlined/u, strikethrough/st, obfuscated/obf,
 * font:alt|illageralt|uniform|default, gradient:c1:c2[:c3...], rainbow[:phase], hover:text, url:link,
 * command:/cmd, suggest:/cmd, copy:text, newline/br, reset. Close with </name> or </>. Write \< for a plain "<".
 */
final class Markup {
    private Markup() {}

    private interface Node {}
    private record TextNode(String text) implements Node {}
    private static final class TagNode implements Node {
        final String name, arg;
        final List<Node> kids = new ArrayList<>();
        TagNode(String name, String arg) { this.name = name; this.arg = arg; }
    }

    private static final Map<String, String> ALIAS = Map.ofEntries(
            Map.entry("b", "bold"), Map.entry("i", "italic"), Map.entry("em", "italic"),
            Map.entry("u", "underlined"), Map.entry("underline", "underlined"),
            Map.entry("st", "strikethrough"), Map.entry("strike", "strikethrough"),
            Map.entry("obf", "obfuscated"), Map.entry("magic", "obfuscated"),
            Map.entry("colour", "color"), Map.entry("c", "color"),
            Map.entry("link", "url"), Map.entry("run", "command"), Map.entry("grey", "gray"), Map.entry("dark_grey", "dark_gray"));

    private static String canon(String n) { return ALIAS.getOrDefault(n, n); }

    private static boolean known(String n) {
        switch (n) {
            case "bold": case "italic": case "underlined": case "strikethrough": case "obfuscated": case "color": case "font":
            case "gradient": case "rainbow": case "hover": case "url": case "command": case "suggest": case "copy":
                return true;
            default:
                return parseColor(n) != null;
        }
    }

    static MutableComponent parse(String s) {
        TagNode root = new TagNode("root", "");
        Deque<TagNode> stack = new ArrayDeque<>();
        stack.push(root);
        StringBuilder buf = new StringBuilder();
        int i = 0;
        while (i < s.length()) {
            char ch = s.charAt(i);
            if (ch == '\\' && i + 1 < s.length() && (s.charAt(i + 1) == '<' || s.charAt(i + 1) == '\\')) {
                buf.append(s.charAt(i + 1)); i += 2; continue;
            }
            if (ch == '<') {
                int close = s.indexOf('>', i);
                if (close > i) {
                    String inner = s.substring(i + 1, close);
                    if (inner.startsWith("/")) {
                        String nm = canon(inner.substring(1).trim().toLowerCase(Locale.ROOT));
                        TagNode match = null;
                        for (TagNode t : stack) {
                            if (t != root && (nm.isEmpty() || canon(t.name).equals(nm))) { match = t; break; }
                        }
                        if (match != null) {
                            flush(buf, stack.peek());
                            while (stack.peek() != match) stack.pop();
                            stack.pop();
                            i = close + 1; continue;
                        }
                    } else {
                        int colon = inner.indexOf(':');
                        String nm = (colon >= 0 ? inner.substring(0, colon) : inner).trim().toLowerCase(Locale.ROOT);
                        String arg = colon >= 0 ? inner.substring(colon + 1) : "";
                        nm = canon(nm);
                        if (nm.equals("newline") || nm.equals("br")) { buf.append('\n'); i = close + 1; continue; }
                        if (nm.equals("reset")) {
                            flush(buf, stack.peek());
                            while (stack.peek() != root) stack.pop();
                            i = close + 1; continue;
                        }
                        if (known(nm)) {
                            flush(buf, stack.peek());
                            TagNode t = new TagNode(nm, arg);
                            stack.peek().kids.add(t);
                            stack.push(t);
                            i = close + 1; continue;
                        }
                    }
                }
            }
            buf.append(ch);
            i++;
        }
        flush(buf, stack.peek());
        MutableComponent out = Component.empty();
        render(root, Style.EMPTY, null, out);
        return out;
    }

    private static void flush(StringBuilder buf, TagNode into) {
        if (buf.length() > 0) { into.kids.add(new TextNode(buf.toString())); buf.setLength(0); }
    }

    /** Colour for a gradient or rainbow, one character at a time. */
    private static final class Grad {
        final int[] colors; final boolean rainbow; final double phase; final int total; int index;
        Grad(int[] colors, boolean rainbow, double phase, int total) { this.colors = colors; this.rainbow = rainbow; this.phase = phase; this.total = Math.max(1, total); }
        int next() {
            int i = index++;
            if (rainbow) return hsv(((double) i / total + phase) % 1.0);
            if (colors.length == 1 || total == 1) return colors[0];
            double t = (double) Math.min(i, total - 1) / (total - 1);
            double pos = t * (colors.length - 1);
            int seg = Math.min((int) Math.floor(pos), colors.length - 2);
            return lerp(colors[seg], colors[seg + 1], pos - seg);
        }
    }

    private static int lerp(int a, int b, double t) {
        int r = (int) Math.round(((a >> 16) & 255) + (((b >> 16) & 255) - ((a >> 16) & 255)) * t);
        int g = (int) Math.round(((a >> 8) & 255) + (((b >> 8) & 255) - ((a >> 8) & 255)) * t);
        int bl = (int) Math.round((a & 255) + ((b & 255) - (a & 255)) * t);
        return (r << 16) | (g << 8) | bl;
    }

    private static int hsv(double h) {
        double s = 0.85, v = 1.0, c = v * s, x = c * (1 - Math.abs((h * 6) % 2 - 1)), m = v - c;
        double r, g, b;
        int sector = (int) Math.floor(h * 6) % 6;
        switch (sector) {
            case 0: r = c; g = x; b = 0; break;
            case 1: r = x; g = c; b = 0; break;
            case 2: r = 0; g = c; b = x; break;
            case 3: r = 0; g = x; b = c; break;
            case 4: r = x; g = 0; b = c; break;
            default: r = c; g = 0; b = x;
        }
        return ((int) Math.round((r + m) * 255) << 16) | ((int) Math.round((g + m) * 255) << 8) | (int) Math.round((b + m) * 255);
    }

    /** "#FFD700", "FFD700", "gold", "dark_blue"... Null if not a colour. */
    static Integer parseColor(String s) {
        if (s == null) return null;
        String t = s.trim().toLowerCase(Locale.ROOT);
        if (t.startsWith("#")) t = t.substring(1);
        if (t.matches("[0-9a-f]{6}")) return Integer.parseInt(t, 16);
        ChatFormatting f = ChatFormatting.getByName(canon(s.trim().toLowerCase(Locale.ROOT)));
        return f != null && f.isColor() ? f.getColor() : null;
    }

    private static int length(Node n) {
        if (n instanceof TextNode t) return t.text.codePointCount(0, t.text.length());
        int sum = 0;
        for (Node k : ((TagNode) n).kids) sum += length(k);
        return sum;
    }

    private static void render(Node n, Style style, Grad g, MutableComponent out) {
        if (n instanceof TextNode t) {
            if (g == null) { out.append(Component.literal(t.text).setStyle(style)); return; }
            t.text.codePoints().forEach(cp -> out.append(Component.literal(new String(Character.toChars(cp))).setStyle(style.withColor(g.next()))));
            return;
        }
        TagNode tag = (TagNode) n;
        Style st = style;
        Grad ng = g;
        switch (tag.name) {
            case "root": break;
            case "bold": st = st.withBold(true); break;
            case "italic": st = st.withItalic(true); break;
            case "underlined": st = st.withUnderlined(true); break;
            case "strikethrough": st = st.withStrikethrough(true); break;
            case "obfuscated": st = st.withObfuscated(true); break;
            case "color": { Integer c = parseColor(tag.arg); if (c != null) { st = st.withColor(c); ng = null; } break; }
            case "font": {
                String f = tag.arg.trim().toLowerCase(Locale.ROOT);
                ResourceLocation rl = ResourceLocation.tryParse(f.contains(":") ? f : "minecraft:" + f);
                if (rl != null) st = st.withFont(rl);
                break;
            }
            case "gradient": {
                List<Integer> cs = new ArrayList<>();
                for (String part : tag.arg.split(":")) { Integer c = parseColor(part); if (c != null) cs.add(c); }
                if (cs.isEmpty()) { cs.add(0xFFFFFF); cs.add(0xFFD700); }
                ng = new Grad(cs.stream().mapToInt(Integer::intValue).toArray(), false, 0, length(tag));
                break;
            }
            case "rainbow": {
                double phase = 0;
                try { if (!tag.arg.isBlank()) phase = Double.parseDouble(tag.arg.trim()); } catch (NumberFormatException ignored) { }
                ng = new Grad(null, true, phase, length(tag));
                break;
            }
            case "hover": st = st.withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, parse(tag.arg))); break;
            case "url": st = st.withClickEvent(new ClickEvent(ClickEvent.Action.OPEN_URL, tag.arg.trim())); break;
            case "command": st = st.withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, tag.arg.trim())); break;
            case "suggest": st = st.withClickEvent(new ClickEvent(ClickEvent.Action.SUGGEST_COMMAND, tag.arg)); break;
            case "copy": st = st.withClickEvent(new ClickEvent(ClickEvent.Action.COPY_TO_CLIPBOARD, tag.arg)); break;
            default: { Integer c = parseColor(tag.name); if (c != null) { st = st.withColor(c); ng = null; } }
        }
        for (Node k : tag.kids) render(k, st, ng, out);
    }
}
