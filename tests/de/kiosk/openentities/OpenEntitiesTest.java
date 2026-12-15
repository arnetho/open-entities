package de.kiosk.openentities;
import java.util.*;
import me.jxl.kiosk.plugins.*;
import de.kiosk.openentities.OpenEntitiesPlugin.Config;

public class OpenEntitiesTest {
    static int fails = 0;
    static void ok(boolean c, String m) { System.out.println((c ? "OK   " : "FAIL ") + m); if (!c) fails++; }

    static class FakeHost implements PluginHost {
        Map<String, Object> lastSub; String unsub; String status; boolean err;
        Map<String, String> sensors = new LinkedHashMap<>(); Map<String, String> sensorNames = new LinkedHashMap<>();
        List<String> shows = new ArrayList<>(); List<OverlaySpec> specs = new ArrayList<>(); int hides = 0;
        List<String> subscribed = new ArrayList<>(); List<String> commands = new ArrayList<>();
        boolean saverInitial = false, deferCommand = false, failSubscribe = false;
        CommandCallback pendingCb;
        public void log(String m) {}
        public void showWindow(String t, String m, String b) {}
        public void hideWindow() {}
        @Override public void status(String m, boolean e) { status = m; err = e; }
        @Override public void haSubscribe(String key, Map<String, Object> msg, CommandCallback cb) { lastSub = msg; cb.onResult(true, null, null); }
        @Override public void haUnsubscribe(String key) { unsub = key; }
        @Override public void publishTextSensor(String key, String name, String state) { sensors.put(key, state); sensorNames.put(key, name); }
        @Override public void removeTextSensor(String key) { sensors.remove(key); sensorNames.remove(key); }
        @Override public void subscribe(String e) { if (failSubscribe) throw new UnsupportedOperationException("host.read fehlt"); subscribed.add(e); }
        @Override public void executeCommand(String c, Map<String, Object> a, CommandCallback cb) {
            commands.add(c); if (deferCommand) pendingCb = cb; else cb.onResult(true, saverInitial, null);
        }
        @Override public void showOverlay(String key, OverlaySpec spec, OverlayFactory f) { shows.add(key); specs.add(spec); }
        @Override public void hideOverlay(String key) { hides++; }
        OverlaySpec lastSpec() { return specs.get(specs.size() - 1); }
        String template() { return (String) lastSub.get("template"); }
    }

    static Map<String, Object> row(String label, String domain, String dc, String state) {
        Map<String, Object> r = new HashMap<>();
        r.put("label", label); r.put("domain", domain); r.put("deviceClass", dc); r.put("state", state);
        return r;
    }
    static Map<String, Object> event(Object result) {
        Map<String, Object> ev = new HashMap<>(); ev.put("result", result);
        Map<String, Object> pl = new HashMap<>(); pl.put("type", "event"); pl.put("event", ev);
        return pl;
    }
    static Map<String, Object> saver(boolean active) { Map<String, Object> m = new HashMap<>(); m.put("active", active); return m; }
    static Map<String, Object> map(Object... kv) { Map<String, Object> m = new HashMap<>(); for (int i = 0; i < kv.length; i += 2) m.put((String) kv[i], kv[i + 1]); return m; }
    static final String HA = "ks.ha.subscription.offen", SAVER = "ks.screensaver.state";
    static List<Object> L(Object... o) { return Arrays.asList(o); }

