package app.arana.doc;

import java.util.ArrayList;
import java.util.List;

import com.editora.http.HttpFile;
import com.editora.http.HttpLayout;
import org.jspecify.annotations.Nullable;

/**
 * Lays out an edited file again from the sections the edit touched only (PERF-01, PERF-08): the rest keeps its
 * layouts, its lines moved by the edit's size. Pure; {@code RelayoutTest} checks it against a whole-file layout on
 * random edits of Editora's sample files.
 *
 * <p>A section is parsed on its own the same as in its file, with one exception the engine has: each request carries
 * every variable declared above it ({@code @x = 1} at the top of the file or in an earlier request's prelude), later
 * declarations appended. So the touched sections' own variables come after the ones above them, and every request
 * below gets the touched sections' new variables in place of their old ones.
 */
final class Relayout {

    private Relayout() {}

    /** The sections an edit touches: {@code a} to {@code b}, lines {@code [start, end)} of the old text. */
    record Plan(int a, int b, int start, int end) {}

    /** A request after the region, so the engine says which variables the region declares (its own: none). */
    private static final String SENTINEL = "###\nGET http://relayout.invalid/";

    /**
     * Which sections lines {@code [from, to)} of the old text, {@code oldCount} lines long, fall in; null when the
     * layouts aren't the contiguous shape a local layout relies on (then the caller lays out the whole file).
     */
    static @Nullable Plan plan(List<HttpLayout.Layout> old, int from, int to, int oldCount) {
        if (old.isEmpty()) {
            return null;
        }
        int last = old.size() - 1;
        for (int k = 1; k <= last; k++) {
            if (old.get(k).separator() != old.get(k - 1).sectionEnd()) {
                return null;
            }
        }
        int a = sectionAt(old, from);
        int b = to > from ? sectionAt(old, to - 1) : a;
        if (a > 0 && from == start(old, a)) {
            a--; // lines put in front of a ### belong to the section above it
        }
        b = Math.max(a, b);
        int end = b == last
                ? Math.max(oldCount, old.get(b).sectionEnd())
                : old.get(b).sectionEnd();
        return new Plan(a, b, start(old, a), end);
    }

    /**
     * The layouts once the plan's lines, {@code oldRegion} before the edit, are lines {@code [plan.start, plan.end +
     * delta)} of {@code lines}; null when the edit can't be laid out locally.
     */
    static @Nullable List<HttpLayout.Layout> splice(
            List<HttpLayout.Layout> old, Plan plan, List<String> oldRegion, List<String> lines, int delta) {
        int regionEndNew = plan.end() + delta;
        if (regionEndNew < plan.start() || regionEndNew > lines.size()) {
            return null;
        }
        List<HttpLayout.Layout> before = withSentinel(oldRegion);
        List<HttpLayout.Layout> after = withSentinel(lines.subList(plan.start(), regionEndNew));
        List<HttpLayout.Layout> region = after.subList(0, after.size() - 1);
        int a = plan.a();
        int b = plan.b();
        if (a > 0) {
            boolean empty = regionEndNew == plan.start();
            if (!empty && (region.isEmpty() || region.getFirst().separator() != 0)) {
                return null; // the edit took the ### away: the lines join the section above
            }
            if (before.size() < 2 || before.getFirst().separator() != 0) {
                return null;
            }
        }
        // The variables declared above the region: section a's, less the ones it declares itself.
        List<String[]> aVars = old.get(a).request().variables();
        int ownA =
                a == 0 ? aVars.size() : before.getFirst().request().variables().size();
        if (ownA > aVars.size()) {
            return null;
        }
        List<String[]> above = aVars.subList(0, aVars.size() - ownA);
        // What the region declared before the edit, and what it declares now: the sections below see the new.
        int oldBelowPrefix =
                above.size() + before.getLast().request().variables().size();
        List<String[]> endVars = concat(above, after.getLast().request().variables());

        List<HttpLayout.Layout> out = new ArrayList<>(old.size() - (b - a + 1) + region.size());
        out.addAll(old.subList(0, a));
        for (HttpLayout.Layout r : region) {
            out.add(shifted(r, plan.start(), concat(above, r.request().variables())));
        }
        for (int j = b + 1; j < old.size(); j++) {
            HttpLayout.Layout l = old.get(j);
            List<String[]> vars = l.request().variables();
            if (vars.size() < oldBelowPrefix) {
                return null;
            }
            out.add(shifted(l, delta, concat(endVars, vars.subList(oldBelowPrefix, vars.size()))));
        }
        return List.copyOf(out);
    }

    /** {@code lines} laid out on their own, with the sentinel request after them as the last layout. */
    private static List<HttpLayout.Layout> withSentinel(List<String> lines) {
        String text = lines.isEmpty() ? SENTINEL : String.join("\n", lines) + "\n" + SENTINEL;
        return HttpLayout.of(text);
    }

    /** Where section {@code k} starts: line 0 for the first (its file-level lines with it), else its ###. */
    private static int start(List<HttpLayout.Layout> old, int k) {
        return k == 0 ? 0 : old.get(k - 1).sectionEnd();
    }

    /** The section line {@code line} falls in; past the end, the last. */
    private static int sectionAt(List<HttpLayout.Layout> old, int line) {
        for (int k = old.size() - 1; k > 0; k--) {
            if (line >= start(old, k)) {
                return k;
            }
        }
        return 0;
    }

    private static List<String[]> concat(List<String[]> a, List<String[]> b) {
        if (a.isEmpty()) {
            return b;
        }
        if (b.isEmpty()) {
            return a;
        }
        List<String[]> out = new ArrayList<>(a.size() + b.size());
        out.addAll(a);
        out.addAll(b);
        return List.copyOf(out);
    }

    /** {@code l} moved {@code by} lines, with {@code vars}; itself when nothing changes. */
    static HttpLayout.Layout shifted(HttpLayout.Layout l, int by, List<String[]> vars) {
        HttpFile.Request r = l.request();
        if (by == 0 && vars == r.variables()) {
            return l;
        }
        List<HttpFile.Handler> scripts = r.preScripts();
        if (by != 0 && !scripts.isEmpty()) {
            List<HttpFile.Handler> moved = new ArrayList<>(scripts.size());
            for (HttpFile.Handler h : scripts) {
                moved.add(new HttpFile.Handler(h.source(), h.path(), at(h.line(), by), h.column(), h.closed()));
            }
            scripts = List.copyOf(moved);
        }
        var request = new HttpFile.Request(
                at(r.startLine(), by),
                at(r.endLine(), by),
                r.method(),
                r.url(),
                r.name(),
                r.directives(),
                r.block(),
                vars,
                at(r.sectionStart(), by),
                at(r.sectionEnd(), by),
                r.warnings(),
                scripts);
        return new HttpLayout.Layout(
                request,
                at(l.separator(), by),
                at(l.preludeStart(), by),
                at(l.requestLine(), by),
                at(l.urlEnd(), by),
                at(l.headersEnd(), by),
                at(l.bodyStart(), by),
                at(l.bodyEnd(), by),
                at(l.trailerStart(), by),
                at(l.endLine(), by),
                at(l.sectionEnd(), by));
    }

    /** A line number moved; -1, "none", stays. */
    private static int at(int line, int by) {
        return line < 0 ? line : line + by;
    }
}
