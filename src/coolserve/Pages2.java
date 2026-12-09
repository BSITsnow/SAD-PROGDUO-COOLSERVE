package coolserve;

import java.util.*;

import coolserve.Server.Ctx;

import static coolserve.Server.db;
import static coolserve.U.*;

final class Jobs { static final String[] STATUS = {"pending", "scheduled", "in_progress", "completed", "closed", "cancelled"}; }

/** Jobs and scheduling, technician screens, sales and payments, inventory, reports. */
final class Pages2 {
    static final String[] METHODS = {"cash", "gcash", "bank_transfer"}, CATS = {"aircon_unit", "appliance", "material", "service"};
    static final Map<String, Integer> SERVICE_ITEM = Map.of("installation", 8, "cleaning", 9, "repair", 10, "maintenance", 11);

    static void register() {
        var r = Server.routes;
        r.put("jobs/index", Pages2::jobsIndex); r.put("jobs/view", Pages2::jobView); r.put("jobs/schedule", Pages2::jobSchedule); r.put("jobs/cancel", Pages2::jobCancel);
        r.put("jobs/mine", Pages2::jobsMine); r.put("jobs/update", Pages2::jobUpdate); r.put("jobs/start", Pages2::jobStart); r.put("jobs/complete", Pages2::jobComplete);
        r.put("sales/index", Pages2::salesIndex); r.put("sales/form", Pages2::saleForm); r.put("sales/save", Pages2::saleSave); r.put("sales/view", Pages2::saleView); r.put("sales/pay", Pages2::salePay); r.put("sales/receipt", Pages2::receipt);
        r.put("inventory/index", Pages2::invIndex); r.put("inventory/itemForm", Pages2::itemForm); r.put("inventory/itemSave", Pages2::itemSave); r.put("inventory/stock", Pages2::stock); r.put("inventory/movements", Pages2::movements);
        r.put("inventory/purchase", Pages2::purchase); r.put("inventory/prSave", Pages2::prSave); r.put("inventory/prStatus", Pages2::prStatus); r.put("inventory/suppliers", Pages2::suppliers); r.put("inventory/supplierSave", Pages2::supplierSave);
        r.put("reports/index", Pages2::reports); r.put("reports/csv", Pages2::csv);
    }
    static String itemSelect(String name, List<HashMap<String, String>> items, int selected, boolean prices, boolean stockNote) {
        StringBuilder b = new StringBuilder("<select name=\"" + name + "\" style=\"min-width:240px\"><option value=\"\">- " + (prices ? "choose item" : "none") + " -</option>");
        for (var i : items) b.append("<option value=\"").append(i.get("item_id")).append("\" data-price=\"").append(i.get("unit_price")).append("\"").append(i(i.get("item_id")) == selected ? " selected" : "").append(">").append(e(i.get("item_name"))).append(prices ? " — " + money(i.get("unit_price")) : "")
                .append(Logic.isStock(i) && stockNote ? " (stock " + i.get("qty_on_hand") + ")" : "").append("</option>");
        return b.append("</select>").toString();
    }
    static List<HashMap<String, String>> items(boolean materialsOnly) {
        var l = db.where("inventory_items", r -> !materialsOnly || r.get("category").equals("material")); l.sort(Comparator.comparing((HashMap<String, String> r) -> r.get("category")).thenComparing(r -> r.get("item_name"))); return l;
    }

