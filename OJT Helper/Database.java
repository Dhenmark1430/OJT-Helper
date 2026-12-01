package ojthelper;

import java.nio.file.Files;
import java.nio.file.Path;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.sql.*;
import java.time.LocalDate;
import java.util.*;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/**
 * Opens the local SQLite file through JDBC and handles the app's rules.
 * The screens in OJTHelper.java call these methods instead of writing their own SQL.
 */
public class Database implements AutoCloseable {
    private final Connection connection;
    private Map<String, String> user;
    public static final String[] CATEGORIES = {"Information Technology", "Design & Creative",
        "Business & Administration", "Engineering", "Hospitality", "Other"};

    public Database(String filename) throws Exception {
        // In NetBeans, add sqlite-jdbc-3.54.1.0.jar under Libraries. The driver
        // opens the SQLite file locally when OJT Helper starts.
        try {
            Class.forName("org.sqlite.JDBC");
        } catch (ClassNotFoundException e) {
            throw new IllegalStateException(
                "SQLite JDBC is missing. In NetBeans, right-click Libraries, "
                + "choose Add JAR/Folder, and select sqlite-jdbc-3.54.1.0.jar.", e);
        }
        Path file = Path.of(filename).toAbsolutePath();
        Files.createDirectories(file.getParent());
        connection = DriverManager.getConnection("jdbc:sqlite:" + file);
        try {
            execute("PRAGMA foreign_keys = ON");
            execute("PRAGMA busy_timeout = 5000");
            initialize();
        } catch (Exception e) {
            try { connection.close(); } catch (SQLException closeError) { e.addSuppressed(closeError); }
            throw e;
        }
    }

