import java.awt.Color;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

import org.openstreetmap.josm.data.Preferences;
import org.openstreetmap.josm.data.osm.Way;
import org.openstreetmap.josm.data.osm.UploadPolicy;
import org.openstreetmap.josm.data.osm.DownloadPolicy;
import org.openstreetmap.josm.data.preferences.JosmBaseDirectories;
import org.openstreetmap.josm.gui.mappaint.Cascade;
import org.openstreetmap.josm.gui.mappaint.MultiCascade;
import org.openstreetmap.josm.gui.mappaint.mapcss.MapCSSStyleSource;
import org.openstreetmap.josm.gui.mappaint.mapcss.Selector.GeneralSelector;
import org.openstreetmap.josm.spi.preferences.Config;
import org.openstreetmap.josm.io.OsmReader;

/** Run with a JDK and JOSM jar; see test/README.md. No user preferences are read or saved. */
public class StyleTest {
    private static MapCSSStyleSource style;
    private static MapCSSStyleSource baseStyle;
    private static int checks;
    private static final List<String> failures = new ArrayList<>();

    public static void main(String[] args) throws Exception {
        Preferences prefs = new Preferences();
        prefs.enableSaveOnPut(false);
        Config.setPreferencesInstance(prefs);
        Config.setBaseDirectoriesProvider(JosmBaseDirectories.getInstance());
        Path source = Path.of(args.length == 0 ? "MTB-Trailmap-JOSM-map-style.mapcss" : args[0]);
        style = new MapCSSStyleSource(Files.readString(source));
        style.loadStyleSource();
        eq("parse errors", List.of(), new ArrayList<>(style.getErrors()));
        eq("parse warnings", List.of(), new ArrayList<>(style.getWarnings()));
        if (args.length > 1) {
            baseStyle = new MapCSSStyleSource(Files.readString(Path.of(args[1])));
            baseStyle.loadStyleSource();
            eq("base style parse errors", List.of(), new ArrayList<>(baseStyle.getErrors()));
            eq("base style parse warnings", List.of(), new ArrayList<>(baseStyle.getWarnings()));
        }
        var defaults = new java.util.HashMap<>(style.settingValues);
        style.settingValues.replaceAll((k, v) -> true);

        String[] lineColours = {"#75df08", "#d8dc00", "#feb13e", "#ff4355", "#e410dd", "#9600c8", "#8101ad"};
        String[] textColours = {"#75e009", "#e3e800", "#feb13e", "#ff4454", "#f20bab", "#bf1cf5", "#8100ac"};
        for (int n = 0; n <= 6; n++) {
            for (String sign : new String[]{"", "+", "-"}) {
                String scale = n + sign;
                var mc = apply(18, "mtb:scale", scale);
                colour(scale + " casing", n == 0 && sign.equals("-") ? "#10c5a1" : lineColours[n], mc, "default", "casing-color");
                colour(scale + " dash gaps", n == 0 && sign.equals("-") ? "#10c5a1" : lineColours[n], mc, "default", "dashes-background-color");
                colour(scale + " label", n == 0 && sign.equals("-") ? "#50d6eb" : textColours[n], mc, "mtbscale_layer", "text-color");
                eq(scale + " label value", "S" + scale, mc.getCascade("mtbscale_layer").get("text"));
            }
        }
        for (String scale : new String[]{"10", "2foo", "1++", "7", "-1", "unknown"}) {
            colour("unknown scale " + scale, "#ffffff", apply(18, "mtb:scale", scale), "default", "casing-color");
        }

        // Width, casing, surface, uphill width/offset, access and obstacle width.
        Object[][] widths = {
            {null, 2, 2, 5, 6, 12, 6}, {"unknown", 2, 2, 5, 6, 12, 6},
            {"1,8", 2, 2, 5, 6, 12, 6}, {"1.8 ft", 2, 2, 5, 6, 12, 6},
            {"0.59", 2, 2, 4, 4, 10, 4}, {"0.6", 2, 2, 5, 6, 12, 6},
            {"0.89", 2, 2, 5, 6, 12, 6}, {"0.9", 3, 3, 6, 8, 12, 6},
            {"1.79", 3, 3, 6, 8, 12, 6}, {"1.8", 4, 4, 7, 10, 14, 9},
            {"1.81", 4, 4, 7, 10, 14, 9}, {"1.8 m", 4, 4, 7, 10, 14, 9},
            {"0.5 m", 2, 2, 4, 4, 10, 4}, {".5", 2, 2, 4, 4, 10, 4}
        };
        for (Object[] row : widths) {
            String w = (String) row[0];
            var mc = apply(20, "width", w, "surface", "dirt", "mtb:scale:uphill", "2", "access", "no", "obstacle", "mud");
            String[] layers = {"default", "default", "path_surface", "uphill_difficulty", "uphill_difficulty", "core_access", "obstacles"};
            String[] keys = {"width", "casing-width", "width", "width", "offset", "width", "width"};
            int[] columns = {1, 1, 2, 3, 4, 5, 6};
            for (int i = 0; i < layers.length; i++) {
                number("width=" + w + " " + layers[i] + "/" + keys[i], ((Number) row[columns[i]]).doubleValue(), mc, layers[i], keys[i]);
            }
        }
        eq("metre suffix once", "1.8 m", apply(20, "width", "1.8 m").getCascade("width_text").get("text"));
        eq("unknown width unchanged", "1,8", apply(20, "width", "1,8").getCascade("width_text").get("text"));

        for (String access : new String[]{"no", "private", "permissive"}) {
            for (String bicycle : new String[]{"yes", "designated", "official", "destination", "dismount"}) {
                var combined = apply(18, "access", access, "bicycle", bicycle);
                if (baseStyle == null) {
                    eq(access + "/" + bicycle + " has no generic restriction", false, combined.hasLayer("core_access"));
                } else {
                    // A base style can provide its own general-access indicator; preserve it.
                    Way way = new Way();
                    way.put("highway", "path"); way.put("access", access); way.put("bicycle", bicycle);
                    var inherited = new MultiCascade();
                    var range = GeneralSelector.fromLevel(18, 18);
                    baseStyle.apply(inherited, way, (range.getLower() + range.getUpper()) / 2, false);
                    eq(access + "/" + bicycle + " leaves base access styling intact",
                        inherited.getCascade("core_access").toString(), combined.getCascade("core_access").toString());
                }
            }
            var permissive = apply(18, "access", access, "bicycle", "permissive");
            dashes(access + "/permissive", new float[]{2, 15}, permissive);
            for (String bicycle : new String[]{"no", "private"}) {
                dashes(access + "/" + bicycle, new float[]{4, 4}, apply(18, "access", access, "bicycle", bicycle));
            }
            dashes(access + " without bicycle", access.equals("permissive") ? new float[]{2, 15} : new float[]{4, 4}, apply(18, "access", access));
        }
        for (String obstacle : new String[]{"mud", "vegetation"}) {
            var mc = apply(18, "bicycle", "no", "obstacle", obstacle);
            colour(obstacle + " keeps restriction", "#ff0000", mc, "core_access", "color");
            dashes(obstacle + " keeps restriction dashes", new float[]{4, 4}, mc);
            colour(obstacle + " separately", obstacle.equals("mud") ? "#0071ff" : "#008300", mc, "obstacles", "color");
        }

        for (int zoom : new int[]{18, 19, 20, 21}) {
            var mc = apply(zoom, "mtb:scale:uphill", "2");
            eq("uphill alone z" + zoom, "↑ S2", mc.getCascade("uphill_difficulty").get("text"));
            mc = apply(zoom, "mtb:scale", "1", "mtb:scale:uphill", "2", "surface", "dirt", "width", "1.2", "trail_visibility", "good", "smoothness", "bad");
            String[] labels = {"surface_text", "width_text", "mtbscale_layer", "uphill_difficulty", "trail_visibility_text", "smoothness_text"};
            for (int i = 0; i < labels.length; i++) {
                for (int j = i + 1; j < labels.length; j++) {
                    Cascade a = mc.getCascade(labels[i]), b = mc.getCascade(labels[j]);
                    double gap = Math.abs(a.get("text-offset", 0.0, Double.class) - b.get("text-offset", 0.0, Double.class));
                    double needed = (a.get("font-size", 0.0, Double.class) + b.get("font-size", 0.0, Double.class)) / 2 + 2;
                    eq("label spacing z" + zoom + " " + labels[i] + "/" + labels[j], true, gap >= needed);
                }
            }
        }
        style.settingValues.put("mtb_uphill_display", false);
        var mc = apply(18, "mtb:scale:uphill", "2");
        eq("uphill text independent of line toggle", "↑ S2", mc.getCascade("uphill_difficulty").get("text"));
        eq("uphill line off", null, mc.getCascade("uphill_difficulty").get("width"));
        style.settingValues.put("mtb_uphill_display_text", false);
        eq("uphill text off", false, apply(18, "mtb:scale:uphill", "2").hasLayer("uphill_difficulty"));
        style.settingValues.clear();
        style.settingValues.putAll(defaults);
        mc = apply(18, "mtb:scale", "1+", "mtb:scale:uphill", "2");
        colour("default settings still colour scale", "#d8dc00", mc, "default", "casing-color");
        eq("default uphill label", "↑ S2", mc.getCascade("uphill_difficulty").get("text"));

        eq("mapping QA is off by default", false, defaults.get("mapping_qa_display"));
        eq("default missing tags have no QA overlay", false, apply(18).hasLayer("qa_missing"));
        eq("default fixme has no QA overlay", false, apply(18, "fixme", "survey").hasLayer("qa_fixme"));
        style.settingValues.put("mapping_qa_display", true);
        String[] missing = {
            "mtb:scale, surface, trail_visibility", "surface, trail_visibility",
            "mtb:scale, trail_visibility", "trail_visibility", "mtb:scale, surface",
            "surface", "mtb:scale", ""
        };
        for (String highway : new String[]{"path", "track"}) {
            for (int mask = 0; mask < 8; mask++) {
                mc = apply(18, "highway", highway, "mtb:scale", (mask & 1) != 0 ? "1" : null,
                    "surface", (mask & 2) != 0 ? "dirt" : null,
                    "trail_visibility", (mask & 4) != 0 ? "good" : null);
                String context = highway + " presence=" + mask;
                eq(context + " highlighted only when incomplete", mask != 7, mc.hasLayer("qa_missing"));
                eq(context + " missing label", mask == 7 ? null : "Survey: " + missing[mask], mc.getCascade("qa_missing_text").get("text"));
                if (mask != 7) colour(context + " QA colour", "#9c27b0", mc, "qa_missing", "color");
            }
        }
        for (String highway : new String[]{"footway", "cycleway", "residential", "pathology", "abandoned:path"}) {
            eq("missing QA excludes " + highway, false, apply(18, "highway", highway).hasLayer("qa_missing"));
        }
        for (String key : new String[]{"fixme", "fixme:surface", "fixme:mtb:scale", "FIXME"}) {
            mc = apply(18, "highway", "residential", key, "survey");
            colour(key + " separate marker", "#c26700", mc, "qa_fixme", "color");
            eq(key + " label", "FIXME", mc.getCascade("qa_fixme_text").get("text"));
            eq(key + " no unrelated missing label", false, mc.hasLayer("qa_missing"));
        }
        for (String key : new String[]{"fixmefoo", "notfixme"}) {
            eq(key + " is not a fixme key", false, apply(18, key, "survey").hasLayer("qa_fixme"));
        }
        mc = apply(18, "highway", null, "fixme", "survey");
        eq("untagged way fixme label", "FIXME", mc.getCascade("qa_fixme_text").get("text"));
        if (baseStyle == null) number("fixme width without a base line", 14.0, mc, "qa_fixme", "width");
        eq("QA hints do not validate tag values", false,
            apply(18, "mtb:scale", "unknown", "surface", "unknown", "trail_visibility", "unknown").hasLayer("qa_missing"));
        for (int zoom : new int[]{14, 15, 17, 18, 19, 20, 21}) {
            mc = apply(zoom, "fixme", "survey", "mtb:scale", "1+", "width", "1.8", "bicycle", "no", "obstacle", "mud");
            eq("missing highlight zoom " + zoom, zoom >= 15, mc.hasLayer("qa_missing"));
            eq("fixme highlight zoom " + zoom, zoom >= 15, mc.hasLayer("qa_fixme"));
            eq("missing text zoom " + zoom, zoom >= 18 ? "Survey: surface, trail_visibility" : null, mc.getCascade("qa_missing_text").get("text"));
            eq("fixme text zoom " + zoom, zoom >= 18 ? "FIXME" : null, mc.getCascade("qa_fixme_text").get("text"));
            colour("QA keeps MTB colour z" + zoom, "#d8dc00", mc, "default", "casing-color");
            colour("QA keeps access z" + zoom, "#ff0000", mc, "core_access", "color");
            colour("QA keeps obstacle z" + zoom, "#0071ff", mc, "obstacles", "color");
            if (zoom >= 18) {
                number("QA missing underlay stays behind trail", -20.0, mc, "qa_missing", "z-index");
                number("QA fixme underlay stays behind trail", -15.0, mc, "qa_fixme", "z-index");
                String[] labels = {"mtbscale_layer", "width_text", "qa_missing_text", "qa_fixme_text"};
                // Enable width text to check the new labels against the lowest existing band.
                style.settingValues.put("width_text_display", true);
                mc = apply(zoom, "fixme", "survey", "mtb:scale", "1", "width", "1.8");
                for (int i = 0; i < labels.length; i++) {
                    for (int j = i + 1; j < labels.length; j++) {
                        Cascade a = mc.getCascade(labels[i]), b = mc.getCascade(labels[j]);
                        double gap = Math.abs(a.get("text-offset", 0.0, Double.class) - b.get("text-offset", 0.0, Double.class));
                        double needed = (a.get("font-size", 0.0, Double.class) + b.get("font-size", 0.0, Double.class)) / 2 + 2;
                        eq("QA label spacing z" + zoom + " " + labels[i] + "/" + labels[j], true, gap >= needed);
                    }
                }
            }
        }
        style.settingValues.put("mapping_qa_display", false);
        mc = apply(18, "fixme", "survey");
        for (String layer : new String[]{"qa_missing", "qa_missing_text", "qa_fixme", "qa_fixme_text"}) {
            eq("QA off removes " + layer, false, mc.hasLayer(layer));
        }
        style.settingValues.clear();
        style.settingValues.putAll(defaults);

        try (var input = Files.newInputStream(Path.of("test/sample_trails.osm"))) {
            var data = OsmReader.parseDataSet(input, null);
            eq("synthetic data upload disabled", UploadPolicy.BLOCKED, data.getUploadPolicy());
            eq("synthetic data download disabled", DownloadPolicy.BLOCKED, data.getDownloadPolicy());
            eq("sample way count", 68, data.getWays().size());
            eq("sample node count", 145, data.getNodes().size());
            style.settingValues.put("mapping_qa_display", true);
            for (Way way : data.getWays()) {
                eq("complete sample geometry " + way.get("ref"), false, way.hasIncompleteNodes());
                var sample = new MultiCascade();
                style.apply(sample, way, 1, false);
                String ref = way.get("ref");
                if (List.of("Q08", "Q16", "Q17", "Q18", "Q19", "Q21", "Q22", "Q23", "Q24").contains(ref)) {
                    eq(ref + " no missing-tag hint", false, sample.hasLayer("qa_missing"));
                }
                if (List.of("Q17", "Q18", "Q19", "Q20", "Q21").contains(ref)) {
                    eq(ref + " fixme hint", true, sample.hasLayer("qa_fixme"));
                }
            }
            eq("no sample evaluation errors", List.of(), new ArrayList<>(style.getErrors()));
        }

        failures.stream().limit(20).forEach(System.err::println);
        System.out.println(checks + " checks, " + failures.size() + " failures");
        if (!failures.isEmpty()) throw new AssertionError("MapCSS regressions");
    }