    // ============================================================ jobs
    static void jobsIndex(Ctx c) {
        c.need("owner", "cs_coordinator"); String st = c.q("status"), from = c.q("from"), to = c.q("to");
        var rows = db.where("job_orders", r -> (st.isEmpty() || r.get("status").equals(st)) && (from.isEmpty() || (!r.get("scheduled_date").isEmpty() && r.get("scheduled_date").compareTo(from) >= 0)) && (to.isEmpty() || (!r.get("scheduled_date").isEmpty() && r.get("scheduled_date").compareTo(to) <= 0)));
        rows.sort(Comparator.comparing((HashMap<String, String> r) -> r.get("scheduled_date").isEmpty() ? 0 : 1).thenComparing(r -> r.get("scheduled_date")).thenComparing(r -> r.get("scheduled_time")));
        List<String[]> o = new ArrayList<>();
        for (var r : rows) { var f = Logic.jobFull(i(r.get("job_id"))); o.add(new String[]{"<a href=\"" + c.url("jobs/view", "id", r.get("job_id")) + "\">" + jobno(r.get("job_id")) + "</a>", r.get("scheduled_date").isEmpty() ? "<span class=\"muted\">Not scheduled</span>" : e(r.get("scheduled_date") + " " + hhmm(r.get("scheduled_time"))),
                e(f.get("customer_name")) + "<br><small>" + e(f.get("address")) + "</small>", e(label(f.get("service_type"))), e(String.join(", ", Logic.techNames(i(r.get("job_id"))))), badge(r.get("status"))}); }
        StringBuilder so = new StringBuilder("<option value=\"\">All statuses</option>"); for (String s : Jobs.STATUS) so.append(opt(s, label(s), st));
        c.page("<h1>Jobs and schedule</h1><form class=\"inl noprint\" method=\"get\"><input type=\"hidden\" name=\"r\" value=\"jobs/index\"><select name=\"status\">" + so + "</select> From <input type=\"date\" name=\"from\" value=\"" + e(from) + "\"> To <input type=\"date\" name=\"to\" value=\"" + e(to) + "\"><button>Filter</button></form><div style=\"margin-top:12px\">"
                + table(new String[]{"Job", "Schedule", "Customer", "Service", "Technician(s)", "Status"}, o, "No jobs found.") + "</div>");
    }
    static void jobView(Ctx c) {
        c.need("owner", "cs_coordinator"); int id = i(c.q("id")); var j = Logic.jobFull(id);
        if (j == null) { c.flash("Job not found.", "bad"); throw c.go("jobs/index"); }
        boolean editable = j.get("status").equals("pending") || j.get("status").equals("scheduled"); var techs = Logic.techNames(id);
        var mats = db.where("job_materials", r -> r.get("job_id").equals("" + id));
        StringBuilder b = new StringBuilder("<h1>" + jobno(id) + " " + badge(j.get("status")) + "</h1><div class=\"card\"><p><b>Request:</b> " + reqno(j.get("request_id")) + " (" + e(label(j.get("channel"))) + ", " + e(j.get("requested_at")) + ")<br><b>Service:</b> " + e(label(j.get("service_type"))) + "<br><b>Concern:</b> " + e(j.get("concern"))
                + "<br><b>Customer:</b> <a href=\"" + c.url("customers/profile", "id", j.get("customer_id")) + "\">" + e(j.get("customer_name")) + "</a>, " + e(j.get("contact_no")) + ", " + e(j.get("address")) + "<br><b>Unit:</b> "
                + (j.get("brand").isEmpty() ? "<span class=\"muted\">not selected</span>" : e(j.get("brand") + " " + j.get("model") + " (" + j.get("unit_type") + ")")) + "<br><b>Technician(s):</b> " + e(techs.isEmpty() ? "none yet" : String.join(", ", techs)) + "</p>");
        if (!j.get("findings").isEmpty()) b.append("<p><b>Findings:</b> ").append(e(j.get("findings"))).append("</p>");
        if (!mats.isEmpty()) { List<String> ms = new ArrayList<>(); for (var m : mats) ms.add(db.byId("inventory_items", m.get("item_id")).get("item_name") + " × " + m.get("qty_used")); b.append("<p><b>Materials used:</b> ").append(e(String.join("; ", ms))).append("</p>"); }
        b.append("</div>");
        if (editable) {
            StringBuilder uo = new StringBuilder("<option value=\"0\">- not selected -</option>"); for (var u : db.where("customer_units", r -> r.get("customer_id").equals(j.get("customer_id")))) uo.append(opt(u.get("unit_id"), u.get("brand") + " " + u.get("model") + " (" + u.get("unit_type") + ")", j.get("unit_id")));
            Set<String> assigned = new HashSet<>(); for (var a : db.where("job_assignments", r -> r.get("job_id").equals("" + id))) assigned.add(a.get("technician_id"));
            StringBuilder tc = new StringBuilder(); for (var t : Logic.technicians()) tc.append("<label style=\"font-weight:normal;margin:0\"><input type=\"checkbox\" name=\"techs[]\" value=\"" + t.get("user_id") + "\" style=\"width:auto\"" + (assigned.contains(t.get("user_id")) ? " checked" : "") + "> " + e(t.get("full_name")) + "</label>");
            b.append("<form method=\"post\" action=\"" + c.url("jobs/schedule") + "\" class=\"card\">" + c.csrf() + "<input type=\"hidden\" name=\"job_id\" value=\"" + id + "\"><h2>Schedule and assign</h2><div class=\"row\"><div><label>Date</label><input type=\"date\" name=\"scheduled_date\" value=\"" + e(j.get("scheduled_date")) + "\" min=\"" + today() + "\" required></div>"
                    + "<div><label>Time</label><input type=\"time\" name=\"scheduled_time\" value=\"" + e(j.get("scheduled_time").isEmpty() ? "09:00" : hhmm(j.get("scheduled_time"))) + "\" required></div><div><label>Aircon unit</label><select name=\"unit_id\">" + uo + "</select></div></div><label>Technician(s)</label><div class=\"inl\">" + tc + "</div>"
                    + (c.q("conflict").equals("1") ? "<p class=\"flash f-warn\"><label style=\"font-weight:normal\"><input type=\"checkbox\" name=\"override\" value=\"1\" style=\"width:auto\"> Schedule anyway despite the conflict shown above</label></p>" : "")
                    + "<p><button>" + (j.get("status").equals("pending") ? "Schedule job" : "Reschedule") + "</button></p></form><form method=\"post\" action=\"" + c.url("jobs/cancel") + "\">" + c.csrf() + "<input type=\"hidden\" name=\"job_id\" value=\"" + id + "\"><button class=\"bad\" data-confirm=\"Cancel this job?\">Cancel job</button></form>");
        }
        b.append("<p><a href=\"" + c.url("jobs/index") + "\">← Back to jobs</a></p>"); c.page(b.toString());
    }
    static void jobSchedule(Ctx c) {
        c.need("owner", "cs_coordinator"); int id = i(c.p("job_id")); var j = Logic.jobFull(id); String date = c.p("scheduled_date"), time = c.p("scheduled_time"); int unit = i(c.p("unit_id"));
        List<Integer> techs = new ArrayList<>(); for (String t : c.ps("techs[]")) techs.add(i(t));
        List<String> err = new ArrayList<>();
        if (j == null || !(j.get("status").equals("pending") || j.get("status").equals("scheduled"))) err.add("This job can no longer be scheduled.");
        if (!date.matches("\\d{4}-\\d{2}-\\d{2}") || !time.matches("\\d{2}:\\d{2}")) err.add("Choose a date and time.");
        if (techs.isEmpty()) err.add("Assign at least one technician.");
        if (!err.isEmpty()) { for (String x : err) c.flash(x, "bad"); throw c.go("jobs/view", "id", "" + id); }
        var conf = Logic.conflicts(techs, date, time, id);
        if (!conf.isEmpty() && !c.p("override").equals("1")) { for (String x : conf) c.flash("Schedule conflict: " + x + ".", "warn"); throw c.go("jobs/view", "id", "" + id, "conflict", "1"); }
        db.update("job_orders", id, "scheduled_date", date, "scheduled_time", time + ":00", "status", "scheduled", "unit_id", unit > 0 ? "" + unit : "");
        db.delete("job_assignments", r -> r.get("job_id").equals("" + id)); for (int t : techs) db.insert("job_assignments", m("job_id", "" + id, "technician_id", "" + t));
        Logic.audit(c.uid(), "schedule job", "job_orders"); c.flash(jobno(id) + " scheduled for " + date + " " + time + "." + (conf.isEmpty() ? "" : " (Conflict overridden.)")); throw c.go("jobs/view", "id", "" + id);
    }
    static void jobCancel(Ctx c) {
        c.need("owner", "cs_coordinator"); int id = i(c.p("job_id")); var j = db.byId("job_orders", id);
        if (j != null && (j.get("status").equals("pending") || j.get("status").equals("scheduled"))) { db.update("job_orders", id, "status", "cancelled"); db.update("service_requests", j.get("request_id"), "status", "cancelled"); Logic.audit(c.uid(), "cancel job", "job_orders"); c.flash(jobno(id) + " cancelled."); }
        else c.flash("This job cannot be cancelled.", "bad");
        throw c.go("jobs/view", "id", "" + id);
    }
    static void jobsMine(Ctx c) {
        c.need("technician"); var rows = new ArrayList<HashMap<String, String>>();
        for (var a : db.where("job_assignments", r -> r.get("technician_id").equals("" + c.uid()))) { var j = db.byId("job_orders", a.get("job_id")); if (j != null && (j.get("status").equals("scheduled") || j.get("status").equals("in_progress"))) rows.add(j); }
        rows.sort(Comparator.comparing((HashMap<String, String> r) -> r.get("scheduled_date")).thenComparing(r -> r.get("scheduled_time")));
        StringBuilder b = new StringBuilder("<h1>My jobs</h1>");
        b.append("<div class=\"muted\" style=\"margin-bottom:10px\">" + e(c.user().get("full_name")) + " · " + e(today()) + "</div>");
        for (var j : rows) { var f = Logic.jobFull(i(j.get("job_id"))); String cls = j.get("status").equals("in_progress") ? "prog" : "";
            b.append("<div class=\"job " + cls + "\">" + badge(j.get("status")) + "<div class=\"t\">" + e(f.get("customer_name")) + " · " + e(label(f.get("service_type"))) + "</div><div class=\"m\">" + e(hhmm(j.get("scheduled_time")) + " · " + j.get("scheduled_date")) + "<br>" + e(f.get("address")) + "<br>📞 " + e(f.get("contact_no")) + "<br>Concern: " + e(f.get("concern")) + "</div><p><a class=\"btn big\" href=\"" + c.url("jobs/update", "id", j.get("job_id")) + "\">Open Job</a></p></div>"); }
        if (rows.isEmpty()) b.append("<div class=\"card muted\">No jobs assigned to you right now.</div>"); c.page(b.toString());
    }
    static void jobUpdate(Ctx c) {
        c.need("technician"); int id = i(c.q("id")); var j = Logic.jobFull(id);
        if (j == null || !Logic.assigned(id, c.uid())) { c.flash("That job is not assigned to you.", "bad"); throw c.go("jobs/mine"); }
        StringBuilder b = new StringBuilder("<h1>" + jobno(id) + " " + badge(j.get("status")) + "</h1><div class=\"card\"><p><b>" + e(label(j.get("service_type"))) + "</b> — " + e(j.get("customer_name")) + "<br>" + e(j.get("address")) + "<br>📞 " + e(j.get("contact_no")) + "<br>When: " + e(j.get("scheduled_date") + " " + hhmm(j.get("scheduled_time")))
                + "<br>Unit: " + (j.get("brand").isEmpty() ? "not stated" : e(j.get("brand") + " " + j.get("model") + " (" + j.get("unit_type") + ")")) + "<br>Concern: " + e(j.get("concern")) + "</p></div>");
        if (j.get("status").equals("scheduled")) b.append("<form method=\"post\" action=\"" + c.url("jobs/start") + "\">" + c.csrf() + "<input type=\"hidden\" name=\"job_id\" value=\"" + id + "\"><button class=\"big\">▶ Start job</button></form>");
        if (j.get("status").equals("in_progress"))
            b.append("<form method=\"post\" action=\"" + c.url("jobs/complete") + "\" class=\"card\">" + c.csrf() + "<input type=\"hidden\" name=\"job_id\" value=\"" + id + "\"><h2>Complete job</h2><label>Findings / work done</label><textarea name=\"findings\" rows=\"4\" required></textarea><h2>Materials used</h2><div id=\"mats\" class=\"items\"><div class=\"item-row inl\">"
                    + itemSelect("item_id[]", items(true), 0, false, true).replace("(stock ", "(stock ") + "<input type=\"number\" name=\"qty[]\" min=\"1\" value=\"1\" style=\"width:80px\"><button type=\"button\" class=\"sm sec btn\" data-del-row>✕</button></div></div><p><button type=\"button\" class=\"btn sec sm\" data-add-row=\"mats\">+ Add material</button></p><p><button class=\"big\">Save and Mark Completed</button></p></form>");
        if (j.get("status").equals("completed") || j.get("status").equals("closed")) b.append("<div class=\"card\"><b>Findings:</b> " + e(j.get("findings")) + "</div>");
        b.append("<p><a href=\"" + c.url("jobs/mine") + "\">← My jobs</a></p>"); c.page(b.toString());
    }
    static void jobStart(Ctx c) {
        c.need("technician"); int id = i(c.p("job_id")); var j = db.byId("job_orders", id);
        if (j != null && Logic.assigned(id, c.uid()) && j.get("status").equals("scheduled")) { db.update("job_orders", id, "status", "in_progress"); Logic.audit(c.uid(), "start job", "job_orders"); c.flash(jobno(id) + " started."); } else c.flash("Cannot start this job.", "bad");
        throw c.go("jobs/update", "id", "" + id);
    }
    static void jobComplete(Ctx c) {
        c.need("technician"); int id = i(c.p("job_id")); var j = db.byId("job_orders", id);
        if (j == null || !Logic.assigned(id, c.uid()) || !j.get("status").equals("in_progress")) { c.flash("Start the job first, then record the findings.", "bad"); throw c.go("jobs/update", "id", "" + id); }
        if (c.p("findings").isEmpty()) { c.flash("Findings are required.", "bad"); throw c.go("jobs/update", "id", "" + id); }
        var used = Logic.lines(c);
        try { Logic.checkStock(used); } catch (IllegalStateException ex) { c.flash(ex.getMessage(), "bad"); throw c.go("jobs/update", "id", "" + id); }
        for (var en : used.entrySet()) { Logic.stockOut(en.getKey(), en.getValue(), c.uid()); db.insert("job_materials", m("job_id", "" + id, "item_id", "" + en.getKey(), "qty_used", "" + en.getValue())); }
        db.update("job_orders", id, "status", "completed", "findings", c.p("findings"));
        Logic.audit(c.uid(), "complete job", "job_orders"); c.flash(jobno(id) + " completed. The Accountant can now bill it.");
        for (String a : Logic.lowAlerts(used.keySet())) c.flash("Low stock: " + a, "warn");
        throw c.go("jobs/mine");
    }

