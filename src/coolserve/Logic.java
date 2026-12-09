package coolserve;

import java.security.spec.KeySpec;
import java.time.*;
import java.util.*;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

import static coolserve.Server.db;
import static coolserve.U.*;

/** Business rules (the "model" layer): passwords, audit log, inventory, job scheduling, sales. */
public final class Logic {
    private Logic() {}

    // ---- passwords: PBKDF2 with a random salt (JDK only)
    public static String hash(String pw) {
        byte[] salt = new byte[16]; Server.RNG.nextBytes(salt);
        return Base64.getEncoder().encodeToString(salt) + "$" + Base64.getEncoder().encodeToString(pbkdf2(pw, salt));
    }
    public static boolean verify(String pw, String stored) {
        String[] p = stored.split("\\$"); if (p.length != 2) return false;
        return java.security.MessageDigest.isEqual(pbkdf2(pw, Base64.getDecoder().decode(p[0])), Base64.getDecoder().decode(p[1]));
    }
    static byte[] pbkdf2(String pw, byte[] salt) {
        try { KeySpec spec = new PBEKeySpec(pw.toCharArray(), salt, 120_000, 256); return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded(); }
        catch (Exception ex) { throw new IllegalStateException(ex); }
    }

    // ---- audit log (FR-17)
    public static void audit(int uid, String action, String table) { if (uid > 0) db.insert("audit_logs", m("user_id", "" + uid, "action", action, "table_name", table, "logged_at", now())); }

    /** Returns "" on success or an error message (FR-01, NFR-05). */
    public static String login(Server.Ctx c, String username, String password) {
        HashMap<String, String> u = db.one("users", r -> r.get("username").equals(username));
        if (u == null) return "Wrong username or password.";
        if (!u.get("status").equals("active")) return "This account is inactive. Ask the Owner.";
        int fails = i(u.get("failed_attempts"));
        if (fails >= Server.MAX_ATTEMPTS) return "Account locked after too many failed attempts. Ask the Owner to reset your password.";
        if (!verify(password, u.get("password_hash"))) {
            db.update("users", u.get("user_id"), "failed_attempts", "" + (fails + 1)); audit(i(u.get("user_id")), "login failed", "users");
            int left = Server.MAX_ATTEMPTS - fails - 1;
            return "Wrong username or password." + (left > 0 ? " " + left + " attempt(s) left." : " Account is now locked.");
        }
        db.update("users", u.get("user_id"), "failed_attempts", "0");
        String keepCsrf = c.session.csrf; Server.sessions.remove(c.sid); c.sid = Server.hex(20); c.session = new Server.Session(); c.session.csrf = keepCsrf; Server.sessions.put(c.sid, c.session); c.newSession = true; c.flash = c.session.flash;
        c.session.user = m("user_id", u.get("user_id"), "full_name", u.get("full_name"), "role", u.get("role"), "username", u.get("username"));
        audit(i(u.get("user_id")), "login", "users");
        return "";
    }

    // ---- customers
    public static String validateCustomer(String name, String type, String contact, String address) {
        List<String> err = new ArrayList<>();
        if (name.isEmpty()) err.add("Name is required.");
        if (!validPhone(contact)) err.add("Contact number must be 7 to 15 digits.");
        if (address.isEmpty()) err.add("Address is required.");
        if (!List.of("residential", "commercial", "industrial").contains(type)) err.add("Choose a customer type.");
        return String.join(" ", err);
    }
    public static HashMap<String, String> customerByContact(String contact) { return db.one("customers", r -> r.get("contact_no").equals(contact)); }

