package coolserve;

import java.util.*;

import coolserve.Server.Ctx;

import static coolserve.Server.db;
import static coolserve.U.*;

/** Layout, log-in, dashboard, users, audit log, customers, service requests and the public online form. */
final class Pages {
    static final String[] ROLES = {"owner", "cs_coordinator", "accountant", "technician"};
    static final String[] CHANNELS = {"walk_in", "phone", "facebook", "online"}, TYPES = {"installation", "cleaning", "repair", "maintenance", "unit_purchase"}, CTYPES = {"residential", "commercial", "industrial"};

    static void register() {
        var r = Server.routes;
        r.put("auth/login", Pages::login); r.put("auth/logout", c -> { logout(c); c.flash("You have logged out."); throw c.go("auth/login"); });
        r.put("dashboard/index", Pages::dashboard);
        r.put("users/index", Pages::usersIndex); r.put("users/form", Pages::userForm); r.put("users/save", Pages::userSave); r.put("users/unlock", Pages::userUnlock);
        r.put("audit/index", Pages::audit);
        r.put("customers/index", Pages::custIndex); r.put("customers/form", Pages::custForm); r.put("customers/save", Pages::custSave); r.put("customers/profile", Pages::custProfile); r.put("customers/unitSave", Pages::unitSave);
        r.put("requests/index", Pages::reqIndex); r.put("requests/form", Pages::reqForm); r.put("requests/save", Pages::reqSave);
        r.put("online/form", c -> c.html = mobile(c, onlineForm(c, Map.of()))); r.put("online/submit", Pages::onlineSubmit); r.put("online/done", Pages::onlineDone);
    }
    static void logout(Ctx c) {
        if (c.session.user != null) Logic.audit(c.uid(), "logout", "users");
        Server.sessions.remove(c.sid); c.sid = Server.hex(20); c.session = new Server.Session(); Server.sessions.put(c.sid, c.session); c.newSession = true; c.flash = c.session.flash;
    }

    // ------------------------------------------------------------ layout
    static String flashHtml(Ctx c) {
        StringBuilder b = new StringBuilder(); for (String[] f : new ArrayList<>(c.session.flash)) b.append("<div class=\"flash f-").append(e(f[0])).append("\">").append(e(f[1])).append("</div>"); c.session.flash.clear(); return b.toString();
    }
    static String head() { return "<!doctype html><html lang=\"en\"><head><meta charset=\"utf-8\"><meta name=\"viewport\" content=\"width=device-width,initial-scale=1\"><title>CoolServe</title><link rel=\"stylesheet\" href=\"assets/style.css\"></head>"; }
    static String foot() { return "<script src=\"assets/app.js\"></script></body></html>"; }
    /** Splits the first <h1> out of the page so it can be shown in the top bar (as in the mockups). */
    static String[] splitTitle(String content) {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("<h1>(.*?)</h1>", java.util.regex.Pattern.DOTALL).matcher(content);
        if (m.find()) return new String[]{m.group(1), content.substring(0, m.start()) + content.substring(m.end())};
        return new String[]{"", content};
    }
    static String layoutMain(Ctx c, String content) {
        String role = c.role(), cur = c.q("r").isEmpty() ? "dashboard/index" : c.q("r"); Map<String, String> u = c.user();
        String[] t = splitTitle(content); String title = t[0], body = t[1];
        if (role.equals("technician")) {      // mobile layout for technicians (SAD 6.4.5)
            return head() + "<body class=\"tech\"><div class=\"mob\"><div class=\"mtop\"><span>CoolServe · " + (title.isEmpty() ? "My Jobs" : title.replaceAll("<[^>]*>", "")) + "</span><a href=\"" + c.url("auth/logout") + "\">Log out</a></div><div class=\"mbody\">"
                    + flashHtml(c) + body + "</div></div>" + foot();
        }
        String[][] nav = {{"dashboard/index", "Dashboard", "owner,cs_coordinator,accountant"}, {"requests/index", "Service Requests", "owner,cs_coordinator"}, {"jobs/index", "Job Orders and Schedule", "owner,cs_coordinator"},
                {"customers/index", "Customers and Units", "owner,cs_coordinator,accountant"}, {"sales/index", "Sales and Payments", "owner,accountant"}, {"inventory/index", "Inventory", "owner,cs_coordinator,accountant"}, {"reports/index", "Reports", "owner,accountant"}, {"users/index", "User Accounts", "owner"}, {"audit/index", "Audit Log", "owner"}};
        StringBuilder b = new StringBuilder(head() + "<body><div class=\"app\"><aside class=\"side\" id=\"side\"><div class=\"brand\">CoolServe</div><div class=\"brand-sub\">" + e(Server.BUSINESS) + "</div><nav>");
        for (String[] n : nav) if (Arrays.asList(n[2].split(",")).contains(role)) b.append("<a href=\"").append(c.url(n[0])).append("\" class=\"").append(cur.split("/")[0].equals(n[0].split("/")[0]) ? "on" : "").append("\">").append(n[1]).append("</a>");
        b.append("</nav></aside><div class=\"main\"><div class=\"top\"><div class=\"inl\"><button class=\"burger\" onclick=\"document.getElementById('side').classList.toggle('open')\">☰</button><h1>").append(title.isEmpty() ? "CoolServe" : title).append("</h1></div><div class=\"user\">")
                .append(e(u == null ? "" : u.get("full_name"))).append(" (").append(e(label(role))).append(") &nbsp;|&nbsp; <a href=\"").append(c.url("auth/logout")).append("\">Log out</a></div></div><div class=\"content\">").append(flashHtml(c)).append(body).append("</div></div></div>").append(foot());
        return b.toString();
    }
    static String bare(Ctx c, String content) { return head() + "<body class=\"bare\"><div class=\"centerbox\">" + flashHtml(c) + content + "</div>" + foot(); }
    /** Phone-style page for the public online form and its confirmation (SAD 6.4.6). */
    static String mobile(Ctx c, String content) {
        return head() + "<body class=\"bare\"><div class=\"mob\"><div class=\"mtop\">" + e(Server.BUSINESS) + "</div><div class=\"mbody\">" + flashHtml(c) + content + "</div></div>" + foot();
    }