    // ============================================================ sales and payments
    static void salesIndex(Ctx c) {
        c.need("owner", "accountant"); String from = c.q("from"), to = c.q("to");
        var rows = db.where("sales", r -> (from.isEmpty() || r.get("sale_date").compareTo(from) >= 0) && (to.isEmpty() || r.get("sale_date").compareTo(to) <= 0)); Collections.reverse(rows);
        List<String[]> o = new ArrayList<>();
        for (var s : rows.subList(0, Math.min(300, rows.size()))) { double bal = d(s.get("total_amount")) - Logic.paid(s.get("sale_id"));
            o.add(new String[]{"<a href=\"" + c.url("sales/view", "id", s.get("sale_id")) + "\">#" + s.get("sale_id") + "</a>", e(s.get("sale_date")), e(db.byId("customers", s.get("customer_id")).get("name")), e(label(s.get("sale_type"))), money(s.get("total_amount")), money(Logic.paid(s.get("sale_id"))),
                    bal <= 0.001 ? "<span class=\"badge b-ok\">Paid</span>" : "<span class=\"badge b-warn\">Balance " + money(bal) + "</span>"}); }
        List<String[]> ready = new ArrayList<>();
        for (var j : db.where("job_orders", r -> r.get("status").equals("completed") && db.one("sales", s -> s.get("job_id").equals(r.get("job_id"))) == null)) { var f = Logic.jobFull(i(j.get("job_id"))); ready.add(new String[]{jobno(j.get("job_id")), e(f.get("customer_name")), e(label(f.get("service_type"))), "<a class=\"btn sm\" href=\"" + c.url("sales/form", "job", j.get("job_id")) + "\">Bill job</a>"}); }
        StringBuilder b = new StringBuilder("<h1>Sales and payments</h1><p class=\"noprint\"><a class=\"btn\" href=\"" + c.url("sales/form") + "\">New sale (unit / item)</a></p>");
        if (!ready.isEmpty()) b.append("<div class=\"card\"><h2>Completed jobs ready to bill</h2>" + table(new String[]{"Job", "Customer", "Service", ""}, ready, "") + "</div>");
        b.append("<form class=\"inl noprint\" method=\"get\"><input type=\"hidden\" name=\"r\" value=\"sales/index\">From <input type=\"date\" name=\"from\" value=\"" + e(from) + "\"> To <input type=\"date\" name=\"to\" value=\"" + e(to) + "\"><button>Filter</button></form><div style=\"margin-top:12px\">"
                + table(new String[]{"Sale", "Date", "Customer", "Type", ">Total", ">Paid", "Status"}, o, "No sales yet.") + "</div>");
        c.page(b.toString());
    }
    static void saleForm(Ctx c) {
        c.need("owner", "accountant"); int job = i(c.q("job")); var j = job > 0 ? Logic.jobFull(job) : null; List<int[]> pre = new ArrayList<>();
        if (j != null) {
            if (!j.get("status").equals("completed") || db.one("sales", s -> s.get("job_id").equals("" + job)) != null) { c.flash("This job cannot be billed (not completed, or already billed).", "bad"); throw c.go("sales/index"); }
            if (SERVICE_ITEM.containsKey(j.get("service_type"))) pre.add(new int[]{SERVICE_ITEM.get(j.get("service_type")), 1});
            for (var mt : db.where("job_materials", r -> r.get("job_id").equals("" + job))) pre.add(new int[]{i(mt.get("item_id")), i(mt.get("qty_used"))});
        }
        if (pre.isEmpty()) pre.add(new int[]{0, 1});
        StringBuilder b = new StringBuilder("<h1>" + (j != null ? "Bill " + jobno(job) : "New sale") + "</h1><form method=\"post\" action=\"" + c.url("sales/save") + "\" class=\"card\">" + c.csrf());
        if (j != null) b.append("<input type=\"hidden\" name=\"job_id\" value=\"" + job + "\"><p><b>Customer:</b> " + e(j.get("customer_name")) + " — " + e(label(j.get("service_type"))) + "</p>");
        else { b.append("<label>Customer</label><select name=\"customer_id\" required><option value=\"\">- choose -</option>"); var cs = new ArrayList<>(db.all("customers")); cs.sort(Comparator.comparing(r -> r.get("name"))); for (var cu : cs) b.append(opt(cu.get("customer_id"), cu.get("name") + " (" + cu.get("contact_no") + ")", "")); b.append("</select>"); }
        b.append("<h2>Items</h2><div id=\"lines\" class=\"items\">"); var all = items(false);
        for (int[] p : pre) b.append("<div class=\"item-row inl\">" + itemSelect("item_id[]", all, p[0], true, true) + "<input type=\"number\" name=\"qty[]\" min=\"1\" value=\"" + p[1] + "\" style=\"width:80px\"><button type=\"button\" class=\"btn sec sm\" data-del-row>✕</button></div>");
        b.append("</div><p><button type=\"button\" class=\"btn sec sm\" data-add-row=\"lines\">+ Add item</button> &nbsp; <b>Total: <span id=\"total\">₱0.00</span></b></p>" + (j == null ? "<p class=\"muted\">Stock is deducted automatically when the sale is saved.</p>" : "")
                + "<h2>Payment now (optional)</h2><div class=\"row\"><div><label>Amount</label><input type=\"number\" step=\"0.01\" min=\"0\" name=\"amount\" value=\"0\"></div><div><label>Method</label><select name=\"method\">" + opts(METHODS, "") + "</select></div></div><p><button>Save sale</button> <a class=\"btn sec\" href=\"" + c.url("sales/index") + "\">Cancel</a></p></form><script>updateTotal();</script>");
        c.page(b.toString());
    }
    static void saleSave(Ctx c) {
        c.need("owner", "accountant"); int cid = i(c.p("customer_id")), jobId = i(c.p("job_id")); var lines = Logic.lines(c); List<String> err = new ArrayList<>();
        if (lines.isEmpty()) err.add("Add at least one item.");
        if (jobId > 0) { var j = Logic.jobFull(jobId); if (j == null || !j.get("status").equals("completed") || db.one("sales", s -> s.get("job_id").equals("" + jobId)) != null) err.add("This job cannot be billed."); else cid = i(j.get("customer_id")); }
        if (db.byId("customers", cid) == null) err.add("Choose a customer.");
        double pay = d(c.p("amount")); String method = c.p("method");
        if (pay > 0 && !Arrays.asList(METHODS).contains(method)) err.add("Choose a payment method.");
        if (!err.isEmpty()) { for (String x : err) c.flash(x, "bad"); throw jobId > 0 ? c.go("sales/form", "job", "" + jobId) : c.go("sales/form"); }
        double total = 0; for (var l : lines.entrySet()) total += d(db.byId("inventory_items", l.getKey()).get("unit_price")) * l.getValue();
        try {
            if (pay > total + 0.001) throw new IllegalStateException("Payment is more than the total.");
            if (jobId == 0) Logic.checkStock(lines);
        } catch (IllegalStateException ex) { c.flash(ex.getMessage(), "bad"); throw jobId > 0 ? c.go("sales/form", "job", "" + jobId) : c.go("sales/form"); }
        int sid = db.insert("sales", m("customer_id", "" + cid, "job_id", jobId > 0 ? "" + jobId : "", "sale_date", today(), "sale_type", jobId > 0 ? "service" : "unit_sale", "total_amount", "" + round2(total)));
        for (var l : lines.entrySet()) {
            db.insert("sale_items", m("sale_id", "" + sid, "item_id", "" + l.getKey(), "qty", "" + l.getValue(), "unit_price", db.byId("inventory_items", l.getKey()).get("unit_price")));
            if (jobId == 0) Logic.stockOut(l.getKey(), l.getValue(), c.uid());   // job materials were already deducted when the technician completed the job
        }
        if (pay > 0) Logic.addPayment(sid, pay, method);
        Logic.audit(c.uid(), "create sale", "sales"); c.flash("Sale #" + sid + " recorded.");
        if (jobId == 0) for (String a : Logic.lowAlerts(lines.keySet())) c.flash("Low stock: " + a, "warn");
        throw c.go("sales/view", "id", "" + sid);
    }
    static void saleView(Ctx c) {
        c.need("owner", "accountant"); int id = i(c.q("id")); var s = db.byId("sales", id);
        if (s == null) { c.flash("Sale not found.", "bad"); throw c.go("sales/index"); }
        double paid = Logic.paid(id), total = d(s.get("total_amount")), bal = round2(total - paid); var cu = db.byId("customers", s.get("customer_id"));
        List<String[]> ir = new ArrayList<>(); for (var si : db.where("sale_items", r -> r.get("sale_id").equals("" + id))) ir.add(new String[]{e(db.byId("inventory_items", si.get("item_id")).get("item_name")), si.get("qty"), money(si.get("unit_price")), money(i(si.get("qty")) * d(si.get("unit_price")))});
        List<String[]> pr = new ArrayList<>(); for (var p : db.where("payments", r -> r.get("sale_id").equals("" + id))) pr.add(new String[]{e(p.get("receipt_no")), e(p.get("payment_date")), e(label(p.get("method"))), money(p.get("amount")), "<a class=\"btn sm sec\" href=\"" + c.url("sales/receipt", "id", p.get("payment_id")) + "\">Receipt</a>"});
        StringBuilder b = new StringBuilder("<h1>Sale #" + id + " " + (bal <= 0 ? "<span class=\"badge b-ok\">Paid</span>" : "<span class=\"badge b-warn\">Unpaid</span>") + "</h1><div class=\"card\"><p><b>Customer:</b> <a href=\"" + c.url("customers/profile", "id", s.get("customer_id")) + "\">" + e(cu.get("name")) + "</a> &nbsp; <b>Date:</b> " + e(s.get("sale_date")) + " &nbsp; <b>Type:</b> " + e(label(s.get("sale_type"))) + (s.get("job_id").isEmpty() ? "" : " (" + jobno(s.get("job_id")) + ")") + "</p>");
        b.append(table(new String[]{"Item", ">Qty", ">Price", ">Amount"}, ir, "")); b.append("<p class=\"right\"><b>Total " + money(total) + "</b> &nbsp; Paid " + money(paid) + " &nbsp; <b>Balance " + money(bal) + "</b></p></div><div class=\"card\"><h2>Payments</h2>");
        b.append(table(new String[]{"Receipt", "Date", "Method", ">Amount", ""}, pr, "No payments yet."));
        if (bal > 0) b.append("<form method=\"post\" action=\"" + c.url("sales/pay") + "\" class=\"inl noprint\" style=\"margin-top:10px\">" + c.csrf() + "<input type=\"hidden\" name=\"sale_id\" value=\"" + id + "\"><input type=\"number\" step=\"0.01\" min=\"0.01\" max=\"" + bal + "\" name=\"amount\" value=\"" + bal + "\" required><select name=\"method\">" + opts(METHODS, "") + "</select><button>Record payment</button></form>");
        b.append("</div>"); c.page(b.toString());
    }
    static void salePay(Ctx c) {
        c.need("owner", "accountant"); int sid = i(c.p("sale_id")); String method = c.p("method");
        try { if (db.byId("sales", sid) == null) throw new IllegalStateException("Sale not found."); if (!Arrays.asList(METHODS).contains(method)) throw new IllegalStateException("Choose a payment method.");
            int pid = Logic.addPayment(sid, d(c.p("amount")), method); Logic.audit(c.uid(), "record payment", "payments"); c.flash("Payment recorded."); throw c.go("sales/receipt", "id", "" + pid);
        } catch (IllegalStateException ex) { c.flash(ex.getMessage(), "bad"); throw c.go("sales/view", "id", "" + sid); }
    }
    static void receipt(Ctx c) {
        c.need("owner", "accountant"); var p = db.byId("payments", i(c.q("id")));
        if (p == null) { c.flash("Receipt not found.", "bad"); throw c.go("sales/index"); }
        var s = db.byId("sales", p.get("sale_id")); var cu = db.byId("customers", s.get("customer_id")); StringBuilder it = new StringBuilder();
        for (var si : db.where("sale_items", r -> r.get("sale_id").equals(s.get("sale_id")))) it.append("<div>" + e(db.byId("inventory_items", si.get("item_id")).get("item_name")) + "<br>&nbsp;&nbsp;" + si.get("qty") + " × " + money(si.get("unit_price")) + " = " + money(i(si.get("qty")) * d(si.get("unit_price"))) + "</div>");
        c.page("<div class=\"receipt\"><h3>" + e(Server.BUSINESS) + "</h3><p style=\"text-align:center;margin:2px\">" + e(Server.ADDRESS) + "</p><hr><p>Receipt no: <b>" + e(p.get("receipt_no")) + "</b><br>Date: " + e(p.get("payment_date")) + "<br>Customer: " + e(cu.get("name")) + "<br>Sale: #" + s.get("sale_id") + "</p><hr>" + it + "<hr><p>Sale total: " + money(s.get("total_amount"))
                + "<br><b>Amount paid: " + money(p.get("amount")) + "</b> (" + e(label(p.get("method"))) + ")<br>Balance: " + money(d(s.get("total_amount")) - Logic.paid(s.get("sale_id"))) + "</p><hr><p style=\"text-align:center\">Thank you!<br><small>System-generated receipt. The franchise's official receipt is issued as required.</small></p></div>"
                + "<p class=\"noprint\" style=\"text-align:center\"><button onclick=\"window.print()\">Print</button> <a class=\"btn sec\" href=\"" + c.url("sales/view", "id", s.get("sale_id")) + "\">Back</a></p>");
    }

