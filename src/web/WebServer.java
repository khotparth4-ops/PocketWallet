package web;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import config.Limits;
import exception.AccountLockedException;
import exception.WalletException;
import model.Category;
import model.MoneyRequest;
import model.Notification;
import model.Parent;
import model.PayMethod;
import model.RequestStatus;
import model.SavingsGoal;
import model.Student;
import model.Transaction;
import model.TransactionStatus;
import model.TransactionType;
import model.User;
import service.AuthService;
import service.AutoSaver;
import service.DataStore;
import service.DemoDataLoader;
import service.FamilyService;
import service.MonthlyReport;
import service.NoteService;
import service.NotificationService;
import service.PersistenceService;
import service.ReceiptService;
import service.ReportService;
import service.RequestService;
import service.TransactionService;
import util.MoneyUtil;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;

/**
 * Zero-dependency Core Java HTTP server exposing PocketWallet3's real services
 * over JSON APIs (/api/*) and serving the chosen static web frontend.
 */
public class WebServer {

    private final PersistenceService files;
    private final AutoSaver autoSaver;
    private final Path webRoot;
    private final Path fontsRoot;

    private DataStore store;
    private NotificationService notifier;
    private AuthService auth;
    private TransactionService transactions;
    private RequestService requests;
    private ReportService reports;
    private ReceiptService receipts;
    private NoteService notes;
    private FamilyService family;

    private final Map<String, String> sessions = new ConcurrentHashMap<>();
    private final SecureRandom secureRandom = new SecureRandom();
    private String currentUserId;
    private String pendingSetCookie;

    public WebServer(Path webRoot, Path fontsRoot, PersistenceService files) throws Exception {
        this.webRoot = webRoot.toAbsolutePath().normalize();
        this.fontsRoot = fontsRoot.toAbsolutePath().normalize();
        this.files = files;
        this.autoSaver = new AutoSaver(files, err -> System.err.println("[AutoSaver] Save failed: " + err.getMessage()));
        DataStore loaded = files.load();
        if (loaded == null) {
            loaded = DemoDataLoader.createDemoData();
        }
        wireServices(loaded);
        persistAsync();
    }

    private synchronized void wireServices(DataStore s) {
        this.store = s;
        this.notifier = new NotificationService(store);
        this.auth = new AuthService(store, notifier);
        this.transactions = new TransactionService(store, notifier);
        this.requests = new RequestService(store, notifier, transactions);
        this.reports = new ReportService(store);
        this.receipts = new ReceiptService(store, reports);
        this.notes = new NoteService(store, reports);
        this.family = new FamilyService(store, notifier, transactions);
    }

    private synchronized void persistAsync() {
        try {
            autoSaver.requestSave(PersistenceService.snapshot(store));
        } catch (Exception e) {
            System.err.println("[WebServer] Snapshot failed: " + e.getMessage());
        }
    }

