package coolserve;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.function.Predicate;

/** Tiny file-backed table store. Table and column names match the SQL schema in Chapter 5 of the SAD. */
public final class Store {
    public static final Map<String, String> PK = new LinkedHashMap<>();
    static {
        for (String s : new String[]{"users:user_id", "customers:customer_id", "customer_units:unit_id", "suppliers:supplier_id", "inventory_items:item_id",
                "service_requests:request_id", "job_orders:job_id", "job_assignments:", "job_materials:", "sales:sale_id", "sale_items:", "payments:payment_id",
                "stock_movements:movement_id", "purchase_requests:pr_id", "audit_logs:log_id"}) {
            String[] p = s.split(":", -1); PK.put(p[0], p[1]);
        }
    }
    private final Path file;
    private Map<String, ArrayList<HashMap<String, String>>> t = new HashMap<>();
    private HashMap<String, Integer> seq = new HashMap<>();
    public final Object lock = new Object();

    public Store(Path file) { this.file = file; load(); }

    @SuppressWarnings("unchecked")
    private void load() {
        if (Files.exists(file)) {
            try (ObjectInputStream in = new ObjectInputStream(new BufferedInputStream(Files.newInputStream(file)))) {
                t = (Map<String, ArrayList<HashMap<String, String>>>) in.readObject(); seq = (HashMap<String, Integer>) in.readObject();
            } catch (Exception ex) { throw new RuntimeException("Cannot read data file " + file + ": " + ex.getMessage(), ex); }
        }
        for (String k : PK.keySet()) t.computeIfAbsent(k, x -> new ArrayList<>());
    }
    public boolean isEmpty() { return t.get("users").isEmpty(); }
    public synchronized void save() {
        try {
            Files.createDirectories(file.toAbsolutePath().getParent());
            Path tmp = Paths.get(file + ".tmp");
            try (ObjectOutputStream out = new ObjectOutputStream(new BufferedOutputStream(Files.newOutputStream(tmp)))) { out.writeObject(t); out.writeObject(seq); }
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException ex) { throw new UncheckedIOException(ex); }
    }
    /** Insert a row; the auto-number key is added when the table has one. Returns the new id (or 0). */
    public int insert(String table, Map<String, String> row) {
        HashMap<String, String> r = new HashMap<>(row); int id = 0; String pk = PK.get(table);
        if (!pk.isEmpty()) { id = seq.merge(table, 1, Integer::sum); r.put(pk, String.valueOf(id)); }
        t.get(table).add(r); return id;
    }
    public List<HashMap<String, String>> all(String table) { return t.get(table); }
    public List<HashMap<String, String>> where(String table, Predicate<Map<String, String>> p) { List<HashMap<String, String>> o = new ArrayList<>(); for (HashMap<String, String> r : t.get(table)) if (p.test(r)) o.add(r); return o; }
    public HashMap<String, String> one(String table, Predicate<Map<String, String>> p) { for (HashMap<String, String> r : t.get(table)) if (p.test(r)) return r; return null; }
    public HashMap<String, String> byId(String table, Object id) { String pk = PK.get(table), v = String.valueOf(id); return one(table, r -> v.equals(r.get(pk))); }
    public void update(String table, Object id, String... kv) { HashMap<String, String> r = byId(table, id); if (r != null) for (int i = 0; i < kv.length; i += 2) r.put(kv[i], kv[i + 1]); }
    public void delete(String table, Predicate<Map<String, String>> p) { t.get(table).removeIf(p::test); }
}
