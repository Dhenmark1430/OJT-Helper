package ojthelper;

import java.awt.*;
import java.awt.event.*;
import java.nio.file.Path;
import java.util.concurrent.ExecutionException;
import java.time.LocalDate;
import java.util.*;
import java.util.List;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.filechooser.FileNameExtensionFilter;
import static ojthelper.Theme.*;

/** Main window. Simple Swing panels, buttons, listeners, and database calls. */
public class OJTHelper extends JFrame {
    private final Database db;
    private JPanel content;
    private Map<String, String> user;
    private List<Map<String, String>> openings = new ArrayList<>();
    private List<Map<String, String>> applications = new ArrayList<>();
    private String page = "Dashboard";
    private boolean signingIn;

    public OJTHelper(Database db) {
        super("OJT Helper - Find your training. Start your future.");
        this.db = db;
        setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        setSize(1220, 820);
        setMinimumSize(new Dimension(980, 720));
        setLocationRelativeTo(null);
        addWindowListener(new WindowAdapter() {
            @Override public void windowClosed(WindowEvent e) {
                // If authentication is still running, its completion handler closes the DB.
                if (!signingIn) closeDatabase();
            }
        });
        showLogin(false);
    }

    // Each screen is a plain panel. Switching screens replaces the content pane.
    private void showLogin(boolean register) {
        getRootPane().setDefaultButton(null);
        GraphPaper background = new GraphPaper();
        background.setLayout(new BorderLayout());
        JPanel brand = new JPanel(new FlowLayout(FlowLayout.LEFT, 12, 12));
        brand.setOpaque(false);
        brand.add(new Logo(100, RED));
        JPanel words = column();
        JLabel title = label("OJT HELPER", 57, true, Color.BLACK);
        title.setFont(new Font("Arial Black", Font.BOLD, 57));
        put(words, title, 0);
        put(words, label("\"Find your training. Start your future.\"", 21, true, Color.BLACK), 0);
        brand.add(words);
        background.add(brand, BorderLayout.NORTH);

        GradientCard card = new GradientCard();
        card.setLayout(new BorderLayout());
        card.setPreferredSize(new Dimension(530, register ? 650 : 560));
        JPanel form = column();
        form.setBorder(new EmptyBorder(register ? 26 : 66, register ? 88 : 110, 20, register ? 88 : 110));
        JPanel heading = new JPanel(new FlowLayout(FlowLayout.CENTER, 0, 0));
        heading.setOpaque(false);
        heading.add(label(register ? "Join us" : "Welcome", register ? 44 : 44, true, Color.WHITE));
        put(form, heading, 3);
        JSeparator underline = new JSeparator();
        underline.setForeground(Color.WHITE);
        underline.setMaximumSize(new Dimension(200, 2));
        underline.setPreferredSize(new Dimension(200, 2));
        JPanel underlineRow = new JPanel(new FlowLayout(FlowLayout.CENTER, 0, 0));
        underlineRow.setOpaque(false);
        underlineRow.add(underline);
        put(form, underlineRow, 0);
        form.add(Box.createVerticalStrut(register ? 18 : 34));

        JTextField name = new AuthInput("full name", false);
        JTextField email = new AuthInput("email address", false);
        JTextField username = new AuthInput("username", false);
        JPasswordField password = new AuthInput("password", true);
        JPasswordField confirm = new AuthInput("confirm password", true);
        if (register) {
            put(form, label("STUDENT/APPLICANT REGISTRATION", 11, true, CREAM), 12);
            addAuthInput(form, name, true);
            addAuthInput(form, email, true);
        }
        addAuthInput(form, username, register);
        addAuthInput(form, password, register);
        if (register) addAuthInput(form, confirm, true);
        JCheckBox showPassword = new JCheckBox("Show password");
        showPassword.setOpaque(false);
        showPassword.setForeground(new Color(246, 219, 208));
        showPassword.setFont(font(11, false));
        showPassword.addActionListener(e -> { password.setEchoChar(showPassword.isSelected() ? (char) 0 : '\u2022'); confirm.setEchoChar(showPassword.isSelected() ? (char) 0 : '\u2022'); });
        put(form, showPassword, 8);
        JLabel error = label(" ", 11, false, new Color(255, 237, 174));
        error.setToolTipText("Form messages");
        put(form, error, 8);
        JButton enter = button(register ? "CREATE ACCOUNT" : "ENTER  >", CREAM);
        enter.setForeground(RED);
        JPanel enterRow = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
        enterRow.setOpaque(false);
        enterRow.add(enter);
        put(form, enterRow, 16);
        JButton switchPage = new JButton(register ? "Already have an account? Log in" : "Student? Create an account");
        switchPage.setContentAreaFilled(false);
        switchPage.setBorderPainted(false);
        switchPage.setForeground(new Color(255, 231, 220));
        switchPage.setFont(font(13, false));
        switchPage.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        switchPage.addActionListener(e -> showLogin(!register));
        put(form, switchPage, register ? 4 : 18);
        
        JLabel motto = label("LEARN. CONNECT. TAKE THE NEXT STEP.", 9, false, new Color(248, 212, 204));
        put(form, motto, 0);
        card.add(form);
        JPanel center = new JPanel(new GridBagLayout());
        center.setOpaque(false);
        center.setBorder(new EmptyBorder(10, 20, 20, 20));
        center.add(card);
        background.add(scroll(center));
        setContentPane(background);
        getRootPane().setDefaultButton(enter);
        enter.addActionListener(e -> {
            if (signingIn) return;
            // Read the Swing fields here, on its UI thread, before starting the worker.
            String loginName = username.getText();
            String fullName = name.getText();
            String emailAddress = email.getText();
            String secret = new String(password.getPassword());
            if (register && !secret.equals(new String(confirm.getPassword()))) {
                error.setText("Your passwords do not match.");
                return;
            }
            signingIn = true;
            enter.setEnabled(false);
            switchPage.setEnabled(false);
            error.setText(register ? "Creating your account..." : "Signing in...");
            error.setToolTipText(null);
            // Password hashing and database access run in the background. The UI
            // can repaint and respond while the result is being checked.
            new SwingWorker<Void, Void>() {
                @Override protected Void doInBackground() throws Exception {
                    if (register) db.register("student", fullName, loginName, emailAddress, secret);
                    else db.login(loginName, secret);
                    return null;
                }

                @Override protected void done() {
                    signingIn = false;
                    if (!isDisplayable()) {
                        closeDatabase();
                        return;
                    }
                    try {
                        get();
                        showPage("Dashboard");
                    } catch (ExecutionException ex) {
                        String message = ex.getCause().getMessage();
                        error.setText(message);
                        error.setToolTipText(message);
                        password.requestFocusInWindow();
                        password.selectAll();
                    } catch (InterruptedException ex) {
                        Thread.currentThread().interrupt();
                        error.setText("Sign-in interrupted. Please try again.");
                    } finally {
                        enter.setEnabled(true);
                        switchPage.setEnabled(true);
                    }
                }
            }.execute();
        });
        refresh();
    }

