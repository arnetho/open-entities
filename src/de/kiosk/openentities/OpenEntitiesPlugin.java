// SPDX-License-Identifier: Apache-2.0
package de.kiosk.openentities;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import android.content.Context;
import android.view.View;
import android.widget.LinearLayout;

import me.jxl.kiosk.plugins.KioskPlugin;
import me.jxl.kiosk.plugins.KsTheme;
import me.jxl.kiosk.plugins.OverlayFactory;
import me.jxl.kiosk.plugins.OverlaySpec;
import me.jxl.kiosk.plugins.PluginHost;

/**
 * Zeigt auf dem Bildschirmschoner alle Home-Assistant-Entitäten an, die einen
 * bestimmten Zustand haben (Standard: alle Fenster, die geöffnet sind).
 *
 * Die Liste kommt live aus einem Home-Assistant-Template (render_template),
 * die Anzeige ist ein HTML-Bildschirmschoner.
 */
public final class OpenEntitiesPlugin implements KioskPlugin {
    static final String KEY = "offen";
    private static final int MAX_ITEMS = 40;
    private static final int MAX_RULES = 8;
    static final String ALL = "alle";
    private static final String CUSTOM_LABEL = "Treffer (eigenes Template)";
    private static final int READING_LIMIT = 470;
    private static final String WAITING = "Warte auf Home Assistant …";
    private static final Pattern TERM = Pattern.compile("[\\p{L}\\p{N}_ ,\\-]{1,60}");
    private static final Pattern ID_PART = Pattern.compile("[a-z0-9_]{1,64}");
    private static final Pattern ENTITY_ID = Pattern.compile("[a-z0-9_]+\\.[a-z0-9_]+");
    private static final Pattern STATE_TERM = Pattern.compile("[\\p{L}\\p{N}_ .\\-]{1,64}");
    private static final int MAX_FIXED = 16;
    static final String FIXED_KEY = "fixed";
    private static final String FIXED_READING = "Feste Entitäten";
    private static final Pattern COLOR = Pattern.compile("#[0-9a-fA-F]{6}");

    /** Ein Filter: Domain + optionale Geräteklasse + Zustand + optionaler Namensfilter. */
    static final class Rule {
        String label = "Fenster offen";
        String domain = "binary_sensor";
        String deviceClass = "";
        String state = "on";
        /** Fertiges Regex-Muster ("(?i)a|b") oder leer. */
        String contains = "";
        /** true, wenn der Suchbegriff unzulässige Zeichen enthielt. */
        boolean invalid = false;

        /** Jinja-Ausdruck, der die sortierten Namen aller passenden Entitäten liefert. */
        String expression() {
            if (invalid) return "[]";
            StringBuilder f = new StringBuilder(domain.equals(ALL) ? "states" : "states." + domain);
            if (!deviceClass.isEmpty()) {
                f.append(" | selectattr('attributes.device_class', 'eq', '").append(deviceClass).append("')");
            }
            f.append(" | selectattr('state', 'eq', '").append(state).append("')");
            if (contains.isEmpty()) return "(" + f + " | map(attribute='name') | sort | list)";
            String byId = f + " | selectattr('entity_id', 'search', '" + contains + "') | map(attribute='name') | list";
            String byName = f + " | selectattr('name', 'search', '" + contains + "') | map(attribute='name') | list";
            return "(((" + byId + ") + (" + byName + ")) | unique | sort | list)";
        }
    }

    /** Eine fest gewählte Entität, die bei passendem Zustand angezeigt wird. */
    static final class Fixed {
        String entityId = "";
        String state = "on";
        /** Eigener Anzeigename, leer = Name aus Home Assistant. */
        String name = "";
    }

