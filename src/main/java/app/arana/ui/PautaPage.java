package app.arana.ui;

import java.util.List;

import app.arana.AppInfo;
import app.arana.PautaConformance;
import app.arana.PautaConformance.Conformance;
import app.arana.PautaConformance.Entry;
import app.arana.PautaConformance.Kind;

/**
 * {@code docs/pauta.md}: Arana's Pauta conformance page, generated from {@code pauta.json} (PAUTA-14) so it cannot
 * list a different set than the app. It stands in for the website page PAUTA-13 asks for until Arana has a
 * website; the README's badge links it. {@code PautaConformanceTest} regenerates it with {@code -Dpauta.write=true}.
 */
public final class PautaPage {

    private PautaPage() {}

    public static String markdown(List<Entry> all) {
        Conformance conformance = PautaConformance.of(all);
        var md = new StringBuilder();
        md.append("# Pauta conformance\n\n")
                .append("<!-- Generated from src/main/resources/com/arana/pauta.json by PautaConformanceTest "
                        + "(mvn test -Dpauta.write=true). Do not edit by hand. -->\n\n")
                .append(AppInfo.NAME)
                .append(conformance == Conformance.PARTIAL ? " works toward " : " is built to ")
                .append("[Pauta ")
                .append(AppInfo.PAUTA_EDITION)
                .append("](")
                .append(AppInfo.pautaUrl())
                .append("), the adl desktop apps guidelines. Its conformance is **")
                .append(conformance.english())
                .append("**: ")
                .append(PautaWindow.meaning(conformance, all))
                .append("\n\n");
        String counts = PautaWindow.counts(all);
        if (!counts.isEmpty()) {
            md.append(counts).append(".\n");
        }
        if (all.isEmpty()) {
            md.append('\n').append(PautaWindow.none()).append('\n');
        }
        md.append("\nEvery rule Arana does not meet yet is listed below, as the app's Pauta window lists it "
                + "(Help → Pauta Conformance). The pending ones are tracked in their linked issue.\n");
        Kind group = null;
        for (Entry e : PautaConformance.sorted(all)) {
            if (e.kind() != group) {
                group = e.kind();
                md.append("\n## ")
                        .append(PautaWindow.kindName(group))
                        .append("\n\n")
                        .append("| Rule | Level | What is different | Link |\n|---|---|---|---|\n");
            }
            md.append("| [")
                    .append(e.rule())
                    .append("](")
                    .append(e.url())
                    .append(") | ")
                    .append(e.level())
                    .append(" | ")
                    .append(e.reason().replace("|", "\\|"))
                    .append(" | ")
                    .append(e.link() == null ? "" : "[" + PautaWindow.linkText(e.link()) + "](" + e.link() + ")")
                    .append(" |\n");
        }
        return md.toString();
    }
}