    private void closeDatabase() {
        try {
            db.close();
        } catch (Exception ex) {
            System.err.println("Could not close the local database: " + ex.getMessage());
        }
    }

    private void addAuthInput(JPanel form, JTextField field, boolean small) {
        field.setMaximumSize(new Dimension(Integer.MAX_VALUE, small ? 40 : 51));
        field.setPreferredSize(new Dimension(280, small ? 40 : 51));
        if (small) field.setFont(font(17, true));
        put(form, field, small ? 8 : 17);
    }

    private boolean company() { return user.get("role").equals("company"); }
    private boolean admin() { return user.get("role").equals("admin"); }
    private int id(Map<String, String> row) { return Integer.parseInt(row.get("id")); }
    private int count(Map<String, String> row, String key) { return Integer.parseInt(row.getOrDefault(key, "0")); }
    private void refresh() { revalidate(); repaint(); }
    private void message(String text) { JOptionPane.showMessageDialog(this, text, "OJT Helper", JOptionPane.INFORMATION_MESSAGE); }
    private void error(Exception ex) { JOptionPane.showMessageDialog(this, ex.getMessage(), "Please check", JOptionPane.WARNING_MESSAGE); }

    private void showPage(String requested) {
        try {
            // Reload the signed-in account before displaying role-specific tools.
            // This also catches accounts deleted in another window on this PC.
            user = db.getUser();
            if (user == null) { showLogin(false); return; }
            String[] links = admin() ? new String[]{"Dashboard", "Manage users", "Add company"} : company()
                ? new String[]{"Dashboard", "Post opening", "My openings", "Applicants"}
                : new String[]{"Dashboard", "Browse companies", "My applications", "My profile"};
            if (!Arrays.asList(links).contains(requested)) requested = "Dashboard";
            openings = db.openings();
            applications = db.applications();
            page = requested;
            getRootPane().setDefaultButton(null);
            JPanel root = new JPanel(new BorderLayout());
            root.setBackground(PAGE);
            JPanel sidebar = new JPanel(new BorderLayout());
            sidebar.setBackground(RED);
            sidebar.setPreferredSize(new Dimension(246, 0));
            sidebar.setBorder(new EmptyBorder(30, 20, 20, 20));
            JPanel top = column();
            JPanel brand = row(new Logo(40, Color.WHITE), label("OJT Helper", 23, true, Color.WHITE));
            put(top, brand, 36);
            put(top, label(admin() ? "ADMIN WORKSPACE" : company() ? "COMPANY WORKSPACE" : "STUDENT WORKSPACE", 10, false, new Color(230, 189, 183)), 20);
            for (String link : links) {
                JButton nav = button(link, page.equals(link) ? new Color(164, 56, 55) : RED);
                nav.setHorizontalAlignment(SwingConstants.LEFT);
                nav.setMaximumSize(new Dimension(Integer.MAX_VALUE, 46));
                nav.addActionListener(e -> showPage(link));
                put(top, nav, 8);
            }
            sidebar.add(top, BorderLayout.NORTH);
            JPanel bottom = column();
            put(bottom, label(user.get("name"), 13, true, Color.WHITE), 5);
            put(bottom, label(admin() ? "Administrator" : company() ? "Company account" : "Student account", 11, false, new Color(230, 189, 183)), 20);
            JButton logout = button("Log out", RED);
            logout.addActionListener(e -> { db.logout(); showLogin(false); });
            put(bottom, logout, 0);
            sidebar.add(bottom, BorderLayout.SOUTH);
            root.add(sidebar, BorderLayout.WEST);
            JPanel workspace = new JPanel(new BorderLayout());
            workspace.setOpaque(false);
            JPanel bar = new JPanel(new BorderLayout());
            bar.setBackground(new Color(249, 250, 246));
            bar.setBorder(new EmptyBorder(18, 35, 18, 35));
            bar.add(label(page, 12, false, MUTED), BorderLayout.WEST);
            JButton reload = button("Refresh", MUTED);
            reload.setToolTipText("Load the latest applications, openings, and decisions from the database.");
            reload.addActionListener(e -> showPage(page));
            bar.add(row(label(LocalDate.now().toString(), 11, false, MUTED), reload), BorderLayout.EAST);
            workspace.add(bar, BorderLayout.NORTH);
            content = column();
            content.setBorder(new EmptyBorder(32, 35, 30, 35));
            workspace.add(scroll(content));
            JLabel footer = label("OJT Helper  /  Find your training. Start your future.", 10, false, MUTED);
            footer.setBorder(new EmptyBorder(12, 35, 15, 35));
            workspace.add(footer, BorderLayout.SOUTH);
            root.add(workspace);
            setContentPane(root);
            switch (page) {
                case "Dashboard" -> dashboard();
                case "Browse companies" -> browse();
                case "My applications" -> myApplications();
                case "Post opening" -> openingForm(null);
                case "My openings" -> myOpenings();
                case "Applicants" -> applicants();
                case "My profile" -> profile();
                case "Manage users" -> manageUsers();
                case "Add company" -> addCompany();
                default -> dashboard();
            }
            refresh();
        } catch (Exception ex) { error(ex); }
    }