    /** Creates customer (if needed), request and a Pending job order (FR-04, FR-05, FR-06). Returns {requestId, jobId}. */
    public static int[] createRequest(String name, String type, String contact, String address, String channel, String service, String concern, String brand, String model, String unitType, int receivedBy) {
        HashMap<String, String> ex = customerByContact(contact);
        int cid = ex != null ? i(ex.get("customer_id")) : db.insert("customers", m("name", name, "customer_type", type, "contact_no", contact, "address", address, "created_at", now()));
        String unitId = "";
        if (!brand.isEmpty()) unitId = "" + db.insert("customer_units", m("customer_id", "" + cid, "brand", brand, "model", model, "unit_type", unitType.isEmpty() ? "Not stated" : unitType, "install_date", ""));
        int rid = db.insert("service_requests", m("customer_id", "" + cid, "received_by", receivedBy > 0 ? "" + receivedBy : "", "channel", channel, "service_type", service, "concern", concern, "status", "job_created", "created_at", now()));
        int jid = db.insert("job_orders", m("request_id", "" + rid, "unit_id", unitId, "scheduled_date", "", "scheduled_time", "", "status", "pending", "findings", ""));
        return new int[]{rid, jid};
    }

    // ---- inventory (FR-11, FR-12, FR-13)
    public static boolean isStock(Map<String, String> item) { return !item.get("category").equals("service"); }
    public static List<HashMap<String, String>> lowStock() {
        List<HashMap<String, String>> o = db.where("inventory_items", r -> isStock(r) && i(r.get("qty_on_hand")) <= i(r.get("reorder_level")));
        o.sort(Comparator.comparing(r -> r.get("item_name"))); return o;
    }
    /** Throws if any line has not enough stock. Call before changing anything. */
    public static void checkStock(Map<Integer, Integer> lines) {
        for (Map.Entry<Integer, Integer> l : lines.entrySet()) {
            HashMap<String, String> it = db.byId("inventory_items", l.getKey());
            if (it == null) throw new IllegalStateException("Item not found.");
            if (isStock(it) && i(it.get("qty_on_hand")) < l.getValue()) throw new IllegalStateException("Not enough stock for " + it.get("item_name") + " (on hand " + it.get("qty_on_hand") + ").");
        }
    }
    public static void stockOut(int itemId, int qty, int user) {
        HashMap<String, String> it = db.byId("inventory_items", itemId); if (!isStock(it)) return;
        db.update("inventory_items", itemId, "qty_on_hand", "" + (i(it.get("qty_on_hand")) - qty)); movement(itemId, user, "out", qty);
    }
    public static void stockIn(int itemId, int qty, int user) { HashMap<String, String> it = db.byId("inventory_items", itemId); db.update("inventory_items", itemId, "qty_on_hand", "" + (i(it.get("qty_on_hand")) + qty)); movement(itemId, user, "in", qty); }
    public static void stockAdjust(int itemId, int newQty, int user) { HashMap<String, String> it = db.byId("inventory_items", itemId); int diff = newQty - i(it.get("qty_on_hand")); db.update("inventory_items", itemId, "qty_on_hand", "" + newQty); movement(itemId, user, "adjust", diff); }
    static void movement(int itemId, int user, String type, int qty) { db.insert("stock_movements", m("item_id", "" + itemId, "user_id", "" + user, "movement_type", type, "qty", "" + qty, "moved_at", now())); }
    public static List<String> lowAlerts(Collection<Integer> ids) {
        List<String> o = new ArrayList<>();
        for (int id : new LinkedHashSet<>(ids)) { HashMap<String, String> it = db.byId("inventory_items", id); if (it != null && isStock(it) && i(it.get("qty_on_hand")) <= i(it.get("reorder_level"))) o.add(it.get("item_name") + " (" + it.get("qty_on_hand") + " left)"); }
        return o;
    }
    /** Reads item_id[] / qty[] form lines into a map (merging repeated items). */
    public static Map<Integer, Integer> lines(Server.Ctx c) {
        Map<Integer, Integer> o = new LinkedHashMap<>(); List<String> ids = c.ps("item_id[]"), qs = c.ps("qty[]");
        for (int k = 0; k < ids.size(); k++) { int id = i(ids.get(k)), q = k < qs.size() ? i(qs.get(k)) : 0; if (id > 0 && q > 0) o.merge(id, q, Integer::sum); }
        return o;
    }