    /** Eine Gruppe von Treffern, die zu einem Filter gehört. */
    static final class Section {
        final String label;
        final List<String> items;
        /** Hinweis statt Trefferliste, z. B. bei ungültigem Suchbegriff. */
        final String error;
        /** true für die Gruppe der festen Entitäten. */
        final boolean fixed;
        Section(String label, List<String> items, String error) {
            this(label, items, error, false);
        }
        Section(String label, List<String> items, String error, boolean fixed) {
            this.label = label;
            this.items = items;
            this.error = error;
            this.fixed = fixed;
        }
    }

    /** Validierte Einstellungen. */
    static final class Config {
        String title = "Status";
        String emptyText = "Alles in Ordnung";
        List<Rule> rules = new ArrayList<Rule>();
        String customTemplate = "";
        String warning = null;
        List<Fixed> fixed = new ArrayList<Fixed>();
        String fixedLabel = "Weitere Entitäten";
        String vertical = "Unten";
        String horizontal = "Mitte";
        int size = 100;
        String textColor = "#FFFFFF";
        String accentColor = "#FFB74D";
        String widgetColor = "#202020";
        int widgetOpacity = 70;
        /** Wo das Widget erscheint: Bildschirmschoner, Dashboard oder Immer. */
        String showOn = "Bildschirmschoner";
        boolean hideWhenEmpty = false;

        Config() {
            Rule windows = new Rule();
            windows.deviceClass = "window";
            rules.add(windows);
        }

        static Config from(Map<String, Object> s) {
            Config c = new Config();
            Object rawTitle = s == null ? null : s.get("title");
            if (rawTitle instanceof String) {
                String t = ((String) rawTitle).trim();
                c.title = t.length() > 80 ? t.substring(0, 80) : t;
            }
            c.emptyText = text(s, "emptyText", c.emptyText, 120);
            c.customTemplate = text(s, "customTemplate", "", 4000).trim();
            c.textColor = color(s, "textColor", c.textColor);
            c.accentColor = color(s, "accentColor", c.accentColor);
            c.widgetColor = color(s, "widgetColor", c.widgetColor);
            c.widgetOpacity = number(s, "widgetOpacity", c.widgetOpacity, 0, 100);
            c.showOn = choice(s, "showOn", c.showOn, "Bildschirmschoner", "Dashboard", "Immer");
            c.hideWhenEmpty = s != null && Boolean.TRUE.equals(s.get("hideWhenEmpty"));
            c.size = number(s, "size", c.size, 30, 200);
            c.vertical = choice(s, "vertical", c.vertical, "Oben", "Unten");
            c.horizontal = choice(s, "horizontal", c.horizontal, "Links", "Mitte", "Rechts");
            Object rawFixedLabel = s == null ? null : s.get("fixedLabel");
            if (rawFixedLabel instanceof String) {
                String t = ((String) rawFixedLabel).trim();
                c.fixedLabel = t.length() > 60 ? t.substring(0, 60) : t;
            }
            Object frows = s == null ? null : s.get("fixed");
            if (frows instanceof List) {
                for (Object row : (List<?>) frows) {
                    if (c.fixed.size() >= MAX_FIXED) break;
                    if (!(row instanceof Map)) continue;
                    @SuppressWarnings("unchecked")
                    Map<String, Object> m = (Map<String, Object>) row;
                    Object id = m.get("entity");
                    if (!(id instanceof String) || !ENTITY_ID.matcher(((String) id).trim()).matches()) continue;
                    Fixed f = new Fixed();
                    f.entityId = ((String) id).trim();
                    Object st = m.get("state");
                    f.state = st instanceof String && STATE_TERM.matcher(((String) st).trim()).matches()
                            ? ((String) st).trim() : f.state;
                    f.name = text(m, "name", "", 60).trim();
                    c.fixed.add(f);
                }
            }
            Object rows = s == null ? null : s.get("filters");
            if (rows instanceof List) {
                c.rules = new ArrayList<Rule>();
                for (Object row : (List<?>) rows) {
                    if (c.rules.size() >= MAX_RULES) break;
                    if (!(row instanceof Map)) continue;
                    @SuppressWarnings("unchecked")
                    Map<String, Object> m = (Map<String, Object>) row;
                    Rule r = new Rule();
                    r.domain = idPart(m, "domain", r.domain, false);
                    r.deviceClass = idPart(m, "deviceClass", "", true);
                    r.state = idPart(m, "state", r.state, false);
                    r.label = text(m, "label", r.domain, 60);
                    String term = term(m, "contains");
                    if (term == null) {
                        r.invalid = true;
                        c.warning = "Ungültiger Suchbegriff im Filter „" + r.label
                                + "“ (erlaubt: Buchstaben, Ziffern, _ - Leerzeichen, Komma)";
                    } else {
                        r.contains = term;
                    }
                    c.rules.add(r);
                }
            }
            return c;
        }