    private void heading(String eyebrow, String title, String subtitle) {
        put(content, label(eyebrow, 10, true, RED), 12);
        put(content, label(title, 30, true, INK), 8);
        put(content, paragraph(subtitle, 13, MUTED), 25);
    }

    private void dashboard() throws Exception {
        if (admin()) { adminDashboard(); return; }
        heading("YOUR NEXT CHAPTER", "Welcome, " + user.get("name") + ".", "Choose an action. A good next step starts here.");
        long pending = applications.stream().filter(item -> item.get("status").equals("Pending")).count();
        long accepted = applications.stream().filter(item -> item.get("status").equals("Accepted")).count();
        long open = openings.stream().filter(item -> item.get("status").equals("Open")).count();
        JPanel stats = new JPanel(new GridLayout(1, 3, 20, 0));
        stats.setOpaque(false);
        String[] numbers = {"" + open, "" + applications.size(), "" + (company() ? pending : accepted)};
        String[] names = {"Open opportunities", company() ? "Total applications" : "Applications sent", company() ? "Awaiting review" : "Accepted applications"};
        for (int i = 0; i < 3; i++) {
            JPanel stat = column();
            put(stat, label(numbers[i], 30, true, RED), 3);
            put(stat, label(names[i], 11, false, MUTED), 0);
            stats.add(stat);
        }
        stats.setMaximumSize(new Dimension(Integer.MAX_VALUE, 77));
        put(content, stats, 24);
        String[] titles = company() ? new String[]{"Post opening", "My openings", "Applicants"}
            : new String[]{"Browse companies", "My applications", "My profile"};
        String[] descriptions = company() ? new String[]{"Make room for a fresh perspective.", "Manage the opportunities you share.", "Meet your next student trainee."}
            : new String[]{"Find a place where you can grow.", "Follow every step of your journey.", "Let companies get to know you."};
        JPanel cards = new JPanel(new GridLayout(company() ? 2 : 1, company() ? 2 : 3, 22, 22));
        cards.setOpaque(false);
        cards.setMaximumSize(new Dimension(Integer.MAX_VALUE, company() ? 400 : 226));
        for (int i = 0; i < titles.length; i++) {
            String target = titles[i];
            JPanel card = card();
            card.setLayout(new BorderLayout(0, 16));
            JPanel words = column();
            put(words, label("0" + (i + 1), 12, true, RED), 15);
            put(words, label(target, 19, true, INK), 8);
            put(words, paragraph(descriptions[i], 12, MUTED), 0);
            card.add(words);
            JButton openButton = button("Open   >", GREEN);
            openButton.addActionListener(e -> showPage(target));
            card.add(openButton, BorderLayout.SOUTH);
            cards.add(card);
        }
        put(content, cards, 28);
        put(content, label(company() ? "Recent applicants" : "Your latest applications", 17, true, INK), 15);
        if (applications.isEmpty()) empty("Your next chapter starts here.", company() ? "Post an opening to welcome your first applicants." : "Browse companies and send your first application.");
        else for (Map<String, String> item : applications.subList(0, Math.min(3, applications.size()))) {
            JPanel card = card();
            card.setLayout(new BorderLayout(15, 0));
            JPanel words = column();
            put(words, label(company() ? item.get("student_name") : item.get("title"), 14, true, INK), 3);
            put(words, label(company() ? item.get("title") : item.get("company_name"), 12, false, MUTED), 0);
            card.add(words);
            card.add(badge(item.get("status")), BorderLayout.EAST);
            put(content, card, 10);
        }
    }

    private void empty(String title, String subtitle) {
        JPanel panel = card();
        panel.setLayout(new BorderLayout(0, 8));
        panel.add(label(title, 17, true, INK), BorderLayout.NORTH);
        panel.add(paragraph(subtitle, 12, MUTED));
        put(content, panel, 12);
    }