    // ------------------------------------------------------------ auth
    static void login(Ctx c) {
        if (c.user() != null) throw c.go(c.is("technician") ? "jobs/mine" : "dashboard/index");
        String err = "";
        if (c.isPost()) { err = Logic.login(c, c.p("username"), c.form.containsKey("password") ? c.form.get("password").get(0) : ""); if (err.isEmpty()) throw c.go(c.is("technician") ? "jobs/mine" : "dashboard/index"); }
        c.bare("<div class=\"card\"><div class=\"logo-big\">CoolServe</div><div class=\"muted\" style=\"margin-bottom:8px\">" + e(Server.BUSINESS) + "</div>" + (err.isEmpty() ? "" : "<div class=\"flash f-bad\">" + e(err) + "</div>")
                + "<form method=\"post\" autocomplete=\"off\">" + c.csrf() + "<label>Username</label><input name=\"username\" required autofocus><label>Password</label><input name=\"password\" type=\"password\" required><p><button class=\"big\">Log In</button></p></form>"
                + "<p class=\"muted\" style=\"text-align:center\">Forgot your password? Ask the Owner to reset it.<br>Your data is protected under the Data Privacy Act (RA 10173).<br><a href=\"" + c.url("online/form") + "\">Customers: send a service request online</a></p></div>");
    }