        /** Das Jinja-Template, das Home Assistant live auswertet. */
        String template() {
            if (!customTemplate.isEmpty()) return customTemplate;
            StringBuilder t = new StringBuilder("{{ [");
            for (int i = 0; i < rules.size(); i++) {
                if (i > 0) t.append(", ");
                t.append(rules.get(i).expression());
            }
            if (!fixed.isEmpty()) {
                if (!rules.isEmpty()) t.append(", ");
                t.append(fixedExpression());
            }
            return t.append("] | tojson }}").toString();
        }

        /** Liefert [Entity-ID, Name]-Paare der festen Entitäten, die ihren Zustand haben. */
        String fixedExpression() {
            StringBuilder t = new StringBuilder("([");
            for (int i = 0; i < fixed.size(); i++) {
                Fixed f = fixed.get(i);
                if (i > 0) t.append(", ");
                t.append("(['").append(f.entityId).append("', state_attr('").append(f.entityId)
                 .append("', 'friendly_name') or '").append(f.entityId).append("'] if is_state('")
                 .append(f.entityId).append("', '").append(f.state).append("') else none)");
            }
            return t.append("] | reject('none') | list)").toString();
        }

        /** Eigener Anzeigename der ersten festen Entität mit dieser ID, sonst null. */
        String overrideFor(String entityId) {
            for (Fixed f : fixed) {
                if (f.entityId.equals(entityId) && !f.name.isEmpty()) return f.name;
            }
            return null;
        }
    }

    /** Unveränderlicher Stand, aus dem das Overlay gezeichnet wird. */
    static final class Model {
        final Config config;
        final List<Section> sections;

        Model(Config config, List<Section> sections) {
            this.config = config;
            this.sections = sections;
        }
    }

    static final String OVERLAY_KEY = "widget";
    static final String EVENT_SAVER = "ks.screensaver.state";

    private PluginHost host;
    private Config config = new Config();
    private List<Section> sections = new ArrayList<Section>();
    /** Wurde schon einmal ein Ergebnis von Home Assistant empfangen? Erst dann erscheint das Overlay. */
    private boolean everResult;
    private boolean screensaverActive;
    /** Zählt Statuswechsel, damit eine späte Antwort auf die Startabfrage nichts überschreibt. */
    private int saverRevision;
    /** Kennung des gezeigten Overlays (Anker + Ebene), null = nicht sichtbar. */
    private String shownSignature;
    private boolean layerUnsupported;
    private volatile Model model = new Model(new Config(), new ArrayList<Section>());
    private volatile LinearLayout view;
    private volatile KsTheme viewTheme;
    /** Letztes Template-Ergebnis von Home Assistant, null bis das erste eintrifft. */
    private Object lastResult;
    /** Zuletzt veröffentlichte Readings (Schlüssel -> Name + Wert), um Doppeltes zu sparen. */
    private final Map<String, String> readings = new HashMap<String, String>();
    private boolean readingsUnavailable;

    @Override
    public synchronized void start(PluginHost host, Map<String, Object> settings) {
        this.host = host;
        this.config = Config.from(settings);
        this.model = new Model(config, sections);
        publishReadings();
        host.status("Warte auf Home Assistant …", false);
        if (config.warning != null) updateStatus();
        trackScreensaver();
        subscribe();
    }

