package org.example;
import org.jsoup.nodes.Element;
import java.util.*;

public class XPathGenerator {

    private static final List<String> ATTRS =
            List.of("id", "name", "placeholder", "data-test", "data-testid",
                    "aria-label", "title", "type", "href", "alt", "value");

    public static Map<String, String> generate(Element el) {
        Map<String, String> result = new LinkedHashMap<>();
        String tag = el.tagName();

        // 1. Single-attribute XPaths
        for (String attr : ATTRS) {
            String val = el.attr(attr).trim();
            if (!val.isEmpty() && val.length() < 80) {
                result.put("By @" + attr, "//" + tag + "[@" + attr + "=" + lit(val) + "]");
            }
        }

        // 2. Class-based
        String cls = el.attr("class").trim();
        if (!cls.isEmpty()) {
            result.put("By class", "//" + tag + "[@class=" + lit(cls) + "]");
            String first = cls.split("\\s+")[0];
            result.put("By contains(class)", "//" + tag + "[contains(@class," + lit(first) + ")]");
        }

        // 3. Text-based
        String text = el.ownText().trim();
        if (!text.isEmpty() && text.length() < 60) {
            result.put("By exact text", "//" + tag + "[normalize-space()=" + lit(text) + "]");
            result.put("By contains(text)", "//" + tag + "[contains(normalize-space()," + lit(text) + ")]");
        }

        // 4. Multi-attribute (type + name / id + class)
        String type = el.attr("type"), name = el.attr("name");
        if (!type.isEmpty() && !name.isEmpty()) {
            result.put("By type+name",
                    "//" + tag + "[@type=" + lit(type) + " and @name=" + lit(name) + "]");
        }

        // 5. Label-based (form fields)
        String id = el.id();
        if (!id.isEmpty()) {
            Element label = el.ownerDocument().selectFirst("label[for=" + id + "]");
            if (label != null && !label.text().isBlank()) {
                result.put("By label",
                        "//label[normalize-space()=" + lit(label.text().trim()) + "]/following::" + tag + "[1]");
            }
        }

        // 6. Absolute path (last resort)
        result.put("Absolute path", absolutePath(el));
        return result;
    }

    private static String absolutePath(Element el) {
        StringBuilder sb = new StringBuilder();
        for (Element e = el; e != null && !e.tagName().equals("#root"); e = e.parent()) {
            int idx = 1;
            for (Element s = e.previousElementSibling(); s != null; s = s.previousElementSibling()) {
                if (s.tagName().equals(e.tagName())) idx++;
            }
            sb.insert(0, "/" + e.tagName() + "[" + idx + "]");
        }
        return sb.toString();
    }

    // Safely quote a value for XPath
    private static String lit(String v) {
        if (!v.contains("'")) return "'" + v + "'";
        if (!v.contains("\"")) return "\"" + v + "\"";
        StringBuilder sb = new StringBuilder("concat(");
        String[] parts = v.split("'", -1);
        for (int i = 0; i < parts.length; i++) {
            if (i > 0) sb.append(",\"'\",");
            sb.append("'").append(parts[i]).append("'");
        }
        return sb.append(")").toString();
    }
}