    // ------------------------------------------------------------ dashboard
    static void dashboard(Ctx c) {
        c.need("owner", "cs_coordinator", "accountant");
        String today = today(), month = today.substring(0, 7);
        long jobsToday = db.where("job_orders", r -> today.equals(r.get("scheduled_date")) && (r.get("status").equals("scheduled") || r.get("status").equals("in_progress"))).size();
        long pending = db.where("job_orders", r -> r.get("status").equals("pending")).size();
        var low = Logic.lowStock(); double st = 0, sm = 0, unpaid = 0;
        for (var p : db.all("payments")) { if (p.get("payment_date").equals(today)) st += d(p.get("amount")); if (p.get("payment_date").startsWith(month)) sm += d(p.get("amount")); }
        for (var s : db.all("sales")) unpaid += d(s.get("total_amount")) - Logic.paid(s.get("sale_id"));
        StringBuilder b = new StringBuilder("<h1>Dashboard</h1><div class=\"grid\">");
        b.append(kpi(pending + "", "Pending service requests", "warn")).append(kpi(jobsToday + "", "Jobs scheduled today", "")).append(kpi(low.size() + "", "Low-stock items", "bad")).append(kpi(money(st), "Sales today", "ok"))
                .append(kpi(money(sm), "Payments this month", "ok")).append(kpi(money(unpaid), "Unpaid balance", unpaid > 0 ? "warn" : "ok")).append("</div>");
        // recent requests (left) + low-stock alerts (right)
        List<String[]> rr = new ArrayList<>(); var reqs = new ArrayList<>(db.all("service_requests")); Collections.reverse(reqs);
        for (var r : reqs.subList(0, Math.min(5, reqs.size()))) { var j = db.one("job_orders", z -> z.get("request_id").equals(r.get("request_id")));
            rr.add(new String[]{reqno(r.get("request_id")), e(db.byId("customers", r.get("customer_id")).get("name")), e(label(r.get("service_type"))), e(label(r.get("channel"))), j == null ? "" : badge(j.get("status"))}); }
        b.append("<div class=\"two\"><div class=\"card\"><h2>Recent service requests</h2>").append(table(new String[]{"No.", "Customer", "Service", "Channel", "Status"}, rr, "No requests yet.")).append("</div><div class=\"card\"><h2>Low-stock alerts</h2>");
        if (low.isEmpty()) b.append("<div class=\"alert g\">All items are above their reorder level.</div>");
        for (var i : low) b.append("<div class=\"alert ").append(i(i.get("qty_on_hand")) < i(i.get("reorder_level")) ? "b" : "w").append("\"><b>").append(e(i.get("item_name"))).append("</b><br>On hand ").append(i.get("qty_on_hand")).append(" · Reorder at ").append(i.get("reorder_level")).append("</div>");
        if (c.is("owner", "accountant")) b.append("<p><a class=\"btn sec\" href=\"").append(c.url("inventory/purchase")).append("\">Create Purchase Request</a></p>");
        b.append("</div></div>");
        // today's schedule
        List<String[]> up = new ArrayList<>(); var jobs = db.where("job_orders", r -> today.equals(r.get("scheduled_date")) && !r.get("status").equals("cancelled")); jobs.sort(Comparator.comparing(r -> r.get("scheduled_time")));
        for (var j : jobs) { var f = Logic.jobFull(i(j.get("job_id"))); up.add(new String[]{e(hhmm(j.get("scheduled_time"))), e(f.get("customer_name")), "<a href=\"" + c.url("jobs/view", "id", j.get("job_id")) + "\">" + e(label(f.get("service_type"))) + "</a>", e(String.join(", ", Logic.techNames(i(j.get("job_id"))))), badge(j.get("status"))}); }
        b.append("<div class=\"card\"><h2>Today's schedule</h2>").append(table(new String[]{"Time", "Customer", "Job", "Technician", "Status"}, up, "No jobs scheduled today.")).append("</div>");
        var pend = db.where("job_orders", r -> r.get("status").equals("pending"));
        if (!pend.isEmpty() && c.is("owner", "cs_coordinator")) { List<String[]> w = new ArrayList<>();
            for (var j : pend.subList(0, Math.min(8, pend.size()))) { var f = Logic.jobFull(i(j.get("job_id"))); w.add(new String[]{jobno(j.get("job_id")), e(f.get("customer_name")), e(label(f.get("service_type"))), e(f.get("requested_at")), "<a class=\"btn sm\" href=\"" + c.url("jobs/view", "id", j.get("job_id")) + "\">Schedule</a>"}); }
            b.append("<div class=\"card\"><h2>Waiting for a schedule</h2>").append(table(new String[]{"Job", "Customer", "Service", "Requested", ""}, w, "")).append("</div>"); }
        c.page(b.toString());
    }
    static String kpi(String v, String l, String cls) { return "<div class=\"kpi " + cls + "\"><b>" + e(v) + "</b>" + e(l) + "</div>"; }