    // The first startup creates the tables and accounts together. Using one
    // transaction keeps a failed startup from leaving half of the defaults.
    private void initialize() throws Exception {
        // Keep database.sql at the top of src. NetBeans copies it to the
        // top of the build output so it is available as a classpath resource.
        // The source folder is also supported when running directly from the project.
        String schema;
        try (var input = Database.class.getResourceAsStream("/database.sql")) {
            schema = input == null
                ? Files.readString(Path.of("src", "database.sql"))
                : new String(input.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        }
        // This small schema uses simple CREATE statements ending with semicolons.
        schema = schema.replaceAll("(?m)^\\s*--[^\\r\\n]*", "");
        execute("BEGIN IMMEDIATE");
        try {
            for (String statement : schema.split(";")) {
                if (!statement.isBlank()) execute(statement.trim());
            }
            // Seed only once, so deleting a default user will not bring it back.
            if (rows("PRAGMA user_version").get(0).get("user_version").equals("0")) {
                seedAccounts();
                execute("PRAGMA user_version = 1");
            }
            execute("COMMIT");
        } catch (Exception e) {
            execute("ROLLBACK");
            throw e;
        }
    }
    // Prepared statements put values in ? placeholders, not directly into SQL.
    int execute(String sql, Object... values) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            for (int i = 0; i < values.length; i++) statement.setObject(i + 1, values[i]);
            statement.execute();
            return Math.max(0, statement.getUpdateCount());
        }
    }

    List<Map<String, String>> rows(String sql, Object... values) throws SQLException {
        List<Map<String, String>> result = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            for (int i = 0; i < values.length; i++) statement.setObject(i + 1, values[i]);
            try (ResultSet data = statement.executeQuery()) {
                while (data.next()) {
                    Map<String, String> row = new LinkedHashMap<>();
                    for (int i = 1; i <= data.getMetaData().getColumnCount(); i++) {
                        String value = data.getString(i);
                        row.put(data.getMetaData().getColumnLabel(i), value == null ? "" : value);
                    }
                    result.add(row);
                }
            }
        }
        return result;
    }

    private int addUser(String role, String name, String username, String email, String password) throws Exception {
        // Each account gets a different salt, even if two passwords match.
        byte[] salt = new byte[16];
        new SecureRandom().nextBytes(salt);
        String encodedSalt = Base64.getEncoder().encodeToString(salt);
        execute("INSERT INTO users(role,name,username,email,password_hash,password_salt) VALUES(?,?,?,?,?,?)",
            role, name, username, email, hash(password, encodedSalt), encodedSalt);
        return Integer.parseInt(rows("SELECT last_insert_rowid() AS id").get(0).get("id"));
    }

    // PBKDF2 is built into Java. The database never stores the actual password.
    private String hash(String password, String salt) throws Exception {
        PBEKeySpec spec = new PBEKeySpec(password.toCharArray(), Base64.getDecoder().decode(salt), 120000, 256);
        byte[] value = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
        spec.clearPassword();
        return Base64.getEncoder().encodeToString(value);
    }

    private Map<String, String> safeUser(Map<String, String> account) {
        Map<String, String> result = new LinkedHashMap<>(account);
        result.remove("password_hash");
        result.remove("password_salt");
        return result;
    }

    public void login(String username, String password) throws Exception {
        // Find the account by username or email, then compare password hashes.
        String name = required(username, "Username", 160);
        List<Map<String, String>> list = rows("SELECT * FROM users WHERE username = ? OR email = ?", name, name);
        if (list.isEmpty()) throw new Exception("Incorrect username or password.");
        Map<String, String> account = list.get(0);
        byte[] actual = Base64.getDecoder().decode(hash(password, account.get("password_salt")));
        byte[] expected = Base64.getDecoder().decode(account.get("password_hash"));
        if (!MessageDigest.isEqual(actual, expected)) throw new Exception("Incorrect username or password.");
        user = safeUser(account);
    }

    public void register(String role, String name, String username, String email, String password) throws Exception {
        if (!role.equals("student")) throw new Exception("Only students can register here. Company accounts are created by the administrator.");
        int id = createAccount("student", name, username, email, password);
        user = safeUser(rows("SELECT * FROM users WHERE id = ?", id).get(0));
    }

    private int createAccount(String role, String name, String username, String email, String password) throws Exception {
        name = required(name, "Name", 100);
        username = required(username, "Username", 30);
        email = validEmail(email);
        if (!username.matches("[A-Za-z0-9_]{3,30}")) throw new Exception("Username: use 3-30 letters, numbers, or underscores.");
        if (password.length() < 8 || password.length() > 128) throw new Exception("New passwords must have 8-128 characters.");
        if (!rows("SELECT id FROM users WHERE username = ? OR email = ?", username, email).isEmpty())
            throw new Exception("This username or email is already registered.");
        return addUser(role, name, username, email, password);
    }

    public Map<String, String> getUser() throws SQLException {
        if (user == null) return null;
        List<Map<String,String>> latest = rows("SELECT * FROM users WHERE id=?", user.get("id"));
        user = latest.isEmpty() ? null : safeUser(latest.get(0));
        return user == null ? null : new LinkedHashMap<>(user);
    }
    public void logout() { user = null; }
    private int userId() throws Exception {
        if (getUser() == null) throw new Exception("Please log in again. This account may have been removed by the administrator.");
        return Integer.parseInt(user.get("id"));
    }
    private void role(String expected) throws Exception {
        userId();
        if (!user.get("role").equals(expected)) throw new Exception("This action is for " + expected + " accounts.");
    }

    public List<Map<String, String>> openings() throws Exception {
        // A company manages its own openings. A student browses open postings.
        int id = userId();
        if (user.get("role").equals("admin")) return List.of();
        if (user.get("role").equals("company")) {
            return rows("SELECT o.*, u.name AS company_name, "
                + "(SELECT COUNT(*) FROM applications WHERE opening_id=o.id) AS applicant_count "
                + "FROM openings o JOIN users u ON u.id=o.company_id WHERE o.company_id=? ORDER BY o.id DESC", id);
        }
        return rows("SELECT o.*, u.name AS company_name, u.bio AS company_bio, "
            + "(SELECT status FROM applications WHERE opening_id=o.id AND student_id=?) AS application_status, "
            + "(SELECT COUNT(*) FROM applications WHERE opening_id=o.id AND status='Accepted') AS filled_slots "
            + "FROM openings o JOIN users u ON u.id=o.company_id WHERE o.status='Open' "
            + "AND (o.deadline='' OR o.deadline>=?) ORDER BY o.id DESC", id, LocalDate.now().toString());
    }

    public List<Map<String, String>> applications() throws Exception {
        // SQLite joins applications to people and openings by ID. The WHERE
        // clause restricts which applications the signed-in account can see.
        int id = userId();
        if (user.get("role").equals("admin")) return List.of();
        if (user.get("role").equals("student")) {
            return rows("SELECT a.*, o.title, o.location, o.mode, o.status AS opening_status, u.name AS company_name "
                + "FROM applications a JOIN openings o ON o.id=a.opening_id JOIN users u ON u.id=o.company_id "
                + "WHERE a.student_id=? ORDER BY a.id DESC", id);
        }
        return rows("SELECT a.*, o.title, u.name AS student_name, u.email, u.phone, u.school, u.course, u.target_hours, u.bio, u.photo "
            + "FROM applications a JOIN openings o ON o.id=a.opening_id JOIN users u ON u.id=a.student_id "
            + "WHERE o.company_id=? ORDER BY a.id DESC", id);
    }

    public void saveOpening(int openingId, Map<String, String> form) throws Exception {
        role("company");
        String title = required(form.get("title"), "Title", 100);
        String category = required(form.get("category"), "Category", 60);
        if (!Arrays.asList(CATEGORIES).contains(category)) throw new Exception("Choose a valid category.");
        String location = required(form.get("location"), "Location", 120);
        String mode = form.get("mode");
        if (!List.of("On-site", "Hybrid", "Remote").contains(mode)) throw new Exception("Choose a valid work setup.");
        int slots = integer(form.get("slots"), "Slots", 1, 1000);
        int hours = integer(form.get("required_hours"), "Required hours", 1, 5000);
        String deadline = optional(form.get("deadline"), "Deadline", 10);
        if (!deadline.isEmpty()) {
            try { LocalDate.parse(deadline); } catch (Exception e) { throw new Exception("Deadline: use YYYY-MM-DD, or leave it blank."); }
        }
        String allowance = optional(form.get("allowance"), "Allowance", 160);
        String description = required(form.get("description"), "Description", 4000);
        String requirements = optional(form.get("requirements"), "Requirements", 2000);
        if (openingId == 0) {
            execute("INSERT INTO openings(title,category,location,mode,slots,required_hours,allowance,deadline,description,requirements,company_id) VALUES(?,?,?,?,?,?,?,?,?,?,?)",
                title, category, location, mode, slots, hours, allowance, deadline, description, requirements, userId());
        } else {
            ownedOpening(openingId);
            int filled = Integer.parseInt(rows("SELECT COUNT(*) AS total FROM applications WHERE opening_id=? AND status='Accepted'", openingId).get(0).get("total"));
            if (slots < filled) throw new Exception("This opening already has " + filled + " accepted applicants.");
            execute("UPDATE openings SET title=?,category=?,location=?,mode=?,slots=?,required_hours=?,allowance=?,deadline=?,description=?,requirements=? WHERE id=?",
                title, category, location, mode, slots, hours, allowance, deadline, description, requirements, openingId);
        }
    }

    private void ownedOpening(int id) throws Exception {
        role("company");
        if (rows("SELECT id FROM openings WHERE id=? AND company_id=?", id, userId()).isEmpty())
            throw new Exception("Opening not found for this company.");
    }

    public void setOpeningStatus(int id, String status) throws Exception {
        ownedOpening(id);
        if (!List.of("Open", "Closed").contains(status)) throw new Exception("Invalid opening status.");
        execute("UPDATE openings SET status=? WHERE id=?", status, id);
    }

    public void apply(int openingId, String message) throws Exception {
        role("student");
        // Hold the write lock while checking eligibility and saving the application.
        execute("BEGIN IMMEDIATE");
        try {
        if (isPlaced()) throw new Exception("You already have an accepted OJT placement. You cannot apply to another opening.");
        List<Map<String, String>> list = rows("SELECT * FROM openings WHERE id=? AND status='Open' AND (deadline='' OR deadline>=?)", openingId, LocalDate.now().toString());
        if (list.isEmpty()) throw new Exception("This opening is no longer accepting applications.");
        if (!rows("SELECT id FROM applications WHERE opening_id=? AND student_id=?", openingId, userId()).isEmpty())
            throw new Exception("You have already applied to this opening.");
        int filled = Integer.parseInt(rows("SELECT COUNT(*) AS total FROM applications WHERE opening_id=? AND status='Accepted'", openingId).get(0).get("total"));
        if (filled >= Integer.parseInt(list.get(0).get("slots"))) throw new Exception("All slots are filled.");
        execute("INSERT INTO applications(opening_id,student_id,message) VALUES(?,?,?)", openingId, userId(), optional(message, "Introduction", 2000));
        execute("COMMIT");
        } catch (Exception e) { execute("ROLLBACK"); throw e; }
    }

    public boolean isPlaced() throws Exception {
        role("student");
        return user.get("placed").equals("1");
    }

    public void withdraw(int id) throws Exception {
        role("student");
        execute("BEGIN IMMEDIATE");
        try {
        if (!rows("SELECT id FROM applications WHERE id=? AND student_id=? AND status='Accepted'", id, userId()).isEmpty())
            throw new Exception("An accepted placement is final and cannot be withdrawn.");
        if (execute("DELETE FROM applications WHERE id=? AND student_id=?", id, userId()) == 0)
            throw new Exception("Application not found for this student.");
        execute("COMMIT");
        } catch (Exception e) { execute("ROLLBACK"); throw e; }
    }

    public void decide(int id, String status) throws Exception {
        role("company");
        if (!List.of("Pending", "Accepted", "Rejected").contains(status)) throw new Exception("Invalid application status.");
        execute("BEGIN IMMEDIATE");
        try {
        List<Map<String, String>> list = rows("SELECT a.*, o.slots, u.placed FROM applications a JOIN openings o ON o.id=a.opening_id JOIN users u ON u.id=a.student_id WHERE a.id=? AND o.company_id=?", id, userId());
        if (list.isEmpty()) throw new Exception("Application not found for this company.");
        Map<String, String> item = list.get(0);
        if (item.get("status").equals("Cancelled")) throw new Exception("This application was cancelled because the student was accepted elsewhere.");
        if (item.get("status").equals("Accepted") && !status.equals("Accepted")) throw new Exception("An accepted placement is final and cannot be changed.");
        if (status.equals("Accepted")) {
            if (item.get("placed").equals("1") && !item.get("status").equals("Accepted"))
                throw new Exception("This student already has an accepted placement.");
            int filled = Integer.parseInt(rows("SELECT COUNT(*) AS total FROM applications WHERE opening_id=? AND status='Accepted' AND id<>?", item.get("opening_id"), id).get(0).get("total"));
            if (filled >= Integer.parseInt(item.get("slots"))) throw new Exception("All slots are filled. Edit the opening to add more slots.");
        }
        execute("UPDATE applications SET status=? WHERE id=?", status, id);
        if (status.equals("Accepted")) {
            // Store the placement flag and cancel the other pending choices in
            // the same transaction as the acceptance. All changes save together.
            execute("UPDATE users SET placed=1 WHERE id=?", item.get("student_id"));
            execute("UPDATE applications SET status='Cancelled' WHERE student_id=? AND id<>? AND status='Pending'", item.get("student_id"), id);
        }
        execute("COMMIT");
        } catch (Exception e) { execute("ROLLBACK"); throw e; }
    }

    public void saveProfile(Map<String, String> form) throws Exception {
        role("student");
        int id = userId();
        String name = required(form.get("name"), "Name", 100);
        String email = validEmail(form.get("email"));
        if (!rows("SELECT id FROM users WHERE email=? AND id<>?", email, id).isEmpty()) throw new Exception("This email is already registered.");
        String website = optional(form.get("website"), "Website", 200);
        if (!website.isEmpty()) {
            try {
                java.net.URI uri = new java.net.URI(website);
                if (!List.of("http", "https").contains(uri.getScheme()) || uri.getHost() == null) throw new Exception();
            } catch (Exception e) { throw new Exception("Website: use a valid http:// or https:// address."); }
        }
        execute("UPDATE users SET name=?,email=?,phone=?,location=?,school=?,course=?,target_hours=?,website=?,bio=? WHERE id=?",
            name, email, optional(form.get("phone"), "Phone", 40), optional(form.get("location"), "Location", 120),
            optional(form.get("school"), "School", 160), optional(form.get("course"), "Course", 160),
            integer(form.getOrDefault("target_hours", "0"), "Required hours", 0, 5000), website,
            optional(form.get("bio"), "About", 2000), id);
        user = safeUser(rows("SELECT * FROM users WHERE id=?", id).get(0));
    }

    // Admin-only account management. The login screen never calls createCompany.
    public List<Map<String,String>> users() throws Exception {
        role("admin");
        return rows("SELECT id,role,name,username,email,location,placed FROM users ORDER BY role,name");
    }

    public void createCompany(Map<String,String> form) throws Exception {
        role("admin");
        String phone = optional(form.get("phone"), "Phone", 40);
        String location = optional(form.get("location"), "Location", 120);
        String bio = optional(form.get("bio"), "About company", 2000);
        execute("BEGIN IMMEDIATE");
        try {
            int id = createAccount("company", form.get("name"), form.get("username"), form.get("email"), form.get("password"));
            execute("UPDATE users SET phone=?,location=?,bio=? WHERE id=?", phone, location, bio, id);
            execute("COMMIT");
        } catch (Exception e) { execute("ROLLBACK"); throw e; }
    }

    public void removeUser(int id) throws Exception {
        role("admin");
        List<Map<String,String>> list = rows("SELECT role FROM users WHERE id=?", id);
        if (list.isEmpty()) throw new Exception("This account has already been removed.");
        if (id == userId() || list.get(0).get("role").equals("admin")) throw new Exception("Administrator accounts cannot be removed here.");
        execute("BEGIN IMMEDIATE");
        try {
            // Delete dependent records first so no broken links remain.
            execute("DELETE FROM applications WHERE student_id=? OR opening_id IN (SELECT id FROM openings WHERE company_id=?)", id, id);
            execute("DELETE FROM openings WHERE company_id=?", id);
            execute("DELETE FROM users WHERE id=?", id);
            execute("COMMIT");
        } catch (Exception e) { execute("ROLLBACK"); throw e; }
    }

    public void savePhoto(Path file) throws Exception {
        role("student");
        if (!Files.isRegularFile(file) || Files.size(file) > 5 * 1024 * 1024) throw new Exception("Choose a JPG or PNG photo smaller than 5 MB.");
        BufferedImage original;
        try (ImageInputStream input = ImageIO.createImageInputStream(file.toFile())) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) throw new Exception("This file is not a readable photo.");
            ImageReader reader = readers.next();
            try {
                reader.setInput(input);
                String format = reader.getFormatName();
                if (!format.equalsIgnoreCase("png") && !format.equalsIgnoreCase("jpeg")) throw new Exception("Choose a JPG or PNG photo.");
                if ((long) reader.getWidth(0) * reader.getHeight(0) > 25000000) throw new Exception("This photo is too large. Resize it below 25 megapixels.");
                original = reader.read(0);
            } finally { reader.dispose(); }
        }
        // Store a small square copy INSIDE SQLite, not a link to the original file.
        BufferedImage small = new BufferedImage(320, 320, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = small.createGraphics();
        g.setColor(java.awt.Color.WHITE); g.fillRect(0, 0, 320, 320);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        int side = Math.min(original.getWidth(), original.getHeight());
        int x = (original.getWidth() - side) / 2;
        int y = (original.getHeight() - side) / 2;
        g.drawImage(original, 0, 0, 320, 320, x, y, x + side, y + side, null);
        g.dispose();
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        ImageIO.write(small, "png", bytes);
        execute("UPDATE users SET photo=? WHERE id=?", Base64.getEncoder().encodeToString(bytes.toByteArray()), userId());
    }

    public void clearPhoto() throws Exception {
        role("student");
        execute("UPDATE users SET photo='' WHERE id=?", userId());
    }

    private String required(String value, String label, int max) throws Exception {
        String result = optional(value, label, max);
        if (result.isEmpty()) throw new Exception(label + " is required.");
        return result;
    }
    private String optional(String value, String label, int max) throws Exception {
        String result = value == null ? "" : value.trim();
        if (result.length() > max) throw new Exception(label + " must be " + max + " characters or fewer.");
        return result;
    }
    private int integer(String value, String label, int min, int max) throws Exception {
        try {
            int result = Integer.parseInt(value.trim());
            if (result < min || result > max) throw new Exception();
            return result;
        } catch (Exception e) { throw new Exception(label + ": enter a whole number from " + min + " to " + max + "."); }
    }
    private String validEmail(String value) throws Exception {
        String email = required(value, "Email", 160).toLowerCase(Locale.ROOT);
        if (!email.matches("[^\\s@]+@[^\\s@]+\\.[^\\s@]+")) throw new Exception("Enter a valid email address.");
        return email;
    }

    // The clean offline database starts with four accounts and empty lists
    // of openings and applications. These classroom passwords are in ACCOUNTS.txt.
    private void seedAccounts() throws Exception {
        addUser("admin", "OJT Administrator", "admin", "admin@ojthelper.example", "admin1234");
        addUser("company", "Northstar Digital", "northstar", "office@northstar.example", "Northstar1234");
        addUser("company", "Paper & Pixel Studio", "paperpixel", "office@paperpixel.example", "PaperPixel1234");
        addUser("student", "Alaska Evap", "Alaska Evap", "alaska@student.example", "1234");
    }
    @Override public void close() throws SQLException { connection.close(); }
}