    // ============================================================ inventory
    static void invIndex(Ctx c) {
        c.need("owner", "cs_coordinator", "accountant"); boolean can = c.is("owner", "accountant"); List<String[]> o = new ArrayList<>();
        for (var i : items(false)) { boolean svc = !Logic.isStock(i), low = !svc && i(i.get("qty_on_hand")) <= i(i.get("reorder_level")); var sup = i.get("supplier_id").isEmpty() ? null : db.byId("suppliers", i.get("supplier_id"));
            StringBuilder act = new StringBuilder(); if (!svc) act.append("<a class=\"btn sm sec\" href=\"" + c.url("inventory/movements", "id", i.get("item_id")) + "\">History</a>");
            if (can) { act.append(" <a class=\"btn sm sec\" href=\"" + c.url("inventory/itemForm", "id", i.get("item_id")) + "\">Edit</a>");
                if (!svc) act.append("<form method=\"post\" action=\"" + c.url("inventory/stock") + "\" class=\"inl\" style=\"margin-top:4px\">" + c.csrf() + "<input type=\"hidden\" name=\"item_id\" value=\"" + i.get("item_id") + "\"><input type=\"number\" name=\"qty\" min=\"0\" value=\"1\" style=\"width:70px\"><select name=\"mode\"><option value=\"in\">Stock in</option><option value=\"adjust\">Set count to</option></select><button class=\"sm\">Go</button></form>"); }
            String[] row = {e(i.get("item_name")) + (low ? " <span class=\"badge b-bad\">Low</span>" : ""), e(label(i.get("category"))), money(i.get("unit_price")), svc ? "-" : i.get("qty_on_hand"), svc ? "-" : i.get("reorder_level"), e(sup == null ? "" : sup.get("supplier_name")), act.toString()};
            o.add(low ? Arrays.copyOf(row, 8) : row); if (low) o.get(o.size() - 1)[7] = ""; }
        c.page("<h1>Inventory</h1><p class=\"noprint\">" + (can ? "<a class=\"btn\" href=\"" + c.url("inventory/itemForm") + "\">Add item</a> <a class=\"btn sec\" href=\"" + c.url("inventory/purchase") + "\">Purchase requests</a> <a class=\"btn sec\" href=\"" + c.url("inventory/suppliers") + "\">Suppliers</a>" : "") + "</p>"
                + table(new String[]{"Item", "Category", ">Price", ">On hand", ">Reorder at", "Supplier", ""}, o, ""));
    }
    static void itemForm(Ctx c) {
        c.need("owner", "accountant"); int id = i(c.q("id")); var x = id > 0 ? db.byId("inventory_items", id) : null; if (x == null) x = new HashMap<>(m("item_id", "0", "item_name", "", "category", "material", "unit_price", "", "qty_on_hand", "0", "reorder_level", "0", "supplier_id", ""));
        StringBuilder so = new StringBuilder("<option value=\"0\">- none -</option>"); for (var s : db.all("suppliers")) so.append(opt(s.get("supplier_id"), s.get("supplier_name"), x.get("supplier_id")));
        c.page("<h1>" + (id > 0 ? "Edit item" : "Add item") + "</h1><form method=\"post\" action=\"" + c.url("inventory/itemSave") + "\" class=\"card\">" + c.csrf() + "<input type=\"hidden\" name=\"item_id\" value=\"" + x.get("item_id") + "\"><label>Item name</label><input name=\"item_name\" value=\"" + e(x.get("item_name")) + "\" required>"
                + "<div class=\"row\"><div><label>Category</label><select name=\"category\">" + opts(CATS, x.get("category")) + "</select></div><div><label>Unit price (₱)</label><input type=\"number\" step=\"0.01\" min=\"0\" name=\"unit_price\" value=\"" + e(x.get("unit_price")) + "\" required></div></div>"
                + "<div class=\"row\"><div><label>" + (id > 0 ? "On hand (use Stock in / Set count to on the list)" : "Opening stock") + "</label><input type=\"number\" min=\"0\" name=\"qty_on_hand\" value=\"" + e(x.get("qty_on_hand")) + "\" " + (id > 0 ? "disabled" : "") + "></div><div><label>Reorder level</label><input type=\"number\" min=\"0\" name=\"reorder_level\" value=\"" + e(x.get("reorder_level")) + "\"></div><div><label>Supplier</label><select name=\"supplier_id\">" + so + "</select></div></div>"
                + "<p class=\"muted\">Services (installation, cleaning, repair) have no stock; the quantity and reorder level are ignored for them.</p><p><button>Save</button> <a class=\"btn sec\" href=\"" + c.url("inventory/index") + "\">Cancel</a></p></form>");
    }
    static void itemSave(Ctx c) {
        c.need("owner", "accountant"); int id = i(c.p("item_id")); String name = c.p("item_name"), cat = c.p("category"), price = c.p("unit_price"); int qty = i(c.p("qty_on_hand")), re = i(c.p("reorder_level")), sup = i(c.p("supplier_id"));
        if (name.isEmpty() || !Arrays.asList(CATS).contains(cat) || !price.matches("\\d+(\\.\\d+)?") || re < 0 || qty < 0) { c.flash("Check the item name, category, price, and quantities (no negatives).", "bad"); throw id > 0 ? c.go("inventory/itemForm", "id", "" + id) : c.go("inventory/itemForm"); }
        if (id > 0) { db.update("inventory_items", id, "item_name", name, "category", cat, "unit_price", "" + round2(d(price)), "reorder_level", "" + re, "supplier_id", sup > 0 ? "" + sup : ""); Logic.audit(c.uid(), "update item", "inventory_items"); }
        else { id = db.insert("inventory_items", m("item_name", name, "category", cat, "unit_price", "" + round2(d(price)), "reorder_level", "" + re, "supplier_id", sup > 0 ? "" + sup : "", "qty_on_hand", "0")); if (qty > 0) Logic.stockIn(id, qty, c.uid()); Logic.audit(c.uid(), "create item", "inventory_items"); }
        c.flash("Item saved."); throw c.go("inventory/index");
    }
    static void stock(Ctx c) {
        c.need("owner", "accountant"); int id = i(c.p("item_id")), q = i(c.p("qty")); String mode = c.p("mode");
        if (db.byId("inventory_items", id) == null || q < 0 || (mode.equals("in") && q < 1) || !(mode.equals("in") || mode.equals("adjust"))) { c.flash("Enter a valid quantity.", "bad"); throw c.go("inventory/index"); }
        if (mode.equals("in")) Logic.stockIn(id, q, c.uid()); else Logic.stockAdjust(id, q, c.uid());
        Logic.audit(c.uid(), mode.equals("in") ? "stock in" : "stock adjust", "stock_movements"); c.flash("Stock updated."); throw c.go("inventory/index");
    }
    static void movements(Ctx c) {
        c.need("owner", "cs_coordinator", "accountant"); int id = U.i(c.q("id")); var it = db.byId("inventory_items", id); if (it == null) throw c.go("inventory/index");
        var rows = db.where("stock_movements", r -> r.get("item_id").equals("" + id)); Collections.reverse(rows); List<String[]> o = new ArrayList<>();
        for (var r : rows.subList(0, Math.min(200, rows.size()))) o.add(new String[]{e(r.get("moved_at")), e(label(r.get("movement_type"))), r.get("qty"), e(db.byId("users", r.get("user_id")).get("full_name"))});
        c.page("<h1>Stock history: " + e(it.get("item_name")) + "</h1><p>On hand now: <b>" + it.get("qty_on_hand") + "</b></p>" + table(new String[]{"When", "Type", ">Qty", "By"}, o, "No movements.") + "<p><a href=\"" + c.url("inventory/index") + "\">← Inventory</a></p>");
    }
    static void purchase(Ctx c) {
        c.need("owner", "accountant"); var low = Logic.lowStock(); StringBuilder b = new StringBuilder("<h1>Purchase requests</h1>");
        if (!low.isEmpty()) { List<String> l = new ArrayList<>(); for (var i : low) l.add(i.get("item_name") + " (" + i.get("qty_on_hand") + ")"); b.append("<div class=\"flash f-warn\">Low stock: " + e(String.join(", ", l)) + "</div>"); }
        StringBuilder io = new StringBuilder("<option value=\"\">- item -</option>"); for (var i : items(false)) if (Logic.isStock(i)) io.append(opt(i.get("item_id"), i.get("item_name"), ""));
        StringBuilder so = new StringBuilder("<option value=\"\">- supplier -</option>"); for (var s : db.all("suppliers")) so.append(opt(s.get("supplier_id"), s.get("supplier_name"), ""));
        b.append("<form method=\"post\" action=\"" + c.url("inventory/prSave") + "\" class=\"card inl\">" + c.csrf() + "<select name=\"item_id\" required>" + io + "</select><select name=\"supplier_id\" required>" + so + "</select><input type=\"number\" name=\"qty\" min=\"1\" value=\"1\" style=\"width:90px\"><button>Create request</button></form>");
        var rows = new ArrayList<>(db.all("purchase_requests")); Collections.reverse(rows); List<String[]> o = new ArrayList<>();
        for (var r : rows) { String act = ""; String st = r.get("status"); if (st.equals("open") || st.equals("ordered")) { String to = st.equals("open") ? "ordered" : "received"; act = "<form method=\"post\" action=\"" + c.url("inventory/prStatus") + "\">" + c.csrf() + "<input type=\"hidden\" name=\"pr_id\" value=\"" + r.get("pr_id") + "\"><input type=\"hidden\" name=\"to\" value=\"" + to + "\"><button class=\"sm\">Mark " + to + "</button></form>"; }
            o.add(new String[]{r.get("pr_id"), e(db.byId("inventory_items", r.get("item_id")).get("item_name")), e(db.byId("suppliers", r.get("supplier_id")).get("supplier_name")), r.get("qty"), badge(st), act}); }
        b.append(table(new String[]{"#", "Item", "Supplier", ">Qty", "Status", ""}, o, "No purchase requests.")).append("<p><a href=\"" + c.url("inventory/index") + "\">← Inventory</a></p>"); c.page(b.toString());
    }
    static void prSave(Ctx c) {
        c.need("owner", "accountant"); var it = db.byId("inventory_items", c.p("item_id")); int q = U.i(c.p("qty"));
        if (it == null || db.byId("suppliers", c.p("supplier_id")) == null || q < 1) { c.flash("Choose an item, a supplier, and a quantity.", "bad"); throw c.go("inventory/purchase"); }
        db.insert("purchase_requests", m("supplier_id", c.p("supplier_id"), "item_id", it.get("item_id"), "qty", "" + q, "status", "open")); Logic.audit(c.uid(), "create purchase request", "purchase_requests"); c.flash("Purchase request created."); throw c.go("inventory/purchase");
    }
    static void prStatus(Ctx c) {
        c.need("owner", "accountant"); var pr = db.byId("purchase_requests", c.p("pr_id")); String to = c.p("to");
        boolean ok = pr != null && ((pr.get("status").equals("open") && to.equals("ordered")) || (pr.get("status").equals("ordered") && to.equals("received")));
        if (!ok) { c.flash("Invalid status change.", "bad"); throw c.go("inventory/purchase"); }
        db.update("purchase_requests", pr.get("pr_id"), "status", to); if (to.equals("received")) Logic.stockIn(U.i(pr.get("item_id")), U.i(pr.get("qty")), c.uid());
        Logic.audit(c.uid(), "purchase request " + to, "purchase_requests"); c.flash(to.equals("received") ? "Marked received. Stock was added." : "Marked ordered."); throw c.go("inventory/purchase");
    }
    static void suppliers(Ctx c) {
        c.need("owner", "accountant"); List<String[]> o = new ArrayList<>(); for (var s : db.all("suppliers")) o.add(new String[]{e(s.get("supplier_name")), e(s.get("contact_no"))});
        c.page("<h1>Suppliers</h1><form method=\"post\" action=\"" + c.url("inventory/supplierSave") + "\" class=\"card inl\">" + c.csrf() + "<input name=\"supplier_name\" placeholder=\"Supplier name\" required><input name=\"contact_no\" placeholder=\"Contact number\"><button>Add supplier</button></form>" + table(new String[]{"Supplier", "Contact"}, o, "") + "<p><a href=\"" + c.url("inventory/index") + "\">← Inventory</a></p>");
    }
    static void supplierSave(Ctx c) {
        c.need("owner", "accountant"); String n = c.p("supplier_name"), ph = c.p("contact_no");
        if (n.isEmpty() || (!ph.isEmpty() && !validPhone(ph))) { c.flash("Supplier name is required and the contact number must be valid.", "bad"); throw c.go("inventory/suppliers"); }
        db.insert("suppliers", m("supplier_name", n, "contact_no", ph)); Logic.audit(c.uid(), "create supplier", "suppliers"); c.flash("Supplier added."); throw c.go("inventory/suppliers");
    }