    // ------------------------------------------------------------ users (FR-02)
    static void usersIndex(Ctx c) {
        c.need("owner"); var us = new ArrayList<>(db.all("users")); us.sort(Comparator.comparing((HashMap<String, String> r) -> r.get("role")).thenComparing(r -> r.get("full_name")));
        List<String[]> rows = new ArrayList<>();
        for (var u : us) {
            boolean locked = i(u.get("failed_attempts")) >= Server.MAX_ATTEMPTS;
            rows.add(new String[]{e(u.get("full_name")), e(u.get("username")), e(label(u.get("role"))), badge(u.get("status")) + (locked ? " <span class=\"badge b-bad\">Locked</span>" : ""),
                    "<div class=\"inl\"><a class=\"btn sm sec\" href=\"" + c.url("users/form", "id", u.get("user_id")) + "\">Edit</a>" + (locked ? "<form method=\"post\" action=\"" + c.url("users/unlock") + "\">" + c.csrf() + "<input type=\"hidden\" name=\"id\" value=\"" + u.get("user_id") + "\"><button class=\"sm\">Unlock</button></form>" : "") + "</div>"});
        }
        c.page("<h1>Users</h1><p><a class=\"btn\" href=\"" + c.url("users/form") + "\">Add user</a></p>" + table(new String[]{"Name", "Username", "Role", "Status", ""}, rows, ""));
    }
    static void userForm(Ctx c) {
        c.need("owner"); int id = i(c.q("id")); var u = id > 0 ? db.byId("users", id) : null; if (u == null) u = new HashMap<>(m("user_id", "0", "full_name", "", "username", "", "role", "technician", "status", "active"));
        c.page("<h1>" + (id > 0 ? "Edit user" : "Add user") + "</h1><form method=\"post\" action=\"" + c.url("users/save") + "\" class=\"card\" autocomplete=\"off\">" + c.csrf() + "<input type=\"hidden\" name=\"user_id\" value=\"" + u.get("user_id") + "\">"
                + "<div class=\"row\"><div><label>Full name</label><input name=\"full_name\" value=\"" + e(u.get("full_name")) + "\" required></div><div><label>Username</label><input name=\"username\" value=\"" + e(u.get("username")) + "\" required></div></div>"
                + "<div class=\"row\"><div><label>Role</label><select name=\"role\">" + opts(ROLES, u.get("role")) + "</select></div><div><label>Status</label><select name=\"status\">" + opts(new String[]{"active", "inactive"}, u.get("status")) + "</select></div></div>"
                + "<label>Password " + (id > 0 ? "(leave blank to keep the current one)" : "") + "</label><input name=\"password\" type=\"password\" " + (id > 0 ? "" : "required") + "><p><button>Save</button> <a class=\"btn sec\" href=\"" + c.url("users/index") + "\">Cancel</a></p></form>");
    }
    static void userSave(Ctx c) {
        c.need("owner"); int id = i(c.p("user_id")); String name = c.p("full_name"), un = c.p("username"), role = c.p("role"), st = c.p("status"), pw = c.form.containsKey("password") ? c.form.get("password").get(0) : "";
        List<String> err = new ArrayList<>();
        if (name.isEmpty() || !un.matches("[a-zA-Z0-9_.]{3,30}")) err.add("Name and a username (3 to 30 letters, digits, . or _) are required.");
        if (!Arrays.asList(ROLES).contains(role) || !List.of("active", "inactive").contains(st)) err.add("Invalid role or status.");
        if (db.one("users", r -> r.get("username").equals(un) && i(r.get("user_id")) != id) != null) err.add("That username is already used.");
        if ((id == 0 || !pw.isEmpty()) && !pw.matches("^(?=.*[A-Za-z])(?=.*\\d).{8,}$")) err.add("Password must be at least 8 characters with a letter and a digit.");
        if (id == c.uid() && (!role.equals("owner") || !st.equals("active"))) err.add("You cannot remove your own Owner access.");
        if (!err.isEmpty()) { for (String x : err) c.flash(x, "bad"); throw id > 0 ? c.go("users/form", "id", "" + id) : c.go("users/form"); }
        if (id > 0) { db.update("users", id, "full_name", name, "username", un, "role", role, "status", st); if (!pw.isEmpty()) db.update("users", id, "password_hash", Logic.hash(pw), "failed_attempts", "0"); Logic.audit(c.uid(), "update user", "users"); }
        else { db.insert("users", m("full_name", name, "username", un, "role", role, "status", st, "password_hash", Logic.hash(pw), "failed_attempts", "0")); Logic.audit(c.uid(), "create user", "users"); }
        c.flash("User saved."); throw c.go("users/index");
    }
    static void userUnlock(Ctx c) { c.need("owner"); db.update("users", c.p("id"), "failed_attempts", "0"); Logic.audit(c.uid(), "unlock user", "users"); c.flash("Account unlocked."); throw c.go("users/index"); }

