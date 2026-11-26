package org.example;


import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.openqa.selenium.*;
import org.openqa.selenium.chrome.*;
import org.openqa.selenium.support.ui.WebDriverWait;
import java.time.Duration;
import java.util.*;

public class Main {

    public static void main(String[] args) throws Exception {
        String url = args.length > 0 ? args[0] : "https://selectorshub.com/";
        String output = args.length > 1 ? args[1] : "xpaths.xlsx";

        ChromeOptions opts = new ChromeOptions();
        opts.addArguments("--headless=new", "--window-size=1920,1080");
        WebDriver driver = new ChromeDriver(opts);

        try {
            driver.get(url);
            new WebDriverWait(driver, Duration.ofSeconds(15)).until(d ->
                    "complete".equals(((JavascriptExecutor) d).executeScript("return document.readyState")));

            Document dom = Jsoup.parse(driver.getPageSource());
            List<ElementInfo> infos = new ArrayList<>();

            String selector = "input, button, a, select, textarea, label, img, h1, h2, h3, h4, [role=button]";
            for (Element el : dom.select(selector)) {
                List<ElementInfo.Cand> cands = new ArrayList<>();
                for (Map.Entry<String, String> e : XPathGenerator.generate(el).entrySet()) {
                    int matches;
                    try {
                        matches = driver.findElements(By.xpath(e.getValue())).size();
                    } catch (InvalidSelectorException ex) {
                        matches = -1;
                    }
                    cands.add(new ElementInfo.Cand(e.getKey(), e.getValue(), matches));
                }
                infos.add(new ElementInfo(describe(el), LlmAdvisor.cleanHtml(el), cands));
            }

// ---- LLM layer ----
            Map<Integer, LlmAdvisor.Decision> decisions = new HashMap<>();
            try {
                decisions = new LlmAdvisor().advise(infos);
            } catch (Exception ex) {
                System.err.println("LLM unavailable, using rule-based fallback: " + ex.getMessage());
            }

// ---- Build Excel rows ----
            List<ExcelWriter.Row> rows = new ArrayList<>();
            for (int i = 0; i < infos.size(); i++) {
                ElementInfo info = infos.get(i);
                List<ElementInfo.Cand> unique = info.unique();

                ElementInfo.Cand best = null;
                String name = "", reason = "";
                LlmAdvisor.Decision d = decisions.get(i);
                if (!unique.isEmpty()) {
                    if (d != null) {
                        best = unique.get(d.choice());
                        name = d.name();
                        reason = d.reason();
                    } else {
                        best = fallbackPick(unique);
                        reason = "rule-based fallback";
                    }
                }

                for (ElementInfo.Cand c : info.all()) {
                    boolean isBest = c == best;
                    rows.add(new ExcelWriter.Row(info.label(), c.strategy(), c.xpath(), c.matches(),
                            isBest ? "BEST" : "", isBest ? name : "", isBest ? reason : ""));
                }
            }

            ExcelWriter.write(rows, output);
            System.out.println("Done. " + rows.size() + " XPaths written to " + output
                    + " (" + decisions.size() + " elements decided by LLM)");
        } finally {
            driver.quit();
        }
    }

    private static String describe(Element el) {
        String hint = firstNonEmpty(el.id(), el.attr("name"), el.attr("placeholder"),
                el.attr("aria-label"), el.ownText().trim());
        if (hint.length() > 40) hint = hint.substring(0, 40);
        return el.tagName() + (hint.isEmpty() ? "" : " [" + hint + "]");
    }

    private static String firstNonEmpty(String... vals) {
        for (String v : vals) if (v != null && !v.isBlank()) return v;
        return "";
    }
    /** Used when the LLM fails: first unique XPath that isn't an absolute path. */
    private static ElementInfo.Cand fallbackPick(List<ElementInfo.Cand> unique) {
        return unique.stream()
                .filter(c -> !c.strategy().equals("Absolute path"))
                .findFirst()
                .orElse(unique.get(0));
    }
    private void sm(){
    }
}