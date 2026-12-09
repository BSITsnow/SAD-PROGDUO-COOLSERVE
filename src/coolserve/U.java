package coolserve;

import java.text.NumberFormat;
import java.util.*;

/** Small helpers shared by all pages. */
public final class U {
    private U() {}
    public static String e(Object v) {
        if (v == null) return "";
        String s = v.toString(); StringBuilder b = new StringBuilder(s.length() + 8);
        for (char c : s.toCharArray()) switch (c) { case '&' -> b.append("&amp;"); case '<' -> b.append("&lt;"); case '>' -> b.append("&gt;"); case '"' -> b.append("&quot;"); case '\'' -> b.append("&#039;"); default -> b.append(c); }
        return b.toString();
    }
    public static String label(String s) {
        if (s == null || s.isEmpty()) return "";
        StringBuilder b = new StringBuilder();
        for (String w : s.split("_")) { if (b.length() > 0) b.append(' '); b.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1)); }
        return b.toString();
    }
    public static String money(double n) { NumberFormat f = NumberFormat.getNumberInstance(Locale.US); f.setMinimumFractionDigits(2); f.setMaximumFractionDigits(2); return "₱" + f.format(n); }
    public static String money(String n) { return money(d(n)); }
    public static int i(String s) { try { return s == null || s.isBlank() ? 0 : Integer.parseInt(s.trim()); } catch (NumberFormatException ex) { return 0; } }
    public static double d(String s) { try { return s == null || s.isBlank() ? 0 : Double.parseDouble(s.trim()); } catch (NumberFormatException ex) { return 0; } }
    public static double round2(double v) { return Math.round(v * 100.0) / 100.0; }
    public static String reqno(Object id) { return String.format("REQ-%05d", i(String.valueOf(id))); }
    public static String jobno(Object id) { return String.format("JO-%05d", i(String.valueOf(id))); }
    public static String badge(String s) {
        String c = switch (s == null ? "" : s) {
            case "job_created", "completed", "received", "active" -> "b-ok";
            case "pending", "open" -> "b-warn";
            case "in_progress" -> "b-prog";
            case "closed" -> "b-done";
            case "cancelled", "inactive" -> "b-bad";
            default -> "b-info";
        };
        return "<span class=\"badge " + c + "\">" + e(label(s)) + "</span>";
    }
    public static boolean validPhone(String p) { return p != null && p.matches("[0-9+\\-\\s]{7,15}"); }
    public static Map<String, String> m(String... kv) { Map<String, String> r = new HashMap<>(); for (int i = 0; i < kv.length; i += 2) r.put(kv[i], kv[i + 1]); return r; }
    public static String now() { return java.time.LocalDateTime.now().withNano(0).toString().replace('T', ' '); }
    public static String today() { return java.time.LocalDate.now().toString(); }
    public static String opt(String value, String shown, String selected) { return "<option value=\"" + e(value) + "\"" + (value.equals(selected) ? " selected" : "") + ">" + e(shown) + "</option>"; }
    public static String opts(String[] values, String selected) { StringBuilder b = new StringBuilder(); for (String v : values) b.append(opt(v, label(v), selected)); return b.toString(); }
    /** HTML table; cells are raw HTML (escape user data with e()). */
    public static String table(String[] heads, List<String[]> rows, String empty) {
        StringBuilder b = new StringBuilder("<div class=\"tw\"><table><tr>");
        for (String h : heads) b.append("<th").append(h.startsWith(">") ? " class=\"right\">" + h.substring(1) : ">" + h).append("</th>");
        b.append("</tr>");
        for (String[] r : rows) { b.append("<tr").append(r.length > heads.length ? " class=\"low\"" : "").append(">"); for (int k = 0; k < heads.length; k++) b.append("<td").append(heads[k].startsWith(">") ? " class=\"right\"" : "").append(">").append(r[k]).append("</td>"); b.append("</tr>"); }
        if (rows.isEmpty()) b.append("<tr><td colspan=\"").append(heads.length).append("\" class=\"muted\">").append(empty).append("</td></tr>");
        return b.append("</table></div>").toString();
    }
    public static String substr10(String s) { return s == null ? "" : s.length() > 10 ? s.substring(0, 10) : s; }
    public static String hhmm(String s) { return s == null ? "" : s.length() > 5 ? s.substring(0, 5) : s; }
}