    @Override
    public synchronized void configure(Map<String, Object> settings) {
        Config next = Config.from(settings);
        boolean templateChanged = !next.template().equals(config.template());
        config = next;
        if (templateChanged) {
            try {
                host.haUnsubscribe(KEY);
            } catch (RuntimeException ignored) {
                // Abo war nicht aktiv
            }
            lastResult = null;
            subscribe();
        } else if (lastResult != null) {
            sections = parseSections(config, lastResult);
        }
        publishReadings();
        updateStatus();
        applyOverlay();
    }

    @Override
    public void execute(String command, Map<String, Object> arguments) {
        // Das Plugin deklariert keine Aktionen.
    }

    @Override
    public synchronized void onEvent(String event, Map<String, Object> payload) {
        if (event.equals(EVENT_SAVER)) {
            saverRevision++;
            screensaverActive = Boolean.TRUE.equals(payload.get("active"));
            applyOverlay();
            return;
        }
        if (!event.equals("ks.ha.subscription." + KEY)) return;
        Object type = payload.get("type");
        if ("event".equals(type)) {
            Object ev = payload.get("event");
            if (ev instanceof Map) handleResult((Map<?, ?>) ev);
        } else if ("disconnected".equals(type)) {
            host.status("Verbindung zu Home Assistant getrennt – letzter Stand bleibt sichtbar", true);
        } else if ("resubscribed".equals(type)) {
            updateStatus();
        } else if ("ended".equals(type)) {
            host.status("Home Assistant hat das Abo abgelehnt: " + payload.get("error"), true);
        } else if ("overflow".equals(type) || "too_large".equals(type)) {
            host.log("Ereignis verworfen: " + type);
        }
    }

    @Override
    public void stop() {
        // KS hat den Host bereits widerrufen; nichts mehr aufrufen.
    }

    private void subscribe() {
        Map<String, Object> message = new HashMap<String, Object>();
        message.put("type", "render_template");
        message.put("template", config.template());
        message.put("report_errors", Boolean.TRUE);
        try {
            host.haSubscribe(KEY, message, new PluginHost.CommandCallback() {
                @Override
                public void onResult(boolean ok, Object data, String error) {
                    if (!ok) host.status("Home Assistant: " + error, true);
                }
            });
        } catch (RuntimeException e) {
            host.status("Home Assistant nicht verfügbar: " + e.getMessage(), true);
        }
    }

    private void handleResult(Map<?, ?> ev) {
        Object error = ev.get("error");
        if (error != null) {
            host.status("Template-Fehler: " + error, true);
            return;
        }
        if (!ev.containsKey("result")) return;
        lastResult = ev.get("result");
        everResult = true;
        sections = parseSections(config, lastResult);
        publishReadings();
        updateStatus();
        applyOverlay();
    }

    private void updateStatus() {
        if (config.warning != null) {
            host.status(config.warning, true);
            return;
        }
        StringBuilder b = new StringBuilder();
        for (Section sec : sections) {
            if (sec.items.isEmpty()) continue;
            if (b.length() > 0) b.append(" · ");
            if (!sec.label.isEmpty()) b.append(sec.label).append(": ");
            b.append(sec.items.size());
        }
        host.status(b.length() == 0 ? config.emptyText : b.toString(), false);
    }

    // ------------------------------------------------------------- Overlay

    /** Aktueller Anzeigestand (für Tests). */
    Model currentModel() {
        return model;
    }

    /** Liest den Bildschirmschoner-Zustand: einmal beim Start und danach über Ereignisse. */
    private void trackScreensaver() {
        try {
            host.subscribe("screensaver.state");
            final int revision = saverRevision;
            host.executeCommand("isScreensaverActive", Collections.<String, Object>emptyMap(),
                    new PluginHost.CommandCallback() {
                        @Override
                        public void onResult(boolean ok, Object data, String error) {
                            if (ok) setScreensaverActive(Boolean.TRUE.equals(data), revision);
                        }
                    });
        } catch (RuntimeException e) {
            host.status("Bildschirmschoner-Status nicht lesbar: " + e.getMessage(), true);
        }
    }