    private static MultiCascade apply(int zoom, String... tags) {
        Way way = new Way();
        way.put("highway", "path");
        for (int i = 0; i < tags.length; i += 2) way.put(tags[i], tags[i + 1]);
        MultiCascade mc = new MultiCascade();
        var range = GeneralSelector.fromLevel(zoom, zoom);
        double scale = (range.getLower() + range.getUpper()) / 2;
        if (baseStyle != null) baseStyle.apply(mc, way, scale, false);
        style.apply(mc, way, scale, false);
        return mc;
    }

    private static void colour(String label, String expected, MultiCascade mc, String layer, String key) {
        eq(label, Color.decode(expected), mc.getCascade(layer).get(key, null, Color.class));
    }

    private static void number(String label, double expected, MultiCascade mc, String layer, String key) {
        eq(label, expected, mc.getCascade(layer).get(key, null, Double.class));
    }

    private static void dashes(String label, float[] expected, MultiCascade mc) {
        eq(label + " dashes", Arrays.toString(expected), Arrays.toString(mc.getCascade("core_access").get("dashes", null, float[].class)));
    }

    private static void eq(String label, Object expected, Object actual) {
        checks++;
        if (!Objects.equals(expected, actual)) failures.add(label + ": expected " + expected + ", got " + actual);
    }
}