    // ============================================================ reports (FR-15, FR-16)
    static void reports(Ctx c) {
        c.need("owner", "accountant"); String from = c.q("from").isEmpty() ? today().substring(0, 8) + "01" : c.q("from"), to = c.q("to").isEmpty() ? today() : c.q("to");
        var sales = db.where("sales", r -> r.get("sale_date").compareTo(from) >= 0 && r.get("sale_date").compareTo(to) <= 0); var pays = db.where("payments", r -> r.get("payment_date").compareTo(from) >= 0 && r.get("payment_date").compareTo(to) <= 0);
        double billed = 0, collected = 0; for (var s : sales) billed += d(s.get("total_amount")); for (var p : pays) collected += d(p.get("amount"));
        TreeMap<String, double[]> byType = new TreeMap<>(), byDay = new TreeMap<>(), byMethod = new TreeMap<>(); Map<String, double[]> top = new HashMap<>();
        for (var s : sales) { acc(byType, s.get("sale_type"), d(s.get("total_amount"))); acc(byDay, s.get("sale_date"), d(s.get("total_amount")));
            for (var si : db.where("sale_items", r -> r.get("sale_id").equals(s.get("sale_id")))) { double[] a = top.computeIfAbsent(db.byId("inventory_items", si.get("item_id")).get("item_name"), k -> new double[2]); a[0] += U.i(si.get("qty")); a[1] += U.i(si.get("qty")) * d(si.get("unit_price")); } }
        for (var p : pays) acc(byMethod, p.get("method"), d(p.get("amount")));
        TreeMap<String, double[]> jobs = new TreeMap<>(), svc = new TreeMap<>();
        for (var r : db.all("service_requests")) { String dt = substr10(r.get("created_at")); if (dt.compareTo(from) < 0 || dt.compareTo(to) > 0) continue; acc(svc, r.get("service_type"), 0); var j = db.one("job_orders", z -> z.get("request_id").equals(r.get("request_id"))); if (j != null) acc(jobs, j.get("status"), 0); }
        StringBuilder b = new StringBuilder("<h1>Reports</h1><form class=\"inl noprint\" method=\"get\"><input type=\"hidden\" name=\"r\" value=\"reports/index\">From <input type=\"date\" name=\"from\" value=\"" + from + "\"> To <input type=\"date\" name=\"to\" value=\"" + to + "\"><button>Show</button><a class=\"btn sec\" href=\"" + c.url("reports/csv", "from", from, "to", to) + "\">Download sales (CSV)</a><button type=\"button\" class=\"sec btn\" onclick=\"window.print()\">Print</button></form>");
        b.append("<div class=\"grid\" style=\"margin:14px 0\">" + Pages.kpi(money(billed), "Billed in period", "") + Pages.kpi(money(collected), "Payments collected", "") + Pages.kpi(money(billed - collected), "Billed minus collected", billed - collected > 0 ? "warn" : "") + "</div><div class=\"grid\">");
        b.append("<div class=\"card\"><h2>Sales by type</h2>" + agg(byType, new String[]{"Type", ">Count", ">Total"}, true, "No sales.") + "</div><div class=\"card\"><h2>Payments by method</h2>" + agg(byMethod, new String[]{"Method", ">Count", ">Total"}, true, "No payments.") + "</div>");
        b.append("<div class=\"card\"><h2>Requests by service</h2>" + agg(svc, new String[]{"Service", ">Requests"}, false, "None.") + "</div><div class=\"card\"><h2>Jobs by status</h2>" + agg(jobs, new String[]{"Status", ">Jobs"}, false, "None.") + "</div></div>");
        b.append("<div class=\"card\"><h2>Daily sales</h2>" + agg(byDay, new String[]{"Date", ">Sales", ">Total"}, true, "No sales in this period.") + "</div>");
        List<Map.Entry<String, double[]>> tl = new ArrayList<>(top.entrySet()); tl.sort((x, y) -> Double.compare(y.getValue()[1], x.getValue()[1])); List<String[]> tr = new ArrayList<>();
        for (var en : tl.subList(0, Math.min(10, tl.size()))) tr.add(new String[]{e(en.getKey()), "" + (int) en.getValue()[0], money(en.getValue()[1])});
        b.append("<div class=\"card\"><h2>Top items</h2>" + table(new String[]{"Item", ">Qty", ">Amount"}, tr, "None.") + "</div>");
        List<String[]> lr = new ArrayList<>(); for (var i : Logic.lowStock()) lr.add(new String[]{e(i.get("item_name")), i.get("qty_on_hand"), i.get("reorder_level"), ""});
        b.append("<div class=\"card\"><h2>Low stock now</h2>" + table(new String[]{"Item", "On hand", "Reorder at"}, lr, "No items at or below reorder level.") + "</div>"); c.page(b.toString());
    }
    static void acc(Map<String, double[]> m, String k, double v) { double[] a = m.computeIfAbsent(k, x -> new double[2]); a[0]++; a[1] += v; }
    static String agg(TreeMap<String, double[]> m, String[] heads, boolean money, String empty) {
        List<String[]> o = new ArrayList<>(); for (var en : m.entrySet()) { String k = heads[0].equals("Date") ? e(en.getKey()) : heads[0].equals("Status") ? badge(en.getKey()) : e(label(en.getKey())); o.add(money ? new String[]{k, "" + (int) en.getValue()[0], money(en.getValue()[1])} : new String[]{k, "" + (int) en.getValue()[0]}); }
        return table(heads, o, empty);
    }
    static void csv(Ctx c) {
        c.need("owner", "accountant"); String from = c.q("from").isEmpty() ? today().substring(0, 8) + "01" : c.q("from"), to = c.q("to").isEmpty() ? today() : c.q("to");
        StringBuilder b = new StringBuilder("﻿Sale,Date,Customer,Type,Total,Paid,Balance\r\n");
        for (var s : db.where("sales", r -> r.get("sale_date").compareTo(from) >= 0 && r.get("sale_date").compareTo(to) <= 0)) { double paid = Logic.paid(s.get("sale_id")), tot = d(s.get("total_amount"));
            b.append(s.get("sale_id")).append(',').append(s.get("sale_date")).append(',').append('"').append(db.byId("customers", s.get("customer_id")).get("name").replace("\"", "\"\"")).append('"').append(',').append(s.get("sale_type")).append(',').append(tot).append(',').append(paid).append(',').append(round2(tot - paid)).append("\r\n"); }
        Logic.audit(c.uid(), "export sales csv", "sales"); c.contentType = "text/csv; charset=utf-8"; c.extraHeaders.put("Content-Disposition", "attachment; filename=coolserve-sales-" + from + "-to-" + to + ".csv"); c.html = b.toString(); throw new Server.Done();
    }
}