    private synchronized void setScreensaverActive(boolean active, int revision) {
        if (revision != saverRevision) return; // inzwischen kam ein neueres Ereignis
        screensaverActive = active;
        applyOverlay();
    }

    /** Zeigt, aktualisiert oder entfernt das Overlay je nach aktuellem Zustand. */
    private void applyOverlay() {
        model = new Model(config, sections);
        boolean visible = shouldShow(config, sections, everResult, screensaverActive);
        if (!visible) {
            if (shownSignature != null) {
                shownSignature = null;
                try {
                    host.hideOverlay(OVERLAY_KEY);
                } catch (RuntimeException ignored) {
                    // nichts zu entfernen
                }
            }
            return;
        }
        String signature = signature(config);
        if (signature.equals(shownSignature)) {
            refreshView();
            return;
        }
        try {
            host.showOverlay(OVERLAY_KEY, buildSpec(config), new WidgetFactory());
            shownSignature = signature;
            if (layerUnsupported) {
                host.status("Diese Kiosk-Satellite-Version kann das Overlay nicht über den Bildschirmschoner legen", true);
            }
        } catch (RuntimeException e) {
            host.status("Overlay nicht verfügbar: " + e.getMessage(), true);
        }
    }

    /** Baut den Inhalt des bestehenden Overlays neu auf, ohne es neu anzulegen. */
    private void refreshView() {
        final LinearLayout v = view;
        final KsTheme t = viewTheme;
        if (v == null || t == null) return;
        v.post(new Runnable() {
            @Override
            public void run() {
                if (view == v) OverlayView.populate(v, t, model);
            }
        });
    }

    private OverlaySpec buildSpec(Config c) {
        OverlaySpec spec = OverlaySpec.at(anchor(c)).inset(16).touchable(false).closeOnBack(false);
        try {
            spec.layer(layerFor(c));
            spec.enter(OverlaySpec.FADE).exit(OverlaySpec.FADE);
        } catch (LinkageError e) {
            // ältere Kiosk-Satellite-Version ohne Ebenen oder Übergänge
            layerUnsupported = true;
        }
        return spec;
    }

    private final class WidgetFactory implements OverlayFactory {
        @Override
        public View create(Context context, KsTheme theme) {
            LinearLayout root = new LinearLayout(context);
            OverlayView.populate(root, theme, model);
            synchronized (OpenEntitiesPlugin.this) {
                view = root;
                viewTheme = theme;
            }
            return root;
        }

        @Override
        public void onThemeChanged(View v, KsTheme theme) {
            viewTheme = theme;
            if (v instanceof LinearLayout) OverlayView.populate((LinearLayout) v, theme, model);
        }

        @Override
        public void onDestroy(View v) {
            synchronized (OpenEntitiesPlugin.this) {
                if (view == v) {
                    view = null;
                    viewTheme = null;
                }
            }
        }
    }

    /** Soll das Overlay gerade zu sehen sein? */
    static boolean shouldShow(Config c, List<Section> sections, boolean haveResult, boolean screensaverActive) {
        if (!haveResult) return false;
        if (c.showOn.equals("Bildschirmschoner") && !screensaverActive) return false;
        return !(c.hideWhenEmpty && total(sections) == 0);
    }

    static int total(List<Section> sections) {
        int n = 0;
        for (Section sec : sections) n += sec.items.size();
        return n;
    }

    /** Anker aus senkrechter und waagerechter Position. */
    static String anchor(Config c) {
        boolean top = c.vertical.equals("Oben");
        if (c.horizontal.equals("Links")) return top ? OverlaySpec.TOP_LEFT : OverlaySpec.BOTTOM_LEFT;
        if (c.horizontal.equals("Rechts")) return top ? OverlaySpec.TOP_RIGHT : OverlaySpec.BOTTOM_RIGHT;
        return top ? OverlaySpec.TOP : OverlaySpec.BOTTOM;
    }

