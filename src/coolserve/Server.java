package coolserve;

import com.sun.net.httpserver.*;
import java.io.*;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.SecureRandom;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

import static coolserve.U.*;

/** Web server, sessions, routing. Uses only the JDK (com.sun.net.httpserver). */
public final class Server {
    public static Store db;
    public static Path webDir;
    static final int SESSION_MINUTES = 30, MAX_ATTEMPTS = 5, JOB_HOURS = 2;
    static final String BUSINESS = "3MI Airconditioning System Services", ADDRESS = "041 National Highway, San Antonio, San Pascual, Batangas";
    static final Map<String, Session> sessions = new ConcurrentHashMap<>();
    static final Map<String, Handler> routes = new HashMap<>();
    static final Set<String> OPEN = Set.of("auth/login", "auth/logout", "online/form", "online/submit", "online/done");
    static final SecureRandom RNG = new SecureRandom();

    interface Handler { void run(Ctx c) throws Exception; }
    static final class Session { Map<String, String> user; long last = System.currentTimeMillis(); String csrf = hex(16); List<String[]> flash = new ArrayList<>(); }
    static final class Redirect extends RuntimeException { final String loc; Redirect(String l) { super(null, null, false, false); loc = l; } }
    static final class Done extends RuntimeException { Done() { super(null, null, false, false); } }

    static String hex(int n) { byte[] b = new byte[n]; RNG.nextBytes(b); StringBuilder s = new StringBuilder(); for (byte x : b) s.append(String.format("%02x", x)); return s.toString(); }

    public static void main(String[] args) throws Exception {
        int port = args.length > 0 ? Integer.parseInt(args[0]) : 8080;
        Path base = Paths.get(System.getProperty("coolserve.home", ".")).toAbsolutePath().normalize();
        webDir = base.resolve("web");
        String dataFile = System.getProperty("coolserve.data", base.resolve("data").resolve("coolserve.db").toString());
        db = new Store(Paths.get(dataFile));
        if (db.isEmpty()) { Seed.run(db); db.save(); System.out.println("First run: sample data created."); }
        Pages.register(); Pages2.register();
        HttpServer s = HttpServer.create(new InetSocketAddress(java.net.InetAddress.getLoopbackAddress(), port), 0);
        s.createContext("/", Server::handle); s.setExecutor(java.util.concurrent.Executors.newFixedThreadPool(8)); s.start();
        System.out.println("CoolServe is running. Open http://localhost:" + port + "  (press Ctrl+C to stop)");
    }

    static void handle(HttpExchange ex) throws IOException {
        try {
            String path = ex.getRequestURI().getPath();
            if (path.startsWith("/assets/")) { serveStatic(ex, path); return; }
            Ctx c = new Ctx(ex);
            try { dispatch(c); }
            catch (Redirect r) { c.status = 302; c.location = r.loc; }
            catch (Done d) { /* response already prepared */ }
            catch (Exception e) {
                e.printStackTrace(); c.status = 500; c.flash.clear();
                c.html = Pages.layoutMain(c, "<h1>Notice</h1><div class=\"flash f-bad\">Something went wrong. Please go back and try again.</div>");
                if (c.session.user == null) c.html = Pages.bare(c, "<div class=\"flash f-bad\">Something went wrong. Please try again.</div>");
            }
            c.send();
        } catch (Throwable t) { t.printStackTrace(); ex.close(); }
    }

    static void dispatch(Ctx c) throws Exception {
        String r = c.q("r"); if (r.isEmpty()) r = "dashboard/index";
        if (!r.matches("[a-z]+/[a-zA-Z]+")) r = "dashboard/index";
        if (!OPEN.contains(r)) {
            if (c.session.user == null) throw new Redirect(c.url("auth/login"));
            if (System.currentTimeMillis() - c.session.last > SESSION_MINUTES * 60_000L) { Pages.logout(c); c.flash("Session expired. Please log in again.", "warn"); throw new Redirect(c.url("auth/login")); }
            c.session.last = System.currentTimeMillis();
        }
        if (c.isPost() && !c.session.csrf.equals(c.p("_csrf"))) { c.status = 419; c.html = "Session expired. Go back and try again."; throw new Done(); }
        Handler h = routes.get(r);
        if (h == null) { c.status = 404; c.html = "Page not found"; throw new Done(); }
        synchronized (db.lock) { h.run(c); if (c.isPost()) db.save(); }
    }