    public static void main(String[] args) throws Exception {
        int port = 8080;
        Path webRoot = Paths.get("web");
        for (int i = 0; i < args.length; i++) {
            if ("--port".equals(args[i]) && i + 1 < args.length) {
                port = Integer.parseInt(args[++i]);
            } else if ("--root".equals(args[i]) && i + 1 < args.length) {
                webRoot = Paths.get(args[++i]);
            }
        }
        PersistenceService files = new PersistenceService(PersistenceService.DEFAULT_SAVE_FILE);
        if (!files.lockForThisProgram()) {
            System.err.println("Pocket Wallet is already running in another window. Close it first.");
            return;
        }
        Path fontsRoot = Paths.get("src", "ui", "fonts");
        if (!Files.isDirectory(fontsRoot)) {
            fontsRoot = Paths.get("out", "ui", "fonts");
        }
        WebServer app = new WebServer(webRoot, fontsRoot, files);
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", port), 0);
        server.createContext("/api/", app::handleApi);
        server.createContext("/fonts/", app::handleFonts);
        server.createContext("/", app::handleStatic);
        server.setExecutor(Executors.newFixedThreadPool(8));
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            server.stop(0);
            app.shutdown();
        }));
        server.start();
        System.out.println("Pocket Wallet Web Frontend running at http://127.0.0.1:" + port + "/");
        System.out.println("Serving static files from: " + app.webRoot);
    }

    public synchronized void shutdown() {
        try {
            autoSaver.requestSave(PersistenceService.snapshot(store));
        } catch (Exception ignored) {}
        autoSaver.shutdown(2000);
        files.unlock();
    }

    // ---------- Static & Font Handlers ----------

    private static final int MAX_BODY_BYTES = 65536;

    private static void addSecurityHeaders(HttpExchange ex) {
        ex.getResponseHeaders().set("X-Content-Type-Options", "nosniff");
        ex.getResponseHeaders().set("X-Frame-Options", "DENY");
        ex.getResponseHeaders().set("Referrer-Policy", "no-referrer");
        ex.getResponseHeaders().set("Content-Security-Policy",
                "default-src 'self'; img-src 'self' data:; style-src 'self' 'unsafe-inline'; script-src 'self'; font-src 'self'; frame-ancestors 'none'");
    }

    private static String readBoundedBody(HttpExchange ex) throws IOException {
        java.io.InputStream in = ex.getRequestBody();
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int total = 0, n;
        while ((n = in.read(buf)) != -1) {
            total += n;
            if (total > MAX_BODY_BYTES) {
                throw new IllegalArgumentException("Request body too large.");
            }
            out.write(buf, 0, n);
        }
        return out.toString(StandardCharsets.UTF_8);
    }

    private void handleFonts(HttpExchange ex) throws IOException {
        addSecurityHeaders(ex);
        String rel = ex.getRequestURI().getPath().substring("/fonts/".length());
        if (rel.contains("..") || rel.contains("/") || rel.contains("\\")) {
            sendText(ex, 403, "text/plain", "Forbidden");
            return;
        }
        Path p = fontsRoot.resolve(rel).normalize();
        if (!p.startsWith(fontsRoot) || !Files.isRegularFile(p)) {
            sendText(ex, 404, "text/plain", "Not found");
            return;
        }
        byte[] bytes = Files.readAllBytes(p);
        ex.getResponseHeaders().set("Content-Type", "font/ttf");
        ex.getResponseHeaders().set("Cache-Control", "public, max-age=31536000, immutable");
        ex.sendResponseHeaders(200, bytes.length);
        try (OutputStream os = ex.getResponseBody()) { os.write(bytes); }
    }

    private void handleStatic(HttpExchange ex) throws IOException {
        addSecurityHeaders(ex);
        String path = ex.getRequestURI().getPath();
        if (path == null || path.equals("/") || path.isEmpty()) path = "/index.html";
        if (path.endsWith("/")) path = path + "index.html";
        String rel = path.startsWith("/") ? path.substring(1) : path;
        Path target = webRoot.resolve(rel).normalize();
        if (!target.startsWith(webRoot)) {
            sendText(ex, 403, "text/plain", "Forbidden");
            return;
        }
        if (Files.isDirectory(target)) target = target.resolve("index.html");
        if (!Files.isRegularFile(target)) {
            sendText(ex, 404, "text/plain", "Not found: " + rel);
            return;
        }
        byte[] bytes = Files.readAllBytes(target);
        ex.getResponseHeaders().set("Content-Type", contentType(target.getFileName().toString()));
        ex.getResponseHeaders().set("Cache-Control", "no-cache");
        ex.sendResponseHeaders(200, bytes.length);
        try (OutputStream os = ex.getResponseBody()) { os.write(bytes); }
    }

    private static String contentType(String name) {
        String n = name.toLowerCase();
        if (n.endsWith(".html")) return "text/html; charset=utf-8";
        if (n.endsWith(".css")) return "text/css; charset=utf-8";
        if (n.endsWith(".js")) return "application/javascript; charset=utf-8";
        if (n.endsWith(".json")) return "application/json; charset=utf-8";
        if (n.endsWith(".svg")) return "image/svg+xml";
        if (n.endsWith(".png")) return "image/png";
        if (n.endsWith(".ttf")) return "font/ttf";
        return "application/octet-stream";
    }

    // ---------- REST JSON API Handler ----------

    private static final String COOKIE_NAME = "pw_sid";

    private String sha256Hex(String raw) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] dig = md.digest(raw.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(dig.length * 2);
            for (byte b : dig) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private String issueSession(String userId) {
        byte[] bytes = new byte[32];
        secureRandom.nextBytes(bytes);
        StringBuilder sb = new StringBuilder(64);
        for (byte b : bytes) sb.append(String.format("%02x", b));
        String token = sb.toString();
        sessions.put(sha256Hex(token), userId);
        return token;
    }

    private void revokeUserSessions(String userId) {
        sessions.entrySet().removeIf(e -> userId.equals(e.getValue()));
    }

    private static String extractSessionCookie(HttpExchange ex) {
        List<String> headers = ex.getRequestHeaders().get("Cookie");
        if (headers == null) return null;
        for (String h : headers) {
            for (String part : h.split(";")) {
                int eq = part.indexOf('=');
                if (eq > 0 && COOKIE_NAME.equals(part.substring(0, eq).trim())) {
                    return part.substring(eq + 1).trim();
                }
            }
        }
        return null;
    }

    private static String makeSessionCookie(String value, int maxAgeSec) {
        return COOKIE_NAME + "=" + value + "; Path=/; HttpOnly; SameSite=Lax; Max-Age=" + maxAgeSec;
    }

    private void handleApi(HttpExchange ex) throws IOException {
        String method = ex.getRequestMethod();
        String path = ex.getRequestURI().getPath();
        Map<String, String> query = parseQuery(ex.getRequestURI().getRawQuery());
        if ("POST".equalsIgnoreCase(method)) {
            String ct = ex.getRequestHeaders().getFirst("Content-Type");
            if (ct == null || !ct.toLowerCase().contains("application/json")) {
                sendJson(ex, 403, mapOf("error", "POST requests must use Content-Type: application/json."));
                return;
            }
            String origin = ex.getRequestHeaders().getFirst("Origin");
            String host = ex.getRequestHeaders().getFirst("Host");
            if (origin != null && host != null) {
                try {
                    java.net.URI u = java.net.URI.create(origin);
                    String originHost = u.getHost() + (u.getPort() > 0 ? ":" + u.getPort() : "");
                    if (!originHost.equalsIgnoreCase(host)) {
                        sendJson(ex, 403, mapOf("error", "Cross-origin requests are not allowed."));
                        return;
                    }
                } catch (Exception ignored) {
                    sendJson(ex, 403, mapOf("error", "Invalid Origin header."));
                    return;
                }
            }
        }
        String rawCookie = extractSessionCookie(ex);
        String tokenHash = (rawCookie != null && !rawCookie.isEmpty()) ? sha256Hex(rawCookie) : null;
        try {
            Map<String, Object> body = "POST".equalsIgnoreCase(method)
                    ? parseJsonObject(readBoundedBody(ex))
                    : Collections.emptyMap();
            Object resp;
            String setCookie;
            synchronized (this) {
                this.pendingSetCookie = null;
                this.currentUserId = tokenHash != null ? sessions.get(tokenHash) : null;
                if (this.currentUserId != null) {
                    User cur = store.getUser(this.currentUserId);
                    if (cur == null || cur.isLocked()) {
                        if (tokenHash != null) sessions.remove(tokenHash);
                        this.currentUserId = null;
                    }
                }
                try {
                    resp = dispatch(method, path, query, body, tokenHash);
                    setCookie = this.pendingSetCookie;
                } finally {
                    this.currentUserId = null;
                    this.pendingSetCookie = null;
                }
            }
            if (setCookie != null) {
                ex.getResponseHeaders().add("Set-Cookie", setCookie);
            }
            sendJson(ex, 200, resp);
        } catch (AccountLockedException e) {
            persistAsync();
            synchronized (this) {
                String uid = tokenHash != null ? sessions.get(tokenHash) : null;
                if (uid != null) {
                    User u = store.getUser(uid);
                    if (u != null && u.isLocked()) {
                        TransactionService.simulateCreditFailure = false;
                        revokeUserSessions(uid);
                    }
                }
            }
            Map<String, Object> err = new LinkedHashMap<>();
            err.put("error", e.getMessage());
            err.put("locked", true);
            sendJson(ex, 400, err);
        } catch (WalletException | IllegalArgumentException e) {
            persistAsync();
            Map<String, Object> err = new LinkedHashMap<>();
            err.put("error", e.getMessage());
            sendJson(ex, 400, err);
        } catch (Exception e) {
            System.err.println("[WebServer] Internal error on " + path + ": " + e.getMessage());
            Map<String, Object> err = new LinkedHashMap<>();
            err.put("error", "Internal server error.");
            sendJson(ex, 500, err);
        }
    }

    private synchronized Object dispatch(String method, String path, Map<String, String> q, Map<String, Object> b, String tokenHash) throws Exception {
        switch (path) {
            case "/api/health": {
                return mapOf("ok", true, "status", "UP", "mode", "server");
            }
            case "/api/init": {
                Map<String, Object> res = new LinkedHashMap<>();
                res.put("mode", "server");
                res.put("hasDemo", store.findByMobile(DemoDataLoader.PARENT_MOBILE) != null);
                Map<String, Object> st = currentUserId != null ? buildState() : null;
                res.put("user", st != null ? st.get("user") : null);
                res.put("state", st);
                return res;
            }
            case "/api/state": {
                requireUser(null);
                return buildState();
            }
            case "/api/auth/login": {
                User u = auth.login(str(b, "mobile"), str(b, "pin"));
                currentUserId = u.getUserId();
                pendingSetCookie = makeSessionCookie(issueSession(currentUserId), 30 * 24 * 3600);
                persistAsync();
                Map<String, Object> st = buildState();
                return mapOf("user", st.get("user"), "state", st);
            }
            case "/api/auth/register": {
                Parent p = auth.registerParent(str(b, "name"), str(b, "mobile"), str(b, "pin"));
                currentUserId = p.getUserId();
                pendingSetCookie = makeSessionCookie(issueSession(currentUserId), 30 * 24 * 3600);
                persistAsync();
                Map<String, Object> st = buildState();
                return mapOf("user", st.get("user"), "state", st);
            }
            case "/api/auth/logout": {
                TransactionService.simulateCreditFailure = false;
                if (tokenHash != null) sessions.remove(tokenHash);
                currentUserId = null;
                pendingSetCookie = makeSessionCookie("", 0);
                persistAsync();
                return mapOf("ok", true);
            }
            case "/api/demo/reset": {
                TransactionService.simulateCreditFailure = false;
                sessions.clear();
                currentUserId = null;
                pendingSetCookie = makeSessionCookie("", 0);
                wireServices(DemoDataLoader.createDemoData());
                persistAsync();
                return mapOf("ok", true);
            }
            case "/api/auth/change-pin": {
                User u = requireUser(null);
                auth.changePin(u, str(b, "oldPin"), str(b, "newPin"));
                revokeUserSessions(u.getUserId());
                pendingSetCookie = makeSessionCookie(issueSession(u.getUserId()), 30 * 24 * 3600);
                persistAsync();
                return mapOf("state", buildState());
            }
            case "/api/parent/add-money": {
                Parent p = (Parent) requireUser("PARENT");
                auth.verifyTransactionPin(p, str(b, "pin"));
                long paise = MoneyUtil.toPaise(str(b, "amount"));
                Transaction t = transactions.addMoney(p, paise);
                persistAsync();
                return mapOf("txn", txnDto(t, p), "state", buildState());
            }
            case "/api/parent/add-child": {
                Parent p = (Parent) requireUser("PARENT");
                Student c = auth.addChild(p, str(b, "name"), str(b, "mobile"), str(b, "pin"));
                persistAsync();
                return mapOf("child", userDto(c), "state", buildState());
            }
            case "/api/parent/rename-child": {
                Parent p = (Parent) requireUser("PARENT");
                family.renameChild(p, str(b, "childId"), str(b, "newName"), str(b, "pin"));
                persistAsync();
                return mapOf("state", buildState());
            }
            case "/api/parent/remove-child": {
                Parent p = (Parent) requireUser("PARENT");
                long returned = family.removeChild(p, str(b, "childId"), str(b, "pin"));
                persistAsync();
                return mapOf("returnedPaise", returned, "state", buildState());
            }
            case "/api/parent/unlock-child": {
                Parent p = (Parent) requireUser("PARENT");
                auth.unlockChild(p, str(b, "childId"));
                persistAsync();
                return mapOf("state", buildState());
            }
            case "/api/parent/transfer": {
                Parent p = (Parent) requireUser("PARENT");
                auth.verifyTransactionPin(p, str(b, "pin"));
                long paise = MoneyUtil.toPaise(str(b, "amount"));
                Transaction t = transactions.transferToChild(p, str(b, "childId"), paise, str(b, "note"));
                persistAsync();
                return mapOf("txn", txnDto(t, p), "state", buildState());
            }
            case "/api/parent/limits": {
                Parent p = (Parent) requireUser("PARENT");
                String childId = str(b, "childId");
                Object capsObj = b.get("caps");
                if (capsObj instanceof Map) {
                    @SuppressWarnings("unchecked")
                    Map<String, Object> capsMap = (Map<String, Object>) capsObj;
                    for (Category cat : Category.values()) {
                        if (!capsMap.containsKey(cat.name())) continue;
                        Object val = capsMap.get(cat.name());
                        if (val == null || String.valueOf(val).trim().isEmpty()) {
                            auth.clearCategoryCap(p, childId, cat);
                        } else {
                            auth.setCategoryCap(p, childId, cat, MoneyUtil.toPaise(String.valueOf(val)));
                        }
                    }
                }
                if (b.containsKey("lowBalance")) {
                    String lb = str(b, "lowBalance").trim();
                    auth.setLowBalanceThreshold(p, childId, lb.isEmpty() ? 0L : MoneyUtil.toPaise(lb));
                }
                if (b.containsKey("monthlyAllowance")) {
                    String al = str(b, "monthlyAllowance").trim();
                    auth.setMonthlyAllowance(p, childId, al.isEmpty() ? 0L : MoneyUtil.toPaise(al));
                }
                persistAsync();
                return mapOf("state", buildState());
            }
            case "/api/parent/allowances/pay": {
                Parent p = (Parent) requireUser("PARENT");
                auth.verifyTransactionPin(p, str(b, "pin"));
                int count = transactions.payMonthlyAllowances(p);
                persistAsync();
                return mapOf("paidCount", count, "state", buildState());
            }
            case "/api/parent/rollback-demo": {
                requireUser("PARENT");
                TransactionService.simulateCreditFailure = Boolean.TRUE.equals(b.get("enabled"));
                return mapOf("rollbackDemo", TransactionService.simulateCreditFailure, "state", buildState());
            }
            case "/api/requests/create": {
                Student s = (Student) requireUser("STUDENT");
                long paise = MoneyUtil.toPaise(str(b, "amount"));
                Category cat = Category.valueOf(str(b, "category").trim().toUpperCase());
                MoneyRequest r = requests.createRequest(s, paise, cat, str(b, "reason"));
                persistAsync();
                return mapOf("request", requestDto(r), "state", buildState());
            }
            case "/api/requests/approve": {
                Parent p = (Parent) requireUser("PARENT");
                auth.verifyTransactionPin(p, str(b, "pin"));
                String reqId = str(b, "requestId");
                Transaction t = requests.approve(p, reqId, str(b, "remark"));
                boolean capRaised = false;
                if (Boolean.TRUE.equals(b.get("raiseCap"))) {
                    try {
                        requests.raiseCapForApprovedRequest(p, reqId);
                        capRaised = true;
                    } catch (WalletException ignored) {}
                }
                persistAsync();
                return mapOf("txn", txnDto(t, p), "capRaised", capRaised, "state", buildState());
            }
            case "/api/requests/reject": {
                Parent p = (Parent) requireUser("PARENT");
                requests.reject(p, str(b, "requestId"), str(b, "remark"));
                persistAsync();
                return mapOf("state", buildState());
            }
            case "/api/student/lookup": {
                User u = requireUser(null);
                String mob = q.getOrDefault("mobile", "").trim();
                User target = store.findByMobile(mob);
                if (target == null) return mapOf("found", false, "isSelf", false, "name", null);
                return mapOf("found", true, "isSelf", target.getUserId().equals(u.getUserId()), "name", target.getName());
            }
            case "/api/student/pay": {
                Student s = (Student) requireUser("STUDENT");
                Category cat = Category.valueOf(str(b, "category").trim().toUpperCase());
                PayMethod pm = PayMethod.valueOf(str(b, "method").trim().toUpperCase());
                long paise = MoneyUtil.toPaise(str(b, "amountRupeesStr").isEmpty() ? str(b, "amount") : str(b, "amountRupeesStr"));
                auth.verifyTransactionPin(s, str(b, "pin"));
                Transaction t = transactions.payTo(s, cat, pm, str(b, "payee"), str(b, "ifsc"), paise);
                String customCat = str(b, "customCategory").trim();
                if (!customCat.isEmpty()) store.setCustomCategoryForTxn(t.getTxnId(), customCat);
                persistAsync();
                return mapOf("txn", txnDto(t, s), "state", buildState());
            }
            case "/api/student/custom-categories": {
                User u = requireUser(null);
                String name = store.addCustomCategory(u, str(b, "name"));
                persistAsync();
                return mapOf("name", name, "state", buildState());
            }
            case "/api/student/jars/create": {
                Student s = (Student) requireUser("STUDENT");
                long targetPaise = MoneyUtil.toPaise(str(b, "target"));
                SavingsGoal jar = store.createSavingsGoal(s, str(b, "title"), targetPaise, str(b, "colorKey").isEmpty() ? "travel" : str(b, "colorKey"));
                persistAsync();
                return mapOf("jar", jarDto(jar), "state", buildState());
            }
            case "/api/student/jars/adjust": {
                Student s = (Student) requireUser("STUDENT");
                String raw = str(b, "delta").trim();
                boolean neg = raw.startsWith("-");
                long mag = MoneyUtil.toPaise(neg ? raw.substring(1) : raw);
                long actual = store.adjustSavingsGoal(s, str(b, "goalId"), neg ? -mag : mag);
                persistAsync();
                return mapOf("actualDeltaPaise", actual, "state", buildState());
            }
            case "/api/student/jars/remove": {
                Student s = (Student) requireUser("STUDENT");
                store.removeSavingsGoal(s, str(b, "goalId"));
                persistAsync();
                return mapOf("state", buildState());
            }
            case "/api/reports/monthly": {
                User u = requireUser(null);
                String ymStr = q.getOrDefault("month", "").trim();
                YearMonth ym = ymStr.isEmpty() ? YearMonth.now() : YearMonth.parse(ymStr);
                Student student;
                if (u instanceof Student) {
                    student = (Student) u;
                } else {
                    student = store.getChildOf((Parent) u, q.getOrDefault("studentId", ""));
                }
                return reportDto(student, reports.getMonthlyReport(student, ym), ym);
            }
            case "/api/history": {
                User u = requireUser(null);
                User target = u;
                String accountId = q.getOrDefault("accountId", "").trim();
                if (u instanceof Parent && !accountId.isEmpty() && !accountId.equals(u.getUserId())) {
                    target = store.getChildOf((Parent) u, accountId);
                }
                TransactionType tt = q.getOrDefault("type", "").isEmpty() ? null : TransactionType.valueOf(q.get("type"));
                Category cat = q.getOrDefault("category", "").isEmpty() ? null : Category.valueOf(q.get("category"));
                TransactionStatus st = q.getOrDefault("status", "").isEmpty() ? null : TransactionStatus.valueOf(q.get("status"));
                LocalDate from = q.getOrDefault("fromDate", "").isEmpty() ? null : LocalDate.parse(q.get("fromDate"));
                LocalDate to = q.getOrDefault("toDate", "").isEmpty() ? null : LocalDate.parse(q.get("toDate"));
                String search = q.getOrDefault("query", "");
                List<Transaction> txns = reports.getHistory(target, tt, cat, st, from, to, search);
                List<Map<String, Object>> out = new ArrayList<>();
                for (Transaction t : txns) out.add(txnDto(t, u));
                return mapOf("transactions", out);
            }
            case "/api/receipts/find": {
                User u = requireUser(null);
                Transaction t = receipts.findByCode(u, q.getOrDefault("code", ""));
                return mapOf("txn", txnDto(t, u), "receiptText", receipts.receiptText(t, u), "myNote", notes.getNote(u, t.getTxnId()));
            }
            case "/api/receipts/get": {
                User u = requireUser(null);
                Transaction t = store.findTransaction(q.getOrDefault("txnId", ""));
                if (t == null || !reports.isVisibleTo(u, t)) throw new IllegalArgumentException("Receipt not found.");
                return mapOf("txn", txnDto(t, u), "receiptText", receipts.receiptText(t, u), "myNote", notes.getNote(u, t.getTxnId()));
            }
            case "/api/notes/set": {
                User u = requireUser(null);
                String txnId = str(b, "txnId");
                notes.setNote(u, txnId, str(b, "note"));
                persistAsync();
                Transaction t = store.findTransaction(txnId);
                return mapOf("myNote", notes.getNote(u, txnId), "receiptText", receipts.receiptText(t, u), "state", buildState());
            }
            case "/api/notifications/mark-read": {
                User u = requireUser(null);
                u.markAllRead();
                persistAsync();
                return mapOf("state", buildState());
            }
            default:
                throw new IllegalArgumentException("Unknown API route: " + path);
        }
    }

    // ---------- DTO Builders ----------

    private User requireUser(String role) {
        User u = currentUserId != null ? store.getUser(currentUserId) : null;
        if (u == null) throw new IllegalArgumentException("Please sign in first.");
        if (role != null && !role.equals(u.getRole())) throw new IllegalArgumentException("Unauthorized action.");
        return u;
    }

    private Map<String, Object> buildState() {
        User u = store.getUser(currentUserId);
        if (u == null) return null;
        YearMonth ym = YearMonth.now();
        Map<String, Object> st = new LinkedHashMap<>();
        st.put("mode", "server");
        st.put("user", userDto(u));
        st.put("limits", limitsDto());
        st.put("rollbackDemo", TransactionService.simulateCreditFailure);

        List<Map<String, Object>> notifs = new ArrayList<>();
        List<Notification> inbox = new ArrayList<>(u.getInbox());
        Collections.reverse(inbox);
        int unread = 0;
        for (Notification n : inbox) {
            if (!n.isRead()) unread++;
            Map<String, Object> nm = new LinkedHashMap<>();
            nm.put("id", n.getId());
            nm.put("type", n.getType().name());
            nm.put("message", n.getMessage());
            nm.put("timestamp", n.getTimestamp().toString());
            nm.put("read", n.isRead());
            notifs.add(nm);
        }
        st.put("notifications", notifs);
        st.put("unreadCount", unread);
        st.put("customCategories", store.getCustomCategories(u));

        if (u instanceof Parent) {
            Parent p = (Parent) u;
            List<Student> kids = store.getChildren(p);
            List<Map<String, Object>> kidDtos = new ArrayList<>();
            Map<String, Object> curReports = new LinkedHashMap<>();
            int dueCount = 0;
            long dueTotal = 0;
            for (Student c : kids) {
                kidDtos.add(userDto(c));
                curReports.put(c.getUserId(), reportDto(c, reports.getMonthlyReport(c, ym), ym));
                if (c.isAllowanceDueFor(ym)) {
                    dueCount++;
                    dueTotal += c.getMonthlyAllowancePaise();
                }
            }
            st.put("children", kidDtos);
            st.put("dueAllowanceCount", dueCount);
            st.put("dueAllowanceTotalPaise", dueTotal);
            List<Map<String, Object>> pending = new ArrayList<>();
            for (MoneyRequest r : requests.getPendingRequests(p)) pending.add(requestDto(r));
            List<Map<String, Object>> resolved = new ArrayList<>();
            for (MoneyRequest r : requests.getResolvedRequests(p)) resolved.add(requestDto(r));
            st.put("pendingRequests", pending);
            st.put("resolvedRequests", resolved);
            st.put("myRequests", Collections.emptyList());
            List<Map<String, Object>> recent = new ArrayList<>();
            for (Transaction t : reports.getFamilyActivity(p, Limits.RECENT_ACTIVITY_SIZE)) recent.add(txnDto(t, p));
            st.put("recentActivity", recent);
            st.put("savingsJars", Collections.emptyList());
            st.put("totalSavedInJars", 0L);
            st.put("currentMonthReports", curReports);
        } else {
            Student s = (Student) u;
            User par = store.getUser(s.getParentId());
            st.put("parentName", par != null ? par.getName() : "Parent");
            st.put("children", Collections.emptyList());
            st.put("pendingRequests", Collections.emptyList());
            st.put("resolvedRequests", Collections.emptyList());
            List<Map<String, Object>> myReqs = new ArrayList<>();
            for (MoneyRequest r : requests.getRequestsOf(s)) myReqs.add(requestDto(r));
            st.put("myRequests", myReqs);
            List<Transaction> hist = reports.getHistory(s, null, null, null, null, null, null);
            List<Map<String, Object>> recent = new ArrayList<>();
            for (int i = 0; i < Math.min(Limits.RECENT_ACTIVITY_SIZE, hist.size()); i++) recent.add(txnDto(hist.get(i), s));
            st.put("recentActivity", recent);
            List<Map<String, Object>> jars = new ArrayList<>();
            for (SavingsGoal g : store.getSavingsGoals(s)) jars.add(jarDto(g));
            st.put("savingsJars", jars);
            st.put("totalSavedInJars", store.getTotalSavedInJars(s));
            Map<String, Object> curReports = new LinkedHashMap<>();
            curReports.put(s.getUserId(), reportDto(s, reports.getMonthlyReport(s, ym), ym));
            st.put("currentMonthReports", curReports);
        }
        return st;
    }

    private Map<String, Object> limitsDto() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("MIN_AMOUNT", Limits.MIN_AMOUNT);
        m.put("MAX_ADD_MONEY_PER_TXN", Limits.MAX_ADD_MONEY_PER_TXN);
        m.put("MAX_WALLET_BALANCE", Limits.MAX_WALLET_BALANCE);
        m.put("MAX_TRANSFER_TO_CHILD_PER_TXN", Limits.MAX_TRANSFER_TO_CHILD_PER_TXN);
        m.put("MAX_SPEND_PER_TXN", Limits.MAX_SPEND_PER_TXN);
        m.put("MAX_PIN_ATTEMPTS", Limits.MAX_PIN_ATTEMPTS);
        m.put("MAX_CHILDREN_PER_PARENT", Limits.MAX_CHILDREN_PER_PARENT);
        m.put("MAX_JARS_PER_STUDENT", 4);
        return m;
    }

    private Map<String, Object> userDto(User u) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("userId", u.getUserId());
        m.put("role", u.getRole());
        m.put("name", u.getName());
        m.put("mobile", u.getMobile());
        m.put("walletId", u.getWallet().getWalletId());
        m.put("balancePaise", u.getWallet().getBalancePaise());
        m.put("locked", u.isLocked());
        m.put("failedAttempts", u.getFailedAttempts());
        if (u instanceof Student) {
            Student s = (Student) u;
            YearMonth ym = YearMonth.now();
            Map<String, Object> caps = new LinkedHashMap<>();
            Map<String, Object> effCaps = new LinkedHashMap<>();
            Map<String, Object> capInc = new LinkedHashMap<>();
            List<String> unset = new ArrayList<>();
            for (Category c : Category.values()) {
                caps.put(c.name(), s.getCap(c));
                effCaps.put(c.name(), s.getEffectiveCap(c, ym));
                capInc.put(c.name(), s.getCapIncrease(c, ym));
                if (s.getCap(c) == null) unset.add(c.name());
            }
            long saved = store.getTotalSavedInJars(s);
            m.put("parentId", s.getParentId());
            m.put("caps", caps);
            m.put("effectiveCaps", effCaps);
            m.put("capIncreases", capInc);
            m.put("unsetCaps", unset);
            m.put("lowBalanceThreshold", s.getLowBalanceThreshold());
            m.put("monthlyAllowancePaise", s.getMonthlyAllowancePaise());
            m.put("lastAllowancePaidMonth", s.getLastAllowancePaidMonth() != null ? s.getLastAllowancePaidMonth().toString() : null);
            m.put("allowanceDue", s.isAllowanceDueFor(ym));
            m.put("totalSavedInJars", saved);
            m.put("freeBalancePaise", Math.max(0L, s.getWallet().getBalancePaise() - saved));
        } else if (u instanceof Parent) {
            m.put("childIds", ((Parent) u).getChildIds());
        }
        return m;
    }

    private Map<String, Object> jarDto(SavingsGoal g) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("goalId", g.getGoalId());
        m.put("title", g.getTitle());
        m.put("targetPaise", g.getTargetPaise());
        m.put("savedPaise", g.getSavedPaise());
        m.put("colorKey", g.getColorKey());
        m.put("percentComplete", g.getPercentComplete());
        m.put("complete", g.isComplete());
        return m;
    }

    private Map<String, Object> requestDto(MoneyRequest r) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("requestId", r.getRequestId());
        m.put("studentId", r.getStudentId());
        m.put("studentName", store.displayName(r.getStudentId()));
        m.put("parentId", r.getParentId());
        m.put("amountPaise", r.getAmountPaise());
        m.put("category", r.getCategory().name());
        m.put("reason", r.getReason());
        m.put("createdAt", r.getCreatedAt().toString());
        m.put("status", r.getStatus().name());
        m.put("resolvedAt", r.getResolvedAt() != null ? r.getResolvedAt().toString() : null);
        m.put("parentRemark", r.getParentRemark());
        m.put("capRaised", r.isCapRaised());
        Transaction payout = null;
        if (r.getStatus() == RequestStatus.APPROVED) {
            for (Transaction t : store.getLedger()) {
                if (t.getType() == TransactionType.REQUEST_PAYOUT && t.getStatus() == TransactionStatus.SUCCESS
                        && t.getNote() != null && t.getNote().contains(r.getRequestId())) {
                    payout = t;
                    break;
                }
            }
        }
        m.put("payoutTxnId", payout != null ? payout.getTxnId() : null);
        m.put("payoutReceiptCode", payout != null ? ReceiptService.receiptCode(payout) : null);
        return m;
    }

    private Map<String, Object> txnDto(Transaction t, User viewer) {
        String customCat = store.getCustomCategoryForTxn(t.getTxnId());
        String catLabel = customCat != null ? customCat
                : (t.getCategory() != null ? t.getCategory().name().charAt(0) + t.getCategory().name().substring(1).toLowerCase() : null);
        String fromName = Transaction.BANK.equals(t.getFromUserId()) ? "Linked Bank" : store.displayName(t.getFromUserId());
        String toName = t.getType() == TransactionType.SPEND ? t.getToUserId() : store.displayName(t.getToUserId());
        boolean incoming = viewer != null && t.getToUserId().equals(viewer.getUserId()) && t.getType() != TransactionType.SPEND;
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("txnId", t.getTxnId());
        m.put("receiptCode", ReceiptService.receiptCode(t));
        m.put("type", t.getType().name());
        m.put("typeLabel", humanType(t.getType(), catLabel));
        m.put("fromUserId", t.getFromUserId());
        m.put("toUserId", t.getToUserId());
        m.put("fromName", fromName);
        m.put("toName", toName);
        m.put("amountPaise", t.getAmountPaise());
        m.put("category", t.getCategory() != null ? t.getCategory().name() : null);
        m.put("categoryLabel", catLabel);
        m.put("customCategory", customCat);
        m.put("status", t.getStatus().name());
        m.put("note", t.getNote());
        m.put("timestamp", t.getTimestamp().toString());
        m.put("direction", incoming ? "IN" : "OUT");
        m.put("myNote", viewer != null ? viewer.getPrivateNote(t.getTxnId()) : null);
        return m;
    }

    private static String humanType(TransactionType type, String catLabel) {
        switch (type) {
            case ADD_MONEY: return "Bank Top-up";
            case TRANSFER_TO_CHILD: return "Pocket Money";
            case REQUEST_PAYOUT: return "Approved Request";
            case CHILD_REMOVED: return "Account Closed Return";
            case WALLET_TRANSFER: return "Wallet Transfer";
            case SPEND: return catLabel != null ? catLabel + " Payment" : "Payment";
            default: return type.name();
        }
    }

    private Map<String, Object> reportDto(Student student, MonthlyReport rep, YearMonth ym) {
        Map<String, Object> cats = new LinkedHashMap<>();
        for (Category c : Category.values()) {
            Map<String, Object> cm = new LinkedHashMap<>();
            cm.put("category", c.name());
            cm.put("spent", rep.getSpent(c));
            cm.put("cap", rep.getCap(c));
            cm.put("baseCap", student.getCap(c));
            cm.put("capIncrease", student.getCapIncrease(c, ym));
            cm.put("remaining", rep.getRemaining(c));
            cm.put("percentUsed", rep.getPercentUsed(c));
            cm.put("notesLeft", rep.notesLeft(c));
            cats.put(c.name(), cm);
        }
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("studentId", student.getUserId());
        m.put("studentName", student.getName());
        m.put("yearMonth", ym.toString());
        m.put("headline", rep.headline());
        m.put("totalSpent", rep.getTotalSpent());
        m.put("totalReceived", rep.getTotalReceived());
        m.put("failedSpends", rep.getFailedSpends());
        m.put("totalLeftInLimits", rep.getTotalLeftInLimits());
        m.put("categories", cats);
        return m;
    }

    // ---------- Minimal Self-Contained JSON & HTTP Utilities ----------

    private static Map<String, Object> mapOf(Object... kv) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i + 1 < kv.length; i += 2) m.put(String.valueOf(kv[i]), kv[i + 1]);
        return m;
    }

    private static String str(Map<String, Object> m, String key) {
        Object v = m.get(key);
        return v == null ? "" : String.valueOf(v);
    }

    private static Map<String, String> parseQuery(String raw) {
        Map<String, String> map = new HashMap<>();
        if (raw == null || raw.isEmpty()) return map;
        for (String pair : raw.split("&")) {
            int eq = pair.indexOf('=');
            if (eq > 0) {
                map.put(URLDecoder.decode(pair.substring(0, eq), StandardCharsets.UTF_8),
                        URLDecoder.decode(pair.substring(eq + 1), StandardCharsets.UTF_8));
            }
        }
        return map;
    }

    private static void sendText(HttpExchange ex, int status, String ct, String body) throws IOException {
        addSecurityHeaders(ex);
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", ct + "; charset=utf-8");
        ex.sendResponseHeaders(status, bytes.length);
        try (OutputStream os = ex.getResponseBody()) { os.write(bytes); }
    }

    private static void sendJson(HttpExchange ex, int status, Object obj) throws IOException {
        addSecurityHeaders(ex);
        byte[] bytes = toJson(obj).getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        ex.getResponseHeaders().set("Cache-Control", "no-store");
        ex.sendResponseHeaders(status, bytes.length);
        try (OutputStream os = ex.getResponseBody()) { os.write(bytes); }
    }

    private static String toJson(Object v) {
        if (v == null) return "null";
        if (v instanceof Boolean || v instanceof Number) return String.valueOf(v);
        if (v instanceof String) return quote((String) v);
        if (v instanceof Map) {
            StringBuilder sb = new StringBuilder("{");
            boolean first = true;
            for (Map.Entry<?, ?> e : ((Map<?, ?>) v).entrySet()) {
                if (!first) sb.append(',');
                first = false;
                sb.append(quote(String.valueOf(e.getKey()))).append(':').append(toJson(e.getValue()));
            }
            return sb.append('}').toString();
        }
        if (v instanceof Iterable) {
            StringBuilder sb = new StringBuilder("[");
            boolean first = true;
            for (Object item : (Iterable<?>) v) {
                if (!first) sb.append(',');
                first = false;
                sb.append(toJson(item));
            }
            return sb.append(']').toString();
        }
        return quote(String.valueOf(v));
    }

    private static String quote(String s) {
        StringBuilder sb = new StringBuilder("\"");
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"': sb.append("\\\""); break;
                case '\\': sb.append("\\\\"); break;
                case '\b': sb.append("\\b"); break;
                case '\f': sb.append("\\f"); break;
                case '\n': sb.append("\\n"); break;
                case '\r': sb.append("\\r"); break;
                case '\t': sb.append("\\t"); break;
                default:
                    if (c < 0x20) sb.append(String.format("\\u%04x", (int) c));
                    else sb.append(c);
            }
        }
        return sb.append('"').toString();
    }

    // Simple recursive-descent JSON parser for API request bodies
    private static Map<String, Object> parseJsonObject(String json) {
        if (json == null || json.trim().isEmpty()) return Collections.emptyMap();
        JsonParser p = new JsonParser(json);
        Object val = p.parseValue();
        if (val instanceof Map) {
            @SuppressWarnings("unchecked")
            Map<String, Object> m = (Map<String, Object>) val;
            return m;
        }
        return Collections.emptyMap();
    }

    private static final class JsonParser {
        private static final int MAX_DEPTH = 32;
        private final String s;
        private int i;
        private int depth;
        JsonParser(String s) { this.s = s; }
        private void ws() { while (i < s.length() && Character.isWhitespace(s.charAt(i))) i++; }
        Object parseValue() {
            if (++depth > MAX_DEPTH) throw new IllegalArgumentException("JSON nesting too deep.");
            try {
                ws();
                if (i >= s.length()) return null;
                char c = s.charAt(i);
                if (c == '{') return parseObj();
                if (c == '[') return parseArr();
                if (c == '"') return parseStr();
                if (c == 't' && s.startsWith("true", i)) { i += 4; return Boolean.TRUE; }
                if (c == 'f' && s.startsWith("false", i)) { i += 5; return Boolean.FALSE; }
                if (c == 'n' && s.startsWith("null", i)) { i += 4; return null; }
                return parseNum();
            } finally {
                depth--;
            }
        }
        private Map<String, Object> parseObj() {
            Map<String, Object> m = new LinkedHashMap<>();
            i++; // {
            ws();
            if (i < s.length() && s.charAt(i) == '}') { i++; return m; }
            while (i < s.length()) {
                ws();
                if (i >= s.length() || s.charAt(i) != '"') throw new IllegalArgumentException("Malformed JSON object key.");
                String k = parseStr();
                ws();
                if (i < s.length() && s.charAt(i) == ':') i++;
                Object v = parseValue();
                m.put(k, v);
                ws();
                if (i < s.length() && s.charAt(i) == ',') { i++; continue; }
                if (i < s.length() && s.charAt(i) == '}') { i++; break; }
                throw new IllegalArgumentException("Malformed JSON object.");
            }
            return m;
        }
        private List<Object> parseArr() {
            List<Object> list = new ArrayList<>();
            i++; // [
            ws();
            if (i < s.length() && s.charAt(i) == ']') { i++; return list; }
            while (i < s.length()) {
                list.add(parseValue());
                ws();
                if (i < s.length() && s.charAt(i) == ',') { i++; continue; }
                if (i < s.length() && s.charAt(i) == ']') { i++; break; }
                throw new IllegalArgumentException("Malformed JSON array.");
            }
            return list;
        }
        private String parseStr() {
            if (i >= s.length() || s.charAt(i) != '"') throw new IllegalArgumentException("Expected JSON string.");
            i++; // "
            StringBuilder sb = new StringBuilder();
            while (i < s.length()) {
                char c = s.charAt(i++);
                if (c == '"') return sb.toString();
                if (c == '\\' && i < s.length()) {
                    char e = s.charAt(i++);
                    switch (e) {
                        case '"': sb.append('"'); break;
                        case '\\': sb.append('\\'); break;
                        case '/': sb.append('/'); break;
                        case 'b': sb.append('\b'); break;
                        case 'f': sb.append('\f'); break;
                        case 'n': sb.append('\n'); break;
                        case 'r': sb.append('\r'); break;
                        case 't': sb.append('\t'); break;
                        case 'u':
                            if (i + 4 > s.length()) throw new IllegalArgumentException("Invalid unicode escape.");
                            sb.append((char) Integer.parseInt(s.substring(i, i + 4), 16));
                            i += 4;
                            break;
                        default: sb.append(e);
                    }
                } else {
                    sb.append(c);
                }
            }
            throw new IllegalArgumentException("Unterminated JSON string.");
        }
        private Number parseNum() {
            int start = i;
            while (i < s.length() && "0123456789+-.eE".indexOf(s.charAt(i)) >= 0) i++;
            String tok = s.substring(start, i);
            if (tok.isEmpty()) throw new IllegalArgumentException("Invalid JSON token.");
            if (tok.contains(".") || tok.contains("e") || tok.contains("E")) return Double.parseDouble(tok);
            return Long.parseLong(tok);
        }
    }
}