    private void adminDashboard() throws Exception {
        heading("ADMINISTRATION", "Welcome, Administrator.", "Manage student accounts and create company logins from one place.");
        List<Map<String,String>> users = db.users();
        long students = users.stream().filter(item -> item.get("role").equals("student")).count();
        long companies = users.stream().filter(item -> item.get("role").equals("company")).count();
        long placed = users.stream().filter(item -> item.get("role").equals("student") && item.get("placed").equals("1")).count();
        JPanel stats = new JPanel(new GridLayout(1, 3, 20, 0)); stats.setOpaque(false);
        String[] counts = {"" + students, "" + companies, "" + placed};
        String[] captions = {"Student accounts", "Company accounts", "Accepted students"};
        for (int i = 0; i < counts.length; i++) {
            JPanel stat = column(); put(stat, label(counts[i], 32, true, RED), 6); put(stat, label(captions[i], 12, false, MUTED), 0); stats.add(stat);
        }
        stats.setMaximumSize(new Dimension(Integer.MAX_VALUE, 80)); put(content, stats, 26);
        JPanel actions = new JPanel(new GridLayout(1, 2, 22, 0)); actions.setOpaque(false);
        String[] titles = {"Manage users", "Add company"};
        String[] descriptions = {"View accounts and remove students or companies.", "Create the login a company will use to post openings."};
        for (int i = 0; i < titles.length; i++) {
            String target = titles[i]; JPanel tile = card(); tile.setLayout(new BorderLayout(0, 22)); JPanel words = column();
            put(words, label(target, 23, true, INK), 12); put(words, paragraph(descriptions[i], 13, MUTED), 0); tile.add(words);
            JButton open = button("Open  >", GREEN); open.addActionListener(e -> showPage(target)); tile.add(open, BorderLayout.SOUTH); actions.add(tile);
        }
        actions.setMaximumSize(new Dimension(Integer.MAX_VALUE, 210)); put(content, actions, 28);
        empty("Student sign-up is open. Company sign-up is managed here.", "Accepted students are locked to one placement. Profile photos are available only on student accounts.");
    }

    private void manageUsers() throws Exception {
        heading("ACCOUNT MANAGEMENT", "Manage users", "Search student and company accounts. Administrator accounts are protected.");
        List<Map<String,String>> users = db.users();
        JTextField search = new JTextField(24); fieldStyle(search); search.getAccessibleContext().setAccessibleName("Search users");
        JComboBox<String> filter = new JComboBox<>(new String[]{"All accounts", "student", "company", "admin"}); fieldStyle(filter);
        put(content, row(label("Search", 12, true, MUTED), search, filter), 22);
        JPanel results = column(); put(content, results, 0);
        Runnable display = () -> {
            results.removeAll(); int found = 0;
            for (Map<String,String> item : users) {
                if (!(item.get("name") + " " + item.get("username") + " " + item.get("email")).toLowerCase(Locale.ROOT).contains(search.getText().toLowerCase(Locale.ROOT).trim())) continue;
                if (filter.getSelectedIndex() > 0 && !item.get("role").equals(filter.getSelectedItem())) continue;
                found++;
                JPanel tile = card(); tile.setLayout(new BorderLayout(18, 8)); JPanel words = column();
                put(words, label(item.get("name"), 20, true, INK), 7);
                put(words, label("@" + item.get("username") + "  /  " + item.get("role"), 12, true, RED), 7);
                put(words, label(item.get("email"), 12, false, MUTED), 0);
                if (item.get("placed").equals("1")) put(words, label("Accepted placement", 11, true, GREEN), 0);
                tile.add(words);
                if (item.get("role").equals("admin")) tile.add(label("Protected admin", 12, true, MUTED), BorderLayout.EAST);
                else {
                    JButton remove = button("Remove user", RED);
                    remove.addActionListener(e -> {
                        String consequence = item.get("role").equals("company")
                            ? "Its openings and all applications to them will also be removed. Accepted students remain locked to their placement."
                            : "The student's applications and profile photo will also be removed.";
                        if (JOptionPane.showConfirmDialog(this, "Remove " + item.get("name") + " (@" + item.get("username") + ")?\n" + consequence + "\nThis cannot be undone.", "Remove account", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE) != JOptionPane.YES_OPTION) return;
                        try { db.removeUser(id(item)); showPage("Manage users"); message("Account removed."); } catch (Exception ex) { error(ex); }
                    });
                    tile.add(remove, BorderLayout.EAST);
                }
                put(results, tile, 15);
            }
            if (found == 0) put(results, label("No matching accounts.", 13, false, MUTED), 10);
            results.revalidate(); results.repaint();
        };
        onTextChange(search, display); filter.addActionListener(e -> display.run()); display.run();
    }

    private void passwordInput(JPanel form, Map<String,JComponent> fields, String key, String caption) {
        put(form, label(caption, 12, true, INK), 7);
        JPasswordField password = new JPasswordField(); fieldStyle(password);
        password.getAccessibleContext().setAccessibleName(caption);
        password.setMaximumSize(new Dimension(Integer.MAX_VALUE, 43)); fields.put(key, password); put(form, password, 18);
    }

