package coolserve;

import java.time.LocalDate;

import static coolserve.U.m;

/** Sample data for testing and demos (same as database/seed.sql in the PHP version). */
final class Seed {
    static void run(Store db) {
        String[][] users = {{"Michael Gaytano", "owner", "Owner@123", "owner"}, {"CS Coordinator", "cscoord", "Coord@123", "cs_coordinator"}, {"Accountant", "accountant", "Acct@123", "accountant"}, {"Technician One", "tech1", "Tech@123", "technician"}, {"Technician Two", "tech2", "Tech@123", "technician"}};
        for (String[] u : users) db.insert("users", m("full_name", u[0], "username", u[1], "password_hash", Logic.hash(u[2]), "role", u[3], "status", "active", "failed_attempts", "0"));
        db.insert("suppliers", m("supplier_name", "WinterCool Main Branch", "contact_no", "09170000001")); db.insert("suppliers", m("supplier_name", "CoolParts Trading", "contact_no", "09170000002"));
        Object[][] items = {{1, "Window-type aircon 1.0 HP", "aircon_unit", 15500, 6, 2}, {1, "Split-type aircon 1.5 HP inverter", "aircon_unit", 38500, 4, 2}, {1, "Split-type aircon 2.0 HP inverter", "aircon_unit", 52000, 3, 1},
                {2, "Copper tube 1/4 x 3/8 (per meter)", "material", 420, 60, 20}, {2, "Refrigerant R32 (per kg)", "material", 950, 12, 5}, {2, "Mounting bracket (pair)", "material", 650, 10, 4}, {2, "Capacitor 35 uF", "material", 380, 3, 5},
                {0, "Installation service (split type)", "service", 3500, 0, 0}, {0, "Cleaning service (per unit)", "service", 1500, 0, 0}, {0, "Repair service (labor)", "service", 2500, 0, 0}, {0, "Preventive maintenance", "service", 1800, 0, 0}};
        for (Object[] i : items) db.insert("inventory_items", m("supplier_id", (int) i[0] == 0 ? "" : "" + i[0], "item_name", (String) i[1], "category", (String) i[2], "unit_price", "" + i[3], "qty_on_hand", "" + i[4], "reorder_level", "" + i[5]));
        String now = U.now(); String today = LocalDate.now().toString(), tomorrow = LocalDate.now().plusDays(1).toString();
        String[][] cust = {{"Maria Santos", "residential", "09171112222", "Brgy. Sta. Cruz, San Pascual, Batangas"}, {"Batangas Mini Mart", "commercial", "09183334444", "National Highway, San Pascual, Batangas"}, {"Reyes Cold Storage", "industrial", "09195556666", "Brgy. Antipolo, Batangas"}};
        for (String[] c : cust) db.insert("customers", m("name", c[0], "customer_type", c[1], "contact_no", c[2], "address", c[3], "created_at", now));
        String[][] units = {{"1", "Carrier", "Optima 1.0HP", "Window", "2024-03-10"}, {"2", "Kolin", "Inverter 1.5HP", "Split", "2025-05-02"}, {"2", "Kolin", "Inverter 1.5HP", "Split", "2025-05-02"}, {"3", "Daikin", "FTKM 2.0HP", "Split", "2023-11-20"}};
        for (String[] u : units) db.insert("customer_units", m("customer_id", u[0], "brand", u[1], "model", u[2], "unit_type", u[3], "install_date", u[4]));
        String[][] reqs = {{"1", "walk_in", "cleaning", "Weak cooling, needs cleaning"}, {"2", "phone", "repair", "One split unit leaking water"}, {"3", "facebook", "maintenance", "Quarterly maintenance"}};
        for (String[] r : reqs) db.insert("service_requests", m("customer_id", r[0], "received_by", "2", "channel", r[1], "service_type", r[2], "concern", r[3], "status", "job_created", "created_at", today + " 09:00:00"));
        db.insert("job_orders", m("request_id", "1", "unit_id", "1", "scheduled_date", today, "scheduled_time", "09:00:00", "status", "scheduled", "findings", ""));
        db.insert("job_orders", m("request_id", "2", "unit_id", "2", "scheduled_date", tomorrow, "scheduled_time", "10:00:00", "status", "scheduled", "findings", ""));
        db.insert("job_orders", m("request_id", "3", "unit_id", "4", "scheduled_date", "", "scheduled_time", "", "status", "pending", "findings", ""));
        db.insert("job_assignments", m("job_id", "1", "technician_id", "4")); db.insert("job_assignments", m("job_id", "2", "technician_id", "5"));
    }
}