    static String layerFor(Config c) {
        return c.showOn.equals("Dashboard") ? OverlaySpec.LAYER_DASHBOARD : OverlaySpec.LAYER_TOP;
    }

    /** Alles, was ein neues Overlay erzwingt. Größe, Farben und Texte ändern nur den Inhalt. */
    static String signature(Config c) {
        return anchor(c) + "|" + layerFor(c);
    }

    /**
     * Zeigt pro Filter die gefundenen Entitäten unter "Readings" auf der Plugin-Seite an,
     * damit sich die Einstellungen sofort prüfen lassen.
     */
    private void publishReadings() {
        if (readingsUnavailable) return;
        List<String> keys = new ArrayList<String>();
        List<String> names = new ArrayList<String>();
        List<String> values = new ArrayList<String>();
        if (lastResult == null) {
            if (config.customTemplate.isEmpty()) {
                for (int i = 0; i < config.rules.size(); i++) {
                    keys.add("filter" + i);
                    names.add(config.rules.get(i).label);
                    values.add(WAITING);
                }
                if (!config.fixed.isEmpty()) {
                    keys.add(FIXED_KEY);
                    names.add(config.fixedLabel.isEmpty() ? FIXED_READING : config.fixedLabel);
                    values.add(WAITING);
                }
            } else {
                keys.add("filter0");
                names.add(CUSTOM_LABEL);
                values.add(WAITING);
            }
        } else {
            int index = 0;
            for (Section sec : sections) {
                if (sec.fixed) {
                    keys.add(FIXED_KEY);
                    names.add(sec.label.isEmpty() ? FIXED_READING : sec.label);
                } else {
                    keys.add("filter" + index++);
                    names.add(sec.label.isEmpty() ? CUSTOM_LABEL : sec.label);
                }
                values.add(readingValue(sec));
            }
        }
        try {
            for (int i = 0; i < keys.size(); i++) {
                String key = keys.get(i);
                String sig = names.get(i) + "\u0000" + values.get(i);
                if (sig.equals(readings.get(key))) continue;
                host.publishTextSensor(key, names.get(i), values.get(i));
                readings.put(key, sig);
            }
            for (String key : new ArrayList<String>(readings.keySet())) {
                if (keys.contains(key)) continue;
                readings.remove(key);
                host.removeTextSensor(key);
            }
        } catch (RuntimeException e) {
            readingsUnavailable = true;
            host.log("Readings nicht verfügbar: " + e.getMessage());
        }
    }

    /** Text für die Readings-Zeile eines Filters (höchstens 512 Zeichen). */
    static String readingValue(Section sec) {
        if (sec.error != null) return sec.error;
        if (sec.items.isEmpty()) return "Keine Treffer";
        StringBuilder b = new StringBuilder();
        b.append(sec.items.size()).append(" Treffer");
        int shown = 0;
        for (String item : sec.items) {
            if (b.length() + 3 + item.length() > READING_LIMIT) break;
            b.append("\n• ").append(item);
            shown++;
        }
        if (shown < sec.items.size()) b.append("\n… und ").append(sec.items.size() - shown).append(" weitere");
        return b.toString();
    }

    // ---------------------------------------------------------------- Hilfen

    /** Wandelt das Template-Ergebnis (Liste oder Text) in eine saubere Namensliste. */
    static List<String> parseItems(Object result) {
        Set<String> out = new LinkedHashSet<String>();
        if (result instanceof List) {
            for (Object o : (List<?>) result) add(out, o);
        } else if (result instanceof String) {
            for (String part : ((String) result).split("[\\n|]")) add(out, part);
        } else if (result != null) {
            add(out, result);
        }
        return new ArrayList<String>(out);
    }