    private void addCompany() {
        heading("ADMIN-ONLY COMPANY SETUP", "Add company", "Create a company login. Give its username and password to the company.");
        JPanel form = card(); form.setLayout(new BoxLayout(form, BoxLayout.Y_AXIS));
        Map<String,JComponent> fields = new LinkedHashMap<>();
        input(form, fields, "name", "Company name *", "", 1);
        input(form, fields, "username", "Username (3-30 letters, numbers, or underscores) *", "", 1);
        input(form, fields, "email", "Company email *", "", 1);
        passwordInput(form, fields, "password", "Password (at least 8 characters) *");
        passwordInput(form, fields, "confirm_password", "Confirm password *");
        input(form, fields, "phone", "Company phone (optional)", "", 1);
        input(form, fields, "location", "Company location (optional)", "", 1);
        input(form, fields, "bio", "About the company (optional)", "", 4);
        JButton create = button("Create company account");
        create.addActionListener(e -> {
            try {
                Map<String,String> data = values(fields);
                if (!data.get("password").equals(data.get("confirm_password"))) throw new Exception("Passwords do not match.");
                db.createCompany(data); showPage("Manage users");
                message("Company account created.\nUsername: " + data.get("username") + "\nGive the company the password you entered.");
            } catch (Exception ex) { error(ex); }
        });
        put(form, create, 0); put(content, form, 10);
    }