    public static void main(String[] a) throws Exception {
        // ---------------------------------------------------------- Template
        FakeHost h = new FakeHost(); OpenEntitiesPlugin p = new OpenEntitiesPlugin();
        p.start(h, new HashMap<String, Object>());
        ok(h.template().startsWith("{{ [(states.binary_sensor") && h.template().contains("'window'") && h.template().endsWith("] | tojson }}"), "default: one window rule");
        ok(h.subscribed.contains("screensaver.state") && h.commands.contains("isScreensaverActive"), "tracks screensaver state");
        ok(h.shows.isEmpty(), "no overlay before first result");

        // ---------------------------------------------------------- Overlay-Lebenszyklus
        p.onEvent(HA, event(L(L("Bad"))));
        ok(h.shows.isEmpty(), "result but screensaver inactive -> hidden");
        p.onEvent(SAVER, saver(true));
        ok(h.shows.size() == 1 && "widget".equals(h.shows.get(0)), "screensaver on -> overlay shown");
        ok("bottom".equals(h.lastSpec().anchor()) && "top".equals(h.lastSpec().layer()) && !h.lastSpec().touchable(), "default: bottom centre, top layer, not touchable");
        ok(h.lastSpec().insetLeft() == 16 && !h.lastSpec().closeOnBack(), "inset 16, back does not close");
        ok(p.currentModel().sections.get(0).items.equals(L("Bad")), "model holds result");
        p.onEvent(HA, event(L(L("Bad", "Küche"))));
        ok(h.shows.size() == 1 && p.currentModel().sections.get(0).items.size() == 2, "new result updates content without new overlay");
        p.onEvent(SAVER, saver(false));
        ok(h.hides == 1, "screensaver off -> overlay hidden");
        p.onEvent(SAVER, saver(false));
        ok(h.hides == 1, "no second hide");
        p.onEvent(SAVER, saver(true));
        ok(h.shows.size() == 2, "screensaver on again -> shown again");

        p.configure(map("vertical", "Oben", "horizontal", "Rechts"));
        ok(h.shows.size() == 3 && "top-right".equals(h.lastSpec().anchor()), "position change re-shows at top-right");
        int shows = h.shows.size();
        p.configure(map("vertical", "Oben", "horizontal", "Rechts", "size", 60, "widgetOpacity", 20, "title", "X"));
        ok(h.shows.size() == shows && p.currentModel().config.size == 60, "size/colour/title change does not recreate overlay");
        int hides0 = h.hides;
        p.configure(map("filters", Arrays.asList(row("Lichter", "light", "", "on"))));
        ok(h.hides == hides0 && h.shows.size() == shows + 1, "filter change keeps overlay (re-show for default position, no hide)");
        p.onEvent(HA, event(L(L("Flur"))));
        ok(p.currentModel().sections.get(0).label.equals("Lichter"), "new result after filter change");

        // showOn
        FakeHost d = new FakeHost(); OpenEntitiesPlugin pd = new OpenEntitiesPlugin();
        pd.start(d, map("showOn", "Dashboard"));
        pd.onEvent(HA, event(L(L("Bad"))));
        ok(d.shows.size() == 1 && "dashboard".equals(d.lastSpec().layer()), "showOn Dashboard: shown without screensaver, dashboard layer");
        FakeHost i = new FakeHost(); OpenEntitiesPlugin pi = new OpenEntitiesPlugin();
        pi.start(i, map("showOn", "Immer"));
        pi.onEvent(HA, event(L(L("Bad"))));
        ok(i.shows.size() == 1 && "top".equals(i.lastSpec().layer()), "showOn Immer: top layer, no screensaver needed");
        pi.onEvent(SAVER, saver(true)); pi.onEvent(SAVER, saver(false));
        ok(i.shows.size() == 1 && i.hides == 0, "Immer ignores screensaver changes");

        // hideWhenEmpty
        FakeHost e = new FakeHost(); e.saverInitial = true; OpenEntitiesPlugin pe = new OpenEntitiesPlugin();
        pe.start(e, map("hideWhenEmpty", true));
        pe.onEvent(HA, event(L(new ArrayList<Object>())));
        ok(e.shows.isEmpty(), "hideWhenEmpty: nothing to show -> no overlay (screensaver already active at start)");
        pe.onEvent(HA, event(L(L("Bad"))));
        ok(e.shows.size() == 1, "hideWhenEmpty: match appears -> overlay");
        pe.onEvent(HA, event(L(new ArrayList<Object>())));
        ok(e.hides == 1, "hideWhenEmpty: match gone -> overlay hidden");
        FakeHost e2 = new FakeHost(); e2.saverInitial = true; OpenEntitiesPlugin pe2 = new OpenEntitiesPlugin();
        pe2.start(e2, new HashMap<String, Object>());
        pe2.onEvent(HA, event(L(new ArrayList<Object>())));
        ok(e2.shows.size() == 1, "without hideWhenEmpty the empty text is shown");

        // veraltete Startabfrage
        FakeHost s = new FakeHost(); s.deferCommand = true; OpenEntitiesPlugin ps = new OpenEntitiesPlugin();
        ps.start(s, new HashMap<String, Object>());
        ps.onEvent(HA, event(L(L("Bad"))));
        ps.onEvent(SAVER, saver(true));
        s.pendingCb.onResult(true, Boolean.FALSE, null);
        ok(s.shows.size() == 1 && s.hides == 0, "stale initial answer is ignored");
        // Startabfrage liefert Zustand
        FakeHost s2 = new FakeHost(); s2.saverInitial = true; OpenEntitiesPlugin ps2 = new OpenEntitiesPlugin();
        ps2.start(s2, new HashMap<String, Object>());
        ps2.onEvent(HA, event(L(L("Bad"))));
        ok(s2.shows.size() == 1, "initial state active -> shown on first result");
        // kein host.read
        FakeHost f = new FakeHost(); f.failSubscribe = true; OpenEntitiesPlugin pf = new OpenEntitiesPlugin();
        pf.start(f, new HashMap<String, Object>());
        ok(f.err && f.status.contains("Bildschirmschoner-Status nicht lesbar"), "missing host.read reported");

        // Anker
        String[][] combos = {{"Oben","Links","top-left"},{"Oben","Mitte","top"},{"Oben","Rechts","top-right"},{"Unten","Links","bottom-left"},{"Unten","Mitte","bottom"},{"Unten","Rechts","bottom-right"}};
        boolean allAnchors = true;
        for (String[] cmb : combos) allAnchors &= cmb[2].equals(OpenEntitiesPlugin.anchor(Config.from(map("vertical", cmb[0], "horizontal", cmb[1]))));
        ok(allAnchors, "all six positions map to anchors");
        Config bad = Config.from(map("vertical", "Mitte", "horizontal", "x", "size", 9999, "widgetOpacity", -5, "showOn", "nix"));
        ok(bad.vertical.equals("Unten") && bad.horizontal.equals("Mitte") && bad.size == 200 && bad.widgetOpacity == 0 && bad.showOn.equals("Bildschirmschoner"), "invalid values clamped/fallback");

        // Farbe / Layout-Mathematik
        ok(OverlayView.argb("#FF0000", 100) == 0xFFFF0000 && OverlayView.argb("#00ff00", 0) == 0x0000FF00 && OverlayView.argb("#202020", 50) == 0x80202020, "argb: opaque, transparent, 50%");
        FlowMath.Result fm = FlowMath.compute(new int[]{50, 50, 50}, new int[]{20, 20, 20}, 120, 8, 6);
        ok(fm.x[1] == 58 && fm.y[1] == 0 && fm.x[2] == 0 && fm.y[2] == 26 && fm.width == 108 && fm.height == 46, "flow wraps after two chips");
        FlowMath.Result one = FlowMath.compute(new int[]{300}, new int[]{20}, 120, 8, 6);
        ok(one.x[0] == 0 && one.height == 20 && one.width == 300, "oversize chip stays on its own line");
        FlowMath.Result none = FlowMath.compute(new int[0], new int[0], 120, 8, 6);
        ok(none.width == 0 && none.height == 0, "empty flow");

        // ---------------------------------------------------------- Filter, Readings, Status
        FakeHost g = new FakeHost(); OpenEntitiesPlugin q = new OpenEntitiesPlugin();
        Map<String, Object> rs = map("filters", Arrays.asList(row("Fenster offen", "binary_sensor", "window", "on"), row("Lichter an", "light", "", "on")));
        q.start(g, rs);
        ok("Warte auf Home Assistant …".equals(g.sensors.get("filter0")) && g.sensors.size() == 2, "loading placeholder per filter");
        ok(g.template().contains("states.light | selectattr('state', 'eq', 'on')") && !g.template().contains("states.light | selectattr('attributes"), "light rule without device class");
        q.onEvent(HA, event(L(L("Küche", "Bad"), new ArrayList<Object>())));
        ok("2 Treffer\n• Küche\n• Bad".equals(g.sensors.get("filter0")) && "Keine Treffer".equals(g.sensors.get("filter1")), "readings list matches");
        ok(g.status.equals("Fenster offen: 2"), "status: " + g.status);
        q.configure(map("filters", Arrays.asList(row("Offene Fenster", "binary_sensor", "window", "on"), row("Lichter an", "light", "", "on"))));
        ok("Offene Fenster".equals(g.sensorNames.get("filter0")) && q.currentModel().sections.get(0).label.equals("Offene Fenster") && q.currentModel().sections.get(0).items.size() == 2, "relabel keeps result, updates model and reading");
        q.configure(map("filters", Arrays.asList(row("Lichter an", "light", "", "on"))));
        ok(g.sensors.size() == 1 && g.sensors.containsKey("filter0"), "extra readings removed");
        List<Object> lots = new ArrayList<>(); for (int k = 0; k < 40; k++) lots.add("Sehr langer Entitätsname Nummer " + k);
        q.onEvent(HA, event(L(lots)));
        ok(g.sensors.get("filter0").length() <= 512 && g.sensors.get("filter0").contains("… und ") && g.sensors.get("filter0").startsWith("40 Treffer"), "long reading truncated");
        Map<String, Object> badTerm = row("Kaputt", "light", "", "on"); badTerm.put("contains", "a'b");
        q.configure(map("filters", Arrays.asList(badTerm)));
        q.onEvent(HA, event(L(new ArrayList<Object>())));
        ok("Ungültiger Suchbegriff".equals(g.sensors.get("filter0")) && g.err && g.status.contains("Ungültiger Suchbegriff"), "invalid term in reading and status");
        ok("{{ [[]] | tojson }}".equals(g.template()), "invalid rule -> empty expression");
        q.onEvent(HA, event(L(L("Z"))));
        ok(g.err && g.status.contains("Ungültiger"), "warning stays visible");

        // Namensfilter
        Map<String, Object> nf = row("Fenster", "alle", "", "on"); nf.put("contains", "window, Fenster");
        q.configure(map("filters", Arrays.asList(nf)));
        ok(g.template().contains("(states | selectattr('state', 'eq', 'on') | selectattr('entity_id', 'search', '(?i)window|Fenster')") && g.template().contains("selectattr('name', 'search', '(?i)window|Fenster')") && g.template().contains("unique"), "name filter: entity_id and name, domain alle");
        Map<String, Object> blank = row("Lichter", "light", "", "on"); blank.put("contains", "  ");
        q.configure(map("filters", Arrays.asList(blank)));
        ok(!g.template().contains("search"), "blank term = no name filter");

        // Injection
        q.configure(map("filters", Arrays.asList(row("<x>", "x'); DROP", "a b", "on' or 1"))));
        ok(g.template().contains("states.binary_sensor") && !g.template().contains("DROP") && !g.template().contains(" or 1") && !g.template().contains("a b"), "injection falls back: " + g.template());

        // Feste Entitäten
        FakeHost w = new FakeHost(); OpenEntitiesPlugin pw = new OpenEntitiesPlugin();
        Map<String, Object> f1 = map("entity", "light.flur", "state", "on", "name", "Flurlicht");
        Map<String, Object> f2 = map("entity", "lock.haustuer", "state", "unlocked", "name", "");
        Map<String, Object> f3 = map("entity", "evil'); x", "state", "on", "name", "");
        Map<String, Object> f4 = map("entity", "light.kueche", "state", "o'n", "name", "");
        pw.start(w, map("filters", Arrays.asList(row("Fenster offen", "binary_sensor", "window", "on")), "fixed", Arrays.asList(f1, f2, f3, f4), "fixedLabel", "Sonstiges"));
        ok(w.template().contains("is_state('light.flur', 'on')") && w.template().contains("is_state('lock.haustuer', 'unlocked')") && !w.template().contains("evil") && w.template().contains("is_state('light.kueche', 'on')") && w.template().contains("reject('none')"), "fixed entities in template, bad ones sanitised");
        ok(w.sensors.keySet().equals(new LinkedHashSet<>(Arrays.asList("filter0", "fixed"))), "fixed reading placeholder: " + w.sensors.keySet());
        pw.onEvent(HA, event(L(L("Bad"), L(L("light.flur", "Flur Lampe"), L("lock.haustuer", "Haustür")))));
        OpenEntitiesPlugin.Section fxs = pw.currentModel().sections.get(1);
        ok(fxs.fixed && fxs.label.equals("Sonstiges") && fxs.items.equals(L("Flurlicht", "Haustür")), "fixed section with name override: " + fxs.items);
        ok(w.sensors.get("fixed").startsWith("2 Treffer\n• Flurlicht") && "Sonstiges".equals(w.sensorNames.get("fixed")), "fixed reading");
        ok(w.status.contains("Sonstiges: 2"), "status includes fixed");
        pw.configure(map("filters", Arrays.asList(row("Fenster offen", "binary_sensor", "window", "on")), "fixed", new ArrayList<Object>()));
        ok(!w.sensors.containsKey("fixed") && !w.template().contains("is_state"), "fixed removed -> reading and template gone");
        pw.configure(map("filters", new ArrayList<Object>(), "fixed", Arrays.asList(f1)));
        ok(w.template().startsWith("{{ [([(['light.flur'"), "only fixed entities: " + w.template());
        pw.onEvent(HA, event(L(L(L("light.flur", "Flur")))));
        ok(pw.currentModel().sections.get(0).items.equals(L("Flurlicht")), "fixed works without filters");

        // Obergrenze, leere Liste, eigenes Template, Fehler
        List<Object> many = new ArrayList<>(); for (int k = 0; k < 12; k++) many.add(row("R" + k, "light", "", "on"));
        q.configure(map("filters", many));
        ok(g.template().split("states\\.light", -1).length - 1 == 8, "max 8 rules");
        q.configure(map("filters", new ArrayList<Object>()));
        ok("{{ [] | tojson }}".equals(g.template()), "no rules -> empty list template");
        q.configure(map("customTemplate", "{{ ['A', 'B'] | tojson }}"));
        ok("{{ ['A', 'B'] | tojson }}".equals(g.template()), "custom template overrides");
        q.onEvent(HA, event(L("A", "B")));
        ok(q.currentModel().sections.size() == 1 && q.currentModel().sections.get(0).items.equals(L("A", "B")), "custom template renders single list");
        q.onEvent(HA, new HashMap<String, Object>() {{ put("type", "event"); put("event", new HashMap<String, Object>() {{ put("error", "UndefinedError"); }}); }});
        ok(g.err && g.status.contains("UndefinedError"), "template error reported");

        // Host ohne Overlay-Unterstützung
        FakeHost n = new FakeHost() { @Override public void showOverlay(String k, OverlaySpec sp, OverlayFactory f) { throw new UnsupportedOperationException("Native overlays are unavailable"); } };
        n.saverInitial = true; OpenEntitiesPlugin pn = new OpenEntitiesPlugin();
        pn.start(n, new HashMap<String, Object>());
        pn.onEvent(HA, event(L(L("Bad"))));
        ok(n.err && n.status.contains("Overlay nicht verfügbar"), "no overlay support reported, no crash");

        System.out.println(fails == 0 ? "ALL PASSED" : fails + " FAILED");
        System.exit(fails);
    }
}