    private static void add(Set<String> out, Object o) {
        if (o == null || out.size() >= MAX_ITEMS) return;
        String s = String.valueOf(o).trim();
        if (!s.isEmpty()) out.add(s);
    }

    /** Ordnet das Template-Ergebnis den Filtern zu (oder einer einzigen Liste beim eigenen Template). */
    static List<Section> parseSections(Config c, Object result) {
        List<Section> out = new ArrayList<Section>();
        if (!c.customTemplate.isEmpty()) {
            out.add(new Section("", parseItems(result), null));
            return out;
        }
        List<?> lists = result instanceof List ? (List<?>) result : new ArrayList<Object>();
        for (int i = 0; i < c.rules.size(); i++) {
            Object one = i < lists.size() ? lists.get(i) : null;
            Rule r = c.rules.get(i);
            out.add(new Section(r.label, r.invalid ? new ArrayList<String>() : parseItems(one),
                    r.invalid ? "Ungültiger Suchbegriff" : null));
        }
        if (!c.fixed.isEmpty()) {
            Object fx = c.rules.size() < lists.size() ? lists.get(c.rules.size()) : null;
            Set<String> names = new LinkedHashSet<String>();
            if (fx instanceof List) {
                for (Object o : (List<?>) fx) {
                    if (!(o instanceof List) || ((List<?>) o).size() < 2) continue;
                    String id = String.valueOf(((List<?>) o).get(0));
                    String override = c.overrideFor(id);
                    add(names, override != null ? override : ((List<?>) o).get(1));
                }
            }
            out.add(new Section(c.fixedLabel, new ArrayList<String>(names), null, true));
        }
        return out;
    }

    private static String text(Map<String, Object> s, String key, String fallback, int max) {
        Object v = s == null ? null : s.get(key);
        if (!(v instanceof String)) return fallback;
        String t = (String) v;
        if (t.length() > max) t = t.substring(0, max);
        return t.trim().isEmpty() && !fallback.isEmpty() ? fallback : t;
    }

    private static String idPart(Map<String, Object> s, String key, String fallback, boolean allowEmpty) {
        Object v = s == null ? null : s.get(key);
        if (!(v instanceof String)) return fallback;
        String t = ((String) v).trim();
        if (t.isEmpty()) return allowEmpty ? "" : fallback;
        return ID_PART.matcher(t).matches() ? t : fallback;
    }

    /** Liefert das Regex-Muster, "" für leer oder null bei unzulässigen Zeichen. */
    private static String term(Map<String, Object> s, String key) {
        Object v = s == null ? null : s.get(key);
        if (!(v instanceof String) || ((String) v).trim().isEmpty()) return "";
        String raw = ((String) v).trim();
        if (!TERM.matcher(raw).matches()) return null;
        StringBuilder out = new StringBuilder();
        for (String part : raw.split(",")) {
            String t = part.trim();
            if (t.isEmpty()) continue;
            if (out.length() > 0) out.append('|');
            out.append(t);
        }
        return out.length() == 0 ? "" : "(?i)" + out;
    }

    private static int number(Map<String, Object> s, String key, int fallback, int min, int max) {
        Object v = s == null ? null : s.get(key);
        if (!(v instanceof Number)) return fallback;
        double d = ((Number) v).doubleValue();
        if (Double.isNaN(d) || Double.isInfinite(d)) return fallback;
        return (int) Math.max(min, Math.min(max, Math.round(d)));
    }

    private static String choice(Map<String, Object> s, String key, String fallback, String... options) {
        Object v = s == null ? null : s.get(key);
        if (v instanceof String) {
            for (String o : options) if (o.equals(v)) return o;
        }
        return fallback;
    }

    private static String color(Map<String, Object> s, String key, String fallback) {
        Object v = s == null ? null : s.get(key);
        return v instanceof String && COLOR.matcher((String) v).matches() ? (String) v : fallback;
    }
}