    static void audit(Ctx c) {
        c.need("owner"); var rows = new ArrayList<>(db.all("audit_logs")); Collections.reverse(rows); List<String[]> o = new ArrayList<>();
        for (var r : rows.subList(0, Math.min(300, rows.size()))) o.add(new String[]{e(r.get("logged_at")), e(db.byId("users", r.get("user_id")).get("full_name")), e(r.get("action")), e(r.get("table_name"))});
        c.page("<h1>Audit log</h1><p class=\"muted\">Latest 300 actions.</p>" + table(new String[]{"When", "User", "Action", "Table"}, o, "No actions yet."));
    }

    // ------------------------------------------------------------ customers (FR-03, FR-14)
    static void custIndex(Ctx c) {
        c.need("owner", "cs_coordinator", "accountant"); String q = c.q("q"), ql = q.toLowerCase();
        var rows = db.where("customers", r -> q.isEmpty() || r.get("name").toLowerCase().contains(ql) || r.get("contact_no").contains(q) || r.get("address").toLowerCase().contains(ql));
        rows.sort(Comparator.comparing(r -> r.get("name"))); List<String[]> o = new ArrayList<>();
        for (var r : rows.subList(0, Math.min(200, rows.size()))) o.add(new String[]{"<a href=\"" + c.url("customers/profile", "id", r.get("customer_id")) + "\">" + e(r.get("name")) + "</a>", e(label(r.get("customer_type"))), e(r.get("contact_no")), e(r.get("address"))});
        c.page("<h1>Customers</h1><form class=\"inl noprint\" method=\"get\"><input type=\"hidden\" name=\"r\" value=\"customers/index\"><input name=\"q\" value=\"" + e(q) + "\" placeholder=\"Search name, contact, address\"><button>Search</button>"
                + (c.is("owner", "cs_coordinator") ? "<a class=\"btn sec\" href=\"" + c.url("customers/form") + "\">Add customer</a>" : "") + "</form><div style=\"margin-top:12px\">" + table(new String[]{"Name", "Type", "Contact", "Address"}, o, "No customers found.") + "</div>");
    }
    static void custForm(Ctx c) {
        c.need("owner", "cs_coordinator", "accountant"); int id = i(c.q("id")); var x = id > 0 ? db.byId("customers", id) : null; if (x == null) x = new HashMap<>(m("customer_id", "0", "name", "", "customer_type", "residential", "contact_no", "", "address", ""));
        c.page("<h1>" + (id > 0 ? "Edit customer" : "Add customer") + "</h1><form method=\"post\" action=\"" + c.url("customers/save") + "\" class=\"card\">" + c.csrf() + "<input type=\"hidden\" name=\"customer_id\" value=\"" + x.get("customer_id") + "\">"
                + "<div class=\"row\"><div><label>Name</label><input name=\"name\" value=\"" + e(x.get("name")) + "\" required></div><div><label>Customer type</label><select name=\"customer_type\">" + opts(CTYPES, x.get("customer_type")) + "</select></div></div>"
                + "<div class=\"row\"><div><label>Contact number</label><input name=\"contact_no\" value=\"" + e(x.get("contact_no")) + "\" required></div><div><label>Address</label><input name=\"address\" value=\"" + e(x.get("address")) + "\" required></div></div>"
                + "<p><button>Save</button> <a class=\"btn sec\" href=\"" + c.url("customers/index") + "\">Cancel</a></p></form>");
    }
    static void custSave(Ctx c) {
        c.need("owner", "cs_coordinator"); int id = i(c.p("customer_id")); String name = c.p("name"), type = c.p("customer_type"), contact = c.p("contact_no"), addr = c.p("address");
        String err = Logic.validateCustomer(name, type, contact, addr);
        if (!err.isEmpty()) { c.flash(err, "bad"); throw id > 0 ? c.go("customers/form", "id", "" + id) : c.go("customers/form"); }
        if (id > 0) { db.update("customers", id, "name", name, "customer_type", type, "contact_no", contact, "address", addr); Logic.audit(c.uid(), "update customer", "customers"); }
        else { id = db.insert("customers", m("name", name, "customer_type", type, "contact_no", contact, "address", addr, "created_at", now())); Logic.audit(c.uid(), "create customer", "customers"); }
        c.flash("Customer saved."); throw c.go("customers/profile", "id", "" + id);
    }
    static void custProfile(Ctx c) {
        c.need("owner", "cs_coordinator", "accountant"); int id = i(c.q("id")); var x = db.byId("customers", id);
        if (x == null) { c.flash("Customer not found.", "bad"); throw c.go("customers/index"); }
        boolean edit = c.is("owner", "cs_coordinator"); StringBuilder b = new StringBuilder("<h1>" + e(x.get("name")) + " <small>" + badge(x.get("customer_type")) + "</small></h1><div class=\"card\"><p><b>Contact:</b> " + e(x.get("contact_no")) + " &nbsp; <b>Address:</b> " + e(x.get("address")) + "</p>");
        if (edit) b.append("<a class=\"btn sm sec\" href=\"").append(c.url("customers/form", "id", "" + id)).append("\">Edit</a> <a class=\"btn sm\" href=\"").append(c.url("requests/form", "contact", x.get("contact_no"))).append("\">New service request</a>");
        b.append("</div><div class=\"card\"><h2>Aircon units</h2>");
        List<String[]> ur = new ArrayList<>(); for (var u : db.where("customer_units", r -> r.get("customer_id").equals("" + id))) ur.add(new String[]{e(u.get("brand")), e(u.get("model")), e(u.get("unit_type")), e(u.get("install_date"))});
        b.append(table(new String[]{"Brand", "Model", "Type", "Installed"}, ur, "No units yet."));
        if (edit) b.append("<form method=\"post\" action=\"").append(c.url("customers/unitSave")).append("\" class=\"inl noprint\" style=\"margin-top:10px\">").append(c.csrf()).append("<input type=\"hidden\" name=\"customer_id\" value=\"").append(id).append("\"><input name=\"brand\" placeholder=\"Brand\" required><input name=\"model\" placeholder=\"Model\"><input name=\"unit_type\" placeholder=\"Type (Window, Split)\" required><input type=\"date\" name=\"install_date\"><button class=\"sm\">Add unit</button></form>");
        b.append("</div><div class=\"card\"><h2>Service history</h2>");
        List<String[]> hr = new ArrayList<>();
        var reqs = db.where("service_requests", r -> r.get("customer_id").equals("" + id)); Collections.reverse(reqs);
        for (var r : reqs) { var j = db.one("job_orders", z -> z.get("request_id").equals(r.get("request_id"))); if (j == null) continue;
            hr.add(new String[]{c.is("accountant") ? jobno(j.get("job_id")) : "<a href=\"" + c.url("jobs/view", "id", j.get("job_id")) + "\">" + jobno(j.get("job_id")) + "</a>", e(label(r.get("service_type"))), e(r.get("concern")), e(j.get("scheduled_date")), badge(j.get("status")), e(j.get("findings"))}); }
        b.append(table(new String[]{"Job", "Service", "Concern", "Date", "Status", "Findings"}, hr, "No service history.")).append("</div><div class=\"card\"><h2>Purchases and payments</h2>");
        List<String[]> sr = new ArrayList<>(); var sales = db.where("sales", r -> r.get("customer_id").equals("" + id)); Collections.reverse(sales);
        for (var s : sales) sr.add(new String[]{c.is("owner", "accountant") ? "<a href=\"" + c.url("sales/view", "id", s.get("sale_id")) + "\">#" + s.get("sale_id") + "</a>" : "#" + s.get("sale_id"), e(s.get("sale_date")), e(label(s.get("sale_type"))), money(s.get("total_amount")), money(Logic.paid(s.get("sale_id")))});
        b.append(table(new String[]{"Sale", "Date", "Type", "Total", "Paid"}, sr, "No purchases yet.")).append("</div>");
        c.page(b.toString());
    }
    static void unitSave(Ctx c) {
        c.need("owner", "cs_coordinator"); String cid = c.p("customer_id");
        if (c.p("brand").isEmpty() || c.p("unit_type").isEmpty()) { c.flash("Brand and unit type are required.", "bad"); throw c.go("customers/profile", "id", cid); }
        db.insert("customer_units", m("customer_id", cid, "brand", c.p("brand"), "model", c.p("model"), "unit_type", c.p("unit_type"), "install_date", c.p("install_date")));
        Logic.audit(c.uid(), "add unit", "customer_units"); c.flash("Unit added."); throw c.go("customers/profile", "id", cid);
    }