    static void serveStatic(HttpExchange ex, String path) throws IOException {
        Path f = webDir.resolve(path.substring(1)).normalize();
        if (!f.startsWith(webDir) || !Files.isRegularFile(f)) { ex.sendResponseHeaders(404, -1); ex.close(); return; }
        byte[] b = Files.readAllBytes(f);
        ex.getResponseHeaders().set("Content-Type", path.endsWith(".css") ? "text/css; charset=utf-8" : path.endsWith(".js") ? "application/javascript; charset=utf-8" : "application/octet-stream");
        ex.sendResponseHeaders(200, b.length); ex.getResponseBody().write(b); ex.close();
    }

    /** One request: query, form, session, and the response being built. */
    static final class Ctx {
        final HttpExchange ex; final Map<String, List<String>> query = new HashMap<>(), form = new HashMap<>(); Session session; String sid; boolean newSession;
        int status = 200; String html = ""; String location; String contentType = "text/html; charset=utf-8"; Map<String, String> extraHeaders = new HashMap<>();
        List<String[]> flash; 

        Ctx(HttpExchange ex) throws IOException {
            this.ex = ex; parse(ex.getRequestURI().getRawQuery(), query);
            if (isPost()) parse(new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8), form);
            String ck = ex.getRequestHeaders().getFirst("Cookie");
            if (ck != null) for (String part : ck.split(";")) { String[] kv = part.trim().split("=", 2); if (kv.length == 2 && kv[0].equals("CSID")) sid = kv[1]; }
            session = sid == null ? null : sessions.get(sid);
            if (session == null) { sid = hex(20); session = new Session(); sessions.put(sid, session); newSession = true; }
            flash = session.flash;
        }
        static void parse(String s, Map<String, List<String>> into) {
            if (s == null || s.isEmpty()) return;
            for (String pair : s.split("&")) { String[] kv = pair.split("=", 2); String k = URLDecoder.decode(kv[0], StandardCharsets.UTF_8), v = kv.length > 1 ? URLDecoder.decode(kv[1], StandardCharsets.UTF_8) : ""; into.computeIfAbsent(k, x -> new ArrayList<>()).add(v); }
        }
        boolean isPost() { return ex.getRequestMethod().equals("POST"); }
        String q(String k) { List<String> l = query.get(k); return l == null || l.isEmpty() ? "" : l.get(0).trim(); }
        String p(String k) { List<String> l = form.get(k); return l == null || l.isEmpty() ? "" : l.get(0).trim(); }
        List<String> ps(String k) { List<String> l = form.get(k); return l == null ? List.of() : l; }
        String url(String r, String... kv) { StringBuilder b = new StringBuilder("index.php?r=").append(r); for (int i = 0; i < kv.length; i += 2) b.append('&').append(kv[i]).append('=').append(java.net.URLEncoder.encode(kv[i + 1], StandardCharsets.UTF_8)); return b.toString(); }
        Redirect go(String r, String... kv) { return new Redirect(url(r, kv)); }
        void flash(String msg, String type) { session.flash.add(new String[]{type, msg}); }
        void flash(String msg) { flash(msg, "ok"); }
        Map<String, String> user() { return session.user; }
        int uid() { return session.user == null ? 0 : i(session.user.get("user_id")); }
        String role() { return session.user == null ? "" : session.user.get("role"); }
        boolean is(String... roles) { for (String r : roles) if (r.equals(role())) return true; return false; }
        void need(String... roles) { if (!is(roles)) { status = 403; html = Pages.layoutMain(this, "<h1>Notice</h1><div class=\"flash f-bad\">You do not have access to this page.</div>"); throw new Done(); } }
        String csrf() { return "<input type=\"hidden\" name=\"_csrf\" value=\"" + session.csrf + "\">"; }
        void page(String content) { html = Pages.layoutMain(this, content); }
        void bare(String content) { html = Pages.bare(this, content); }
        void send() throws IOException {
            if (newSession) ex.getResponseHeaders().add("Set-Cookie", "CSID=" + sid + "; Path=/; HttpOnly; SameSite=Lax");
            Headers h = ex.getResponseHeaders(); h.set("Content-Type", contentType); h.set("X-Frame-Options", "DENY"); h.set("X-Content-Type-Options", "nosniff");
            for (Map.Entry<String, String> en : extraHeaders.entrySet()) h.set(en.getKey(), en.getValue());
            if (location != null) h.set("Location", location);
            byte[] b = html.getBytes(StandardCharsets.UTF_8);
            ex.sendResponseHeaders(status, location != null ? -1 : b.length);
            if (location == null) ex.getResponseBody().write(b);
            ex.close();
        }
    }
}