    // ---- jobs (FR-06, FR-07, FR-08)
    public static List<HashMap<String, String>> technicians() { List<HashMap<String, String>> o = db.where("users", r -> r.get("role").equals("technician") && r.get("status").equals("active")); o.sort(Comparator.comparing(r -> r.get("full_name"))); return o; }
    public static List<String> techNames(int jobId) { List<String> o = new ArrayList<>(); for (HashMap<String, String> a : db.where("job_assignments", r -> r.get("job_id").equals("" + jobId))) o.add(db.byId("users", a.get("technician_id")).get("full_name")); return o; }
    public static boolean assigned(int jobId, int userId) { return db.one("job_assignments", r -> r.get("job_id").equals("" + jobId) && r.get("technician_id").equals("" + userId)) != null; }
    /** A technician already has an active job within JOB_HOURS of the chosen time on that date. */
    public static List<String> conflicts(List<Integer> techs, String date, String time, int exceptJob) {
        List<String> out = new ArrayList<>(); LocalDateTime t0 = LocalDateTime.of(LocalDate.parse(date), LocalTime.parse(time));
        for (int tid : techs)
            for (HashMap<String, String> a : db.where("job_assignments", r -> r.get("technician_id").equals("" + tid))) {
                HashMap<String, String> j = db.byId("job_orders", a.get("job_id"));
                if (j == null || i(j.get("job_id")) == exceptJob || !date.equals(j.get("scheduled_date")) || !(j.get("status").equals("scheduled") || j.get("status").equals("in_progress"))) continue;
                LocalDateTime t1 = LocalDateTime.of(LocalDate.parse(date), LocalTime.parse(hhmm(j.get("scheduled_time"))));
                if (Math.abs(Duration.between(t0, t1).toMinutes()) < Server.JOB_HOURS * 60L) out.add(db.byId("users", "" + tid).get("full_name") + " already has " + jobno(j.get("job_id")) + " at " + hhmm(j.get("scheduled_time")));
            }
        return out;
    }
    /** Job joined with request, customer and unit (like the SQL join in the PHP version). */
    public static HashMap<String, String> jobFull(int id) {
        HashMap<String, String> j = db.byId("job_orders", id); if (j == null) return null;
        HashMap<String, String> r = db.byId("service_requests", j.get("request_id")), c = db.byId("customers", r.get("customer_id")), u = j.get("unit_id").isEmpty() ? null : db.byId("customer_units", j.get("unit_id"));
        HashMap<String, String> o = new HashMap<>(j);
        o.put("customer_id", r.get("customer_id")); o.put("service_type", r.get("service_type")); o.put("concern", r.get("concern")); o.put("channel", r.get("channel")); o.put("requested_at", r.get("created_at"));
        o.put("customer_name", c.get("name")); o.put("contact_no", c.get("contact_no")); o.put("address", c.get("address"));
        o.put("brand", u == null ? "" : u.get("brand")); o.put("model", u == null ? "" : u.get("model")); o.put("unit_type", u == null ? "" : u.get("unit_type"));
        return o;
    }

    // ---- sales (FR-09, FR-10)
    public static double paid(Object saleId) { double s = 0; for (HashMap<String, String> p : db.where("payments", r -> r.get("sale_id").equals("" + saleId))) s += d(p.get("amount")); return s; }
    public static String receiptNo(String date) {
        int n = db.where("payments", r -> r.get("payment_date").equals(date)).size() + 1; String no;
        do { no = "OR-" + date.replace("-", "") + "-" + String.format("%04d", n++); final String x = no; if (db.one("payments", r -> r.get("receipt_no").equals(x)) == null) break; } while (true);
        return no;
    }
    public static int addPayment(int saleId, double amt, String method) {
        HashMap<String, String> s = db.byId("sales", saleId); double bal = round2(d(s.get("total_amount")) - paid(saleId));
        if (amt <= 0 || amt > bal + 0.001) throw new IllegalStateException("Payment must be more than 0 and not more than the balance (" + money(bal) + ").");
        String date = today(); int pid = db.insert("payments", m("sale_id", "" + saleId, "amount", "" + round2(amt), "method", method, "receipt_no", receiptNo(date), "payment_date", date));
        if (round2(bal - amt) <= 0 && !s.get("job_id").isEmpty()) { HashMap<String, String> j = db.byId("job_orders", s.get("job_id")); if (j != null && j.get("status").equals("completed")) db.update("job_orders", s.get("job_id"), "status", "closed"); }
        return pid;
    }
}