    // ------------------------------------------------------------ service requests (FR-04, FR-05)
    static void reqIndex(Ctx c) {
        c.need("owner", "cs_coordinator"); String st = c.q("status"); var rows = new ArrayList<>(db.all("service_requests")); Collections.reverse(rows); List<String[]> o = new ArrayList<>();
        for (var r : rows) { var j = db.one("job_orders", z -> z.get("request_id").equals(r.get("request_id"))); if (!st.isEmpty() && (j == null || !j.get("status").equals(st))) continue; if (o.size() >= 200) break; var cu = db.byId("customers", r.get("customer_id"));
            o.add(new String[]{reqno(r.get("request_id")), e(r.get("created_at")), "<a href=\"" + c.url("customers/profile", "id", r.get("customer_id")) + "\">" + e(cu.get("name")) + "</a><br><small>" + e(cu.get("contact_no")) + "</small>", e(label(r.get("channel"))), e(label(r.get("service_type"))), e(r.get("concern")),
                    j == null ? "" : "<a href=\"" + c.url("jobs/view", "id", j.get("job_id")) + "\">" + jobno(j.get("job_id")) + "</a> " + badge(j.get("status"))}); }
        StringBuilder so = new StringBuilder("<option value=\"\">All statuses</option>"); for (String s : Jobs.STATUS) so.append(opt(s, label(s), st));
        c.page("<h1>Service requests</h1><form class=\"inl noprint\" method=\"get\"><input type=\"hidden\" name=\"r\" value=\"requests/index\"><select name=\"status\" onchange=\"this.form.submit()\">" + so + "</select><a class=\"btn\" href=\"" + c.url("requests/form") + "\">New request</a></form><div style=\"margin-top:12px\">"
                + table(new String[]{"Request", "Date", "Customer", "Channel", "Service", "Concern", "Job"}, o, "No requests.") + "</div>");
    }
    static void reqForm(Ctx c) {
        c.need("owner", "cs_coordinator"); String contact = c.q("contact"); var x = contact.isEmpty() ? null : Logic.customerByContact(contact);
        c.page("<h1>New service request</h1>" + (x != null ? "<div class=\"flash f-ok\">Existing customer found: <b>" + e(x.get("name")) + "</b>. The request will be added to this record.</div>" : "")
                + "<form method=\"post\" action=\"" + c.url("requests/save") + "\" class=\"card\">" + c.csrf() + "<h2>Customer</h2><div class=\"row\"><div><label>Contact number</label><input name=\"contact_no\" value=\"" + e(x != null ? x.get("contact_no") : contact) + "\" required></div><div><label>Name</label><input name=\"name\" value=\"" + e(x != null ? x.get("name") : "") + "\" required></div></div>"
                + "<div class=\"row\"><div><label>Address</label><input name=\"address\" value=\"" + e(x != null ? x.get("address") : "") + "\" required></div><div><label>Customer type</label><select name=\"customer_type\">" + opts(CTYPES, x != null ? x.get("customer_type") : "") + "</select></div></div>"
                + "<h2>Request</h2><div class=\"row\"><div><label>Channel</label><select name=\"channel\">" + opts(CHANNELS, "") + "</select></div><div><label>Service type</label><select name=\"service_type\">" + opts(TYPES, "") + "</select></div></div>"
                + "<label>Concern / details</label><textarea name=\"concern\" rows=\"3\"></textarea><h2>New aircon unit (optional)</h2><p class=\"muted\">Leave blank if the unit is already listed on the customer record.</p>"
                + "<div class=\"row\"><input name=\"brand\" placeholder=\"Brand\"><input name=\"model\" placeholder=\"Model\"><input name=\"unit_type\" placeholder=\"Type (Window, Split)\"></div><p><button>Save request</button> <a class=\"btn sec\" href=\"" + c.url("requests/index") + "\">Cancel</a></p></form>");
    }
    static void reqSave(Ctx c) {
        c.need("owner", "cs_coordinator"); String err = Logic.validateCustomer(c.p("name"), c.p("customer_type"), c.p("contact_no"), c.p("address"));
        if (!Arrays.asList(CHANNELS).contains(c.p("channel")) || !Arrays.asList(TYPES).contains(c.p("service_type"))) err += " Choose a channel and service type.";
        if (!err.isBlank()) { c.flash(err.trim(), "bad"); throw c.go("requests/form", "contact", c.p("contact_no")); }
        boolean existing = Logic.customerByContact(c.p("contact_no")) != null;
        int[] ids = Logic.createRequest(c.p("name"), c.p("customer_type"), c.p("contact_no"), c.p("address"), c.p("channel"), c.p("service_type"), c.p("concern"), c.p("brand"), c.p("model"), c.p("unit_type"), c.uid());
        Logic.audit(c.uid(), "create request", "service_requests");
        c.flash("Request " + reqno(ids[0]) + " recorded. Job order " + jobno(ids[1]) + " is pending." + (existing ? " Existing customer record was used." : "")); throw c.go("jobs/view", "id", "" + ids[1]);
    }

