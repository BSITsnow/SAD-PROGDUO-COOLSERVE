<<<<<<< HEAD
# CoolServe (Java edition)
**An Integrated Sales, Inventory, and Service Job Order Management System** for 3MI Airconditioning System Services — Group PROGDUO.

Pure Java: **no XAMPP, no MySQL, no libraries to download.** Only a JDK (17 or newer) is needed.
It starts its own small web server and keeps its data in `data/coolserve.db`.

## Run it
1. Check Java: open the VS Code terminal and type `javac -version` (must show 17 or higher). If not, install a JDK (for example Temurin 21 from adoptium.net) and restart VS Code.
2. Open the `CoolServe` folder in VS Code (File > Open Folder).
3. Start it, either way:
   - **Windows:** in the terminal type `.\run.bat`
   - **Mac / Linux:** `sh run.sh`
   - or **Terminal > Run Build Task** in VS Code
4. Open **http://localhost:8080** and log in. Stop with `Ctrl+C`.

The first run creates sample data. To start fresh, stop the server and delete `data/coolserve.db`.
To use another port: `java -cp out coolserve.Server 9090`.

## Demo accounts (change them in Users before real use)
| Role | Username | Password |
|---|---|---|
| Owner / Operation Manager | `owner` | `Owner@123` |
| CS Coordinator | `cscoord` | `Coord@123` |
| Accountant | `accountant` | `Acct@123` |
| Technician | `tech1`, `tech2` | `Tech@123` |

Customers use the public form (no login): `http://localhost:8080/index.php?r=online/form`

## What it does (maps to the SAD requirements)
| Module | Requirements | Roles |
|---|---|---|
| Log in, roles, lockout after 5 failures, 30-minute session timeout, users | FR-01, FR-02, NFR-05 | all / Owner |
| Customers, aircon units, service history | FR-03, FR-14 | Owner, CS Coordinator, Accountant |
| Service requests (staff form + public online form) and automatic job order | FR-04, FR-05, FR-06 | Owner, CS Coordinator, customers |
| Scheduling with technician conflict warning | FR-07 | Owner, CS Coordinator |
| Technician "My Jobs": start, findings, materials used | FR-08 | Technician |
| Sales, payments, printable receipts | FR-09, FR-10 | Owner, Accountant |
| Inventory, automatic stock deduction, low-stock alerts, purchase requests, suppliers | FR-11 to FR-13 | Owner, Accountant (CS Coordinator views) |
| Reports, CSV export, dashboard | FR-15, FR-16 | Owner, Accountant |
| Audit log | FR-17 | Owner |

## Code map (MVC)
```
src/coolserve/Server.java   web server, sessions, routing, CSRF
src/coolserve/Store.java    file-backed tables (same table/column names as the SQL schema in Chapter 5)
src/coolserve/Logic.java    business rules (models): passwords, audit, inventory, scheduling, payments
src/coolserve/Pages.java    views + controllers: login, dashboard, users, customers, requests, online form
src/coolserve/Pages2.java   views + controllers: jobs, technician screens, sales, inventory, reports
web/assets/                 style.css, app.js
```

## Design
The look follows the UI/UX chapter of the SAD (Section 6.4): navy sidebar with an accent marker, KPI cards, blue table headers, status labels with word and color, low-stock alert cards, a phone-style layout for technicians, and a phone-style public request form with a confirmation page.

## Notes
- Passwords are stored as salted PBKDF2-SHA256 hashes; every form has a CSRF token; all output is escaped; every page checks the user's role; the web server listens only on your own computer (localhost).
- Data is stored in a file instead of MySQL so it runs with nothing installed. The SQL schema of the documentation (Chapter 5) is the design the tables follow; the PHP/MySQL edition is a separate download.
- Schedule-conflict rule: a technician is flagged if already assigned to an active job within 2 hours on the same date (`JOB_HOURS` in `Server.java`).
- Selling a completed job does not deduct materials again; they were deducted when the technician completed the job.
- Smoke-tested with a scripted run: login, lockout, requests, conflict check, job completion, stock deduction, billing, payments, inventory, reports, role access, CSRF, SQL-injection-style input, and script injection.
=======
# SAD-PROGDUO-COOLSERVE
>>>>>>> b347b06ad8e7766560aee48e710b3ced31b5699f