    private void onTextChange(JTextField field, Runnable action) {
        field.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { action.run(); }
            @Override public void removeUpdate(DocumentEvent e) { action.run(); }
            @Override public void changedUpdate(DocumentEvent e) { action.run(); }
        });
    }

    private void browse() {
        heading("EXPLORE YOUR OPTIONS", "Find your training.", "A place to learn, a team to meet, a future to begin.");
        if (user.get("placed").equals("1")) empty("You already have an accepted placement.", "You can view openings, but further applications are disabled.");
        JTextField search = new JTextField(23);
        fieldStyle(search);
        search.getAccessibleContext().setAccessibleName("Search openings");
        List<String> categoryNames = new ArrayList<>(List.of("All categories"));
        categoryNames.addAll(Arrays.asList(Database.CATEGORIES));
        JComboBox<String> category = new JComboBox<>(categoryNames.toArray(String[]::new));
        JComboBox<String> mode = new JComboBox<>(new String[]{"All work setups", "On-site", "Hybrid", "Remote"});
        fieldStyle(category); fieldStyle(mode);
        JPanel filters = column();
        put(filters, row(label("Search", 12, true, MUTED), search), 10);
        put(filters, row(category, mode), 0);
        put(content, filters, 20);
        JPanel results = column();
        put(content, results, 0);
        Runnable filter = () -> {
            results.removeAll();
            int found = 0;
            for (Map<String, String> item : openings) {
                String combined = (item.get("title") + " " + item.get("company_name") + " " + item.get("location")).toLowerCase(Locale.ROOT);
                if (!combined.contains(search.getText().toLowerCase(Locale.ROOT).trim())) continue;
                if (category.getSelectedIndex() > 0 && !item.get("category").equals(category.getSelectedItem())) continue;
                if (mode.getSelectedIndex() > 0 && !item.get("mode").equals(mode.getSelectedItem())) continue;
                found++;
                JPanel card = card();
                card.setLayout(new BorderLayout(0, 16));
                JPanel words = column();
                put(words, label(item.get("company_name"), 12, true, RED), 9);
                put(words, label(item.get("title"), 21, true, INK), 8);
                put(words, label(item.get("location") + "  |  " + item.get("mode") + "  |  " + item.get("required_hours") + " hours", 12, false, MUTED), 10);
                put(words, paragraph(item.get("description"), 13, MUTED), 0);
                card.add(words);
                JPanel bottom = new JPanel(new BorderLayout()); bottom.setOpaque(false);
                String status = item.get("application_status");
                bottom.add(label(status.isEmpty() ? Math.max(0, count(item, "slots") - count(item, "filled_slots")) + " slots available" : "Application: " + status, 12, false, MUTED));
                JButton view = button("View details  >");
                view.addActionListener(e -> details(item));
                bottom.add(view, BorderLayout.EAST);
                card.add(bottom, BorderLayout.SOUTH);
                put(results, card, 15);
            }
            if (found == 0) put(results, label("No openings found. Try a different search or filter.", 13, false, MUTED), 15);
            results.revalidate(); results.repaint();
        };
        onTextChange(search, filter);
        category.addActionListener(e -> filter.run());
        mode.addActionListener(e -> filter.run());
        filter.run();
    }

    private JDialog dialog(String title, JPanel body) {
        JDialog dialog = new JDialog(this, title, true);
        body.setBorder(new EmptyBorder(28, 30, 28, 30));
        JScrollPane pane = scroll(body);
        JPanel wrap = new JPanel(new BorderLayout()); wrap.setBackground(Color.WHITE); wrap.add(pane);
        dialog.setContentPane(wrap);
        dialog.setSize(620, 650);
        dialog.setLocationRelativeTo(this);
        dialog.getRootPane().setFocusable(true);
        dialog.addWindowListener(new WindowAdapter() {
            @Override public void windowOpened(WindowEvent e) {
                SwingUtilities.invokeLater(() -> { dialog.getRootPane().requestFocusInWindow(); pane.getVerticalScrollBar().setValue(0); });
            }
        });
        dialog.getRootPane().registerKeyboardAction(e -> dialog.dispose(), KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), JComponent.WHEN_IN_FOCUSED_WINDOW);
        return dialog;
    }

    private void details(Map<String, String> item) {
        JPanel body = column();
        put(body, label(item.get("company_name"), 13, true, RED), 10);
        put(body, label(item.get("title"), 25, true, INK), 10);
        put(body, label(item.get("location") + "  /  " + item.get("mode") + "  /  " + item.get("required_hours") + " hours", 12, false, MUTED), 20);
        section(body, "About the role", item.get("description"));
        section(body, "What you'll need", item.get("requirements").isEmpty() ? "No additional requirements listed." : item.get("requirements"));
        section(body, "Allowance", item.get("allowance").isEmpty() ? "Not specified" : item.get("allowance"));
        section(body, "Deadline", item.get("deadline").isEmpty() ? "No deadline" : item.get("deadline"));
        section(body, "About the company", item.get("company_bio"));
        JDialog dialog = dialog("Opening details", body);
        if (!item.get("application_status").isEmpty()) put(body, label("You've already applied. Status: " + item.get("application_status"), 13, true, GREEN), 15);
        else if (user.get("placed").equals("1")) put(body, paragraph("You already have an accepted OJT placement. You cannot apply to another opening.", 13, RED), 15);
        else if (count(item, "filled_slots") >= count(item, "slots")) put(body, label("All slots are filled.", 13, true, RED), 15);
        else {
            JTextArea intro = new JTextArea(4, 25); intro.setLineWrap(true); intro.setWrapStyleWord(true); fieldStyle(intro);
            put(body, label("A short introduction (optional)", 13, true, INK), 8);
            put(body, intro, 12);
            put(body, paragraph("Your name, contact details, student profile, and profile photo are shared with this company when you apply.", 11, MUTED), 18);
            JButton apply = button("Send application  >");
            apply.addActionListener(e -> { try { db.apply(id(item), intro.getText()); dialog.dispose(); showPage("My applications"); message("Application sent. Good luck!"); } catch (Exception ex) { error(ex); } });
            put(body, apply, 10);
        }
        dialog.setVisible(true);
    }

    private void section(JPanel body, String title, String value) {
        put(body, label(title, 13, true, INK), 7);
        put(body, paragraph(value, 13, MUTED), 19);
    }

    private void myApplications() {
        heading("ONE STEP AT A TIME", "My applications", "Keep track of the opportunities you've reached for.");
        if (applications.isEmpty()) { empty("No applications yet.", "Browse companies and send your first introduction."); return; }
        for (Map<String, String> item : applications) {
            JPanel card = card(); card.setLayout(new BorderLayout(0, 16));
            JPanel words = column();
            put(words, label(item.get("company_name"), 12, true, RED), 8);
            put(words, label(item.get("title"), 22, true, INK), 10);
            put(words, badge(item.get("status")), 14);
            put(words, label(item.get("location") + "  /  " + item.get("mode") + "  /  Applied " + item.get("created_at").substring(0, 10), 12, false, MUTED), 12);
            if (!item.get("message").isEmpty()) put(words, paragraph(item.get("message"), 13, MUTED), 12);
            String note = item.get("status").equals("Accepted") ? "You're accepted! Contact the company to arrange your next steps."
                : item.get("status").equals("Cancelled") ? "Cancelled automatically because you already have an accepted placement."
                : item.get("status").equals("Rejected") ? "This one wasn't a match. Your next opportunity is still out there." : "Your application is waiting for the company's review.";
            if (item.get("opening_status").equals("Closed")) note += " This opening is now closed.";
            put(words, paragraph(note, 12, MUTED), 0);
            card.add(words);
            JButton withdraw = button("Withdraw", RED);
            withdraw.addActionListener(e -> {
                if (JOptionPane.showConfirmDialog(this, "Withdraw this application? You can apply again while the opening is available.", "Withdraw application", JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) return;
                try { db.withdraw(id(item)); showPage("My applications"); } catch (Exception ex) { error(ex); }
            });
            if (!item.get("status").equals("Accepted")) card.add(row(withdraw), BorderLayout.SOUTH);
            put(content, card, 17);
        }
    }

    // A map stores field names and their inputs, keeping form code easy to follow.
    private void input(JPanel form, Map<String, JComponent> fields, String key, String caption, String value, int lines) {
        put(form, label(caption, 12, true, INK), 7);
        JComponent field;
        if (lines > 1) {
            JTextArea text = new JTextArea(value, lines, 30); text.setLineWrap(true); text.setWrapStyleWord(true); field = text;
        } else field = new JTextField(value);
        field.getAccessibleContext().setAccessibleName(caption);
        fieldStyle(field);
        field.setMaximumSize(new Dimension(Integer.MAX_VALUE, lines > 1 ? lines * 24 + 20 : 43));
        fields.put(key, field);
        put(form, field, 18);
    }
    private void select(JPanel form, Map<String, JComponent> fields, String key, String caption, String value, String[] choices) {
        put(form, label(caption, 12, true, INK), 7);
        JComboBox<String> field = new JComboBox<>(choices);
        if (value != null) field.setSelectedItem(value);
        field.getAccessibleContext().setAccessibleName(caption);
        fieldStyle(field); field.setMaximumSize(new Dimension(Integer.MAX_VALUE, 43));
        fields.put(key, field); put(form, field, 18);
    }
    private Map<String, String> values(Map<String, JComponent> fields) {
        Map<String, String> result = new LinkedHashMap<>();
        fields.forEach((key, component) -> {
            if (component instanceof JPasswordField secret) result.put(key, new String(secret.getPassword()));
            else if (component instanceof JTextField field) result.put(key, field.getText());
            if (component instanceof JTextArea area) result.put(key, area.getText());
            if (component instanceof JComboBox<?> combo) result.put(key, String.valueOf(combo.getSelectedItem()));
        });
        return result;
    }

    private void openingForm(Map<String, String> item) {
        if (item == null) heading("MAKE ROOM FOR POTENTIAL", "Post an opening", "Give a student a place to put their learning into practice.");
        Map<String, String> data = item == null ? new HashMap<>() : item;
        Map<String, JComponent> fields = new LinkedHashMap<>();
        JPanel form = card(); form.setLayout(new BoxLayout(form, BoxLayout.Y_AXIS));
        input(form, fields, "title", "Opening title *", data.getOrDefault("title", ""), 1);
        select(form, fields, "category", "Category", data.get("category"), Database.CATEGORIES);
        select(form, fields, "mode", "Work setup", data.get("mode"), new String[]{"On-site", "Hybrid", "Remote"});
        input(form, fields, "location", "Location *", data.getOrDefault("location", user.get("location")), 1);
        input(form, fields, "slots", "Available slots *", data.getOrDefault("slots", "1"), 1);
        input(form, fields, "required_hours", "Required training hours *", data.getOrDefault("required_hours", "486"), 1);
        input(form, fields, "deadline", "Deadline (YYYY-MM-DD, optional)", data.getOrDefault("deadline", ""), 1);
        input(form, fields, "allowance", "Allowance (optional)", data.getOrDefault("allowance", ""), 1);
        input(form, fields, "description", "About the role *", data.getOrDefault("description", ""), 4);
        input(form, fields, "requirements", "Requirements (one per line, optional)", data.getOrDefault("requirements", ""), 3);
        JButton save = button(item == null ? "Post opening  >" : "Save changes");
        JButton cancel = button("Cancel", MUTED);
        save.addActionListener(e -> { try { db.saveOpening(item == null ? 0 : id(item), values(fields)); showPage("My openings"); message(item == null ? "Your opening has been posted." : "Opening updated."); } catch (Exception ex) { error(ex); } });
        cancel.addActionListener(e -> showPage("My openings"));
        put(form, row(save, cancel), 0);
        put(content, form, 10);
    }

    private void myOpenings() {
        heading("KEEP OPPORTUNITIES UP TO DATE", "My openings", "Manage the places you make for student trainees.");
        JButton post = button("+ Post opening"); post.addActionListener(e -> showPage("Post opening")); put(content, post, 22);
        if (openings.isEmpty()) { empty("Your first opening starts here.", "Tell students about a role and what they can learn."); return; }
        for (Map<String, String> item : openings) {
            JPanel card = card(); card.setLayout(new BorderLayout(0, 18));
            JPanel words = column();
            put(words, label(item.get("category"), 12, true, RED), 8);
            put(words, label(item.get("title"), 22, true, INK), 10);
            put(words, badge(item.get("status")), 12);
            put(words, label(item.get("location") + "  /  " + item.get("mode") + "  /  " + item.get("slots") + " slots  /  " + item.get("applicant_count") + " applicants", 12, false, MUTED), 0);
            card.add(words);
            JButton edit = button("Edit", MUTED);
            edit.addActionListener(e -> { content.removeAll(); heading("KEEP THINGS UP TO DATE", "Edit opening", "A few details can make all the difference."); openingForm(item); refresh(); });
            JButton close = button(item.get("status").equals("Open") ? "Close opening" : "Reopen opening", RED);
            close.addActionListener(e -> { try { db.setOpeningStatus(id(item), item.get("status").equals("Open") ? "Closed" : "Open"); showPage("My openings"); } catch (Exception ex) { error(ex); } });
            JButton review = button("Review applicants", GREEN); review.addActionListener(e -> showPage("Applicants"));
            card.add(row(edit, close, review), BorderLayout.SOUTH);
            put(content, card, 17);
        }
    }

    private void applicants() {
        heading("MEET YOUR FUTURE TRAINEES", "Applicants", "Get to know the students who want to learn with you.");
        JTextField search = new JTextField(24); fieldStyle(search); search.getAccessibleContext().setAccessibleName("Search applicants");
        JComboBox<String> status = new JComboBox<>(new String[]{"All statuses", "Pending", "Accepted", "Rejected", "Cancelled"}); fieldStyle(status);
        put(content, row(label("Search", 12, true, MUTED), search, status), 22);
        JPanel results = column(); put(content, results, 0);
        Runnable filter = () -> {
            results.removeAll();
            int found = 0;
            for (Map<String, String> item : applications) {
                if (!(item.get("student_name") + " " + item.get("title")).toLowerCase(Locale.ROOT).contains(search.getText().toLowerCase(Locale.ROOT).trim())) continue;
                if (status.getSelectedIndex() > 0 && !item.get("status").equals(status.getSelectedItem())) continue;
                found++;
                JPanel card = card(); card.setLayout(new BorderLayout(15, 12));
                JPanel words = column();
                put(words, label(item.get("student_name"), 20, true, INK), 8);
                put(words, label(item.get("title"), 13, false, MUTED), 8);
                put(words, badge(item.get("status")), 0);
                card.add(words);
                card.add(photo(item.get("photo"), item.get("student_name"), 76), BorderLayout.WEST);
                JButton review = button("Review  >"); review.addActionListener(e -> review(item));
                card.add(review, BorderLayout.EAST); put(results, card, 15);
            }
            if (found == 0) put(results, label("No applicants to show. Try a different search or filter.", 13, false, MUTED), 10);
            results.revalidate(); results.repaint();
        };
        onTextChange(search, filter); status.addActionListener(e -> filter.run()); filter.run();
    }

    private void review(Map<String, String> item) {
        JPanel body = column();
        put(body, photo(item.get("photo"), item.get("student_name"), 145), 18);
        put(body, label("STUDENT APPLICATION", 10, true, RED), 10);
        put(body, label(item.get("student_name"), 27, true, INK), 7);
        put(body, label(item.get("title"), 13, false, MUTED), 22);
        for (String field : new String[]{"email", "phone", "school", "course", "target_hours"}) {
            section(body, field.equals("target_hours") ? "Required OJT hours" : field.substring(0, 1).toUpperCase() + field.substring(1), item.get(field).isEmpty() ? "Not added" : item.get(field));
        }
        section(body, "About the student", item.get("bio").isEmpty() ? "No introduction added." : item.get("bio"));
        section(body, "Application message", item.get("message").isEmpty() ? "No message added." : item.get("message"));
        if (item.get("status").equals("Accepted") || item.get("status").equals("Cancelled")) {
            put(body, badge(item.get("status")), 14);
            put(body, paragraph(item.get("status").equals("Accepted") ? "This is the student's final accepted placement." : "This application was cancelled because the student was accepted elsewhere.", 13, MUTED), 10);
            dialog("Review applicant", body).setVisible(true);
            return;
        }
        JComboBox<String> status = new JComboBox<>(new String[]{"Pending", "Accepted", "Rejected"});
        status.setSelectedItem(item.get("status")); fieldStyle(status);
        status.setMaximumSize(new Dimension(Integer.MAX_VALUE, 43));
        put(body, label("Application status", 13, true, INK), 8); put(body, status, 18);
        JDialog dialog = dialog("Review applicant", body);
        JButton save = button("Save decision");
        save.addActionListener(e -> { try { db.decide(id(item), String.valueOf(status.getSelectedItem())); dialog.dispose(); showPage("Applicants"); message("Application status saved."); } catch (Exception ex) { error(ex); } });
        put(body, save, 10); dialog.setVisible(true);
    }

    private void profile() {
        heading("LET'S GET TO KNOW YOU", "My profile", "Add your details and a photo so companies can get to know you.");
        JPanel form = card(); form.setLayout(new BoxLayout(form, BoxLayout.Y_AXIS));
        put(form, label("@" + user.get("username") + "  /  Student account", 13, true, RED), 23);
        JPanel preview = row(photo(user.get("photo"), user.get("name"), 140));
        put(form, preview, 12);
        JButton upload = button("Choose photo");
        JButton remove = button("Remove photo", MUTED);
        upload.addActionListener(e -> {
            JFileChooser chooser = new JFileChooser();
            chooser.setDialogTitle("Choose your student profile photo");
            chooser.setFileFilter(new FileNameExtensionFilter("Photo files (JPG, PNG)", "jpg", "jpeg", "png"));
            if (chooser.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) return;
            try {
                db.savePhoto(chooser.getSelectedFile().toPath());
                user = db.getUser(); preview.removeAll(); preview.add(photo(user.get("photo"), user.get("name"), 140));
                preview.revalidate(); preview.repaint();
                message("Your photo has been saved. Companies can see it with your applications.");
            } catch (Exception ex) { error(ex); }
        });
        remove.addActionListener(e -> {
            try {
                db.clearPhoto(); user = db.getUser(); preview.removeAll(); preview.add(photo("", user.get("name"), 140));
                preview.revalidate(); preview.repaint();
            } catch (Exception ex) { error(ex); }
        });
        put(form, row(upload, remove), 10);
        put(form, paragraph("Choose a JPG or PNG photo up to 5 MB. A square copy is saved in the database and shown to companies you apply to.", 11, MUTED), 22);
        Map<String, JComponent> fields = new LinkedHashMap<>();
        input(form, fields, "name", "Full name *", user.get("name"), 1);
        input(form, fields, "email", "Email address *", user.get("email"), 1);
        input(form, fields, "phone", "Phone number (optional)", user.get("phone"), 1);
        input(form, fields, "location", "Location (optional)", user.get("location"), 1);
        {
            input(form, fields, "school", "School / University (optional)", user.get("school"), 1);
            input(form, fields, "course", "Course / Program (optional)", user.get("course"), 1);
            input(form, fields, "target_hours", "Required OJT hours (0-5000)", user.get("target_hours"), 1);
        }
        input(form, fields, "bio", "About me (optional)", user.get("bio"), 4);
        JButton save = button("Save profile");
        save.addActionListener(e -> { try { db.saveProfile(values(fields)); showPage("My profile"); message("Your profile has been saved."); } catch (Exception ex) { error(ex); } });
        put(form, save, 0); put(content, form, 10);
    }

    public static void main(String[] args) {
        try {
            // A runnable JAR uses its own folder. In NetBeans use the project's
            // working folder, so data stays on this computer between launches.
            Path location = Path.of(OJTHelper.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            Path directory = java.nio.file.Files.isRegularFile(location) ? location.getParent() : Path.of("");
            String filename = System.getProperty("ojt.db", directory.resolve("data/ojt-helper-offline.db").toString());
            Database database = new Database(filename);
            SwingUtilities.invokeLater(() -> {
                UIManager.put("OptionPane.messageFont", font(14, false));
                UIManager.put("OptionPane.buttonFont", font(13, true));
                new OJTHelper(database).setVisible(true);
            });
        } catch (Exception e) {
            e.printStackTrace();
            SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(null,
                "OJT Helper could not start.\n" + e.getMessage()
                + "\nUse Java 17+ and run from a writable folder.",
                "Startup problem", JOptionPane.ERROR_MESSAGE));
        }
    }
}