    // ------------------------------------------------------------ public online form (FR-05, NFR-09)
    static String onlineForm(Ctx c, Map<String, String> o) {
        return "<div style=\"font-size:18px;font-weight:700\">Request a service</div><div class=\"muted\">Installation, cleaning, repair, or buying an aircon. We will contact you to confirm.</div><form method=\"post\" action=\"" + c.url("online/submit") + "\">" + c.csrf()
                + "<div style=\"position:absolute;left:-9999px\"><input name=\"website\" tabindex=\"-1\" autocomplete=\"off\"></div>"
                + "<label>Full name</label><input name=\"name\" value=\"" + e(o.get("name")) + "\" required><label>Mobile number</label><input name=\"contact_no\" value=\"" + e(o.get("contact_no")) + "\" required placeholder=\"09XX XXX XXXX\"><label>Address</label><input name=\"address\" value=\"" + e(o.get("address")) + "\" required>"
                + "<label>Customer type</label><select name=\"customer_type\">" + opts(CTYPES, o.getOrDefault("customer_type", "")) + "</select><label>What do you need?</label><select name=\"service_type\">" + opts(TYPES, o.getOrDefault("service_type", "")) + "</select>"
                + "<label>Tell us the problem</label><textarea name=\"concern\" rows=\"3\">" + e(o.get("concern")) + "</textarea><div class=\"row\"><div><label>Aircon brand (optional)</label><input name=\"brand\" value=\"" + e(o.get("brand")) + "\"></div><div><label>Unit type (optional)</label><input name=\"unit_type\" value=\"" + e(o.get("unit_type")) + "\" placeholder=\"Window, Split\"></div></div>"
                + "<p class=\"notice\"><label style=\"font-weight:normal;margin:0\"><input type=\"checkbox\" name=\"consent\" value=\"1\"> I agree that " + e(Server.BUSINESS) + " may store my name, contact number, and address to handle this request, as explained under the Data Privacy Act of 2012 (RA 10173). My details are used only for this service and are visible only to authorized staff.</label></p><p><button class=\"big\">Submit Request</button></p></form>";
    }
    static void onlineSubmit(Ctx c) {
        if (!c.p("website").isEmpty()) throw c.go("online/form");
        String err = Logic.validateCustomer(c.p("name"), c.p("customer_type"), c.p("contact_no"), c.p("address"));
        if (!Arrays.asList(TYPES).contains(c.p("service_type"))) err += " Choose a service type.";
        if (!c.p("consent").equals("1")) err += " Please accept the privacy notice.";
        if (!err.isBlank()) { c.flash(err.trim(), "bad"); Map<String, String> o = new HashMap<>(); for (var en : c.form.entrySet()) o.put(en.getKey(), en.getValue().get(0)); c.html = mobile(c, onlineForm(c, o)); return; }
        int[] ids = Logic.createRequest(c.p("name"), c.p("customer_type"), c.p("contact_no"), c.p("address"), "online", c.p("service_type"), c.p("concern"), c.p("brand"), "", c.p("unit_type"), 0);
        throw c.go("online/done", "no", reqno(ids[0]));
    }
    static void onlineDone(Ctx c) { c.html = mobile(c, "<div style=\"text-align:center\"><div class=\"ok-circle\">✓</div><div style=\"font-size:20px;font-weight:700\">Request received</div><div class=\"muted\">Your request number is</div><div style=\"font-size:26px;font-weight:700;color:var(--pri)\">" + e(c.q("no").replaceAll("[^A-Z0-9\\-]", "")) + "</div><p class=\"muted\">Please keep this number. Our CS Coordinator will message or call you to confirm the schedule.</p><p><a class=\"btn sec big\" href=\"" + c.url("online/form") + "\">Send Another Request</a></p></div>"); }
}
