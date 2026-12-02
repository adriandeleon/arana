package app.arana.doc;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

import com.editora.http.GraphQl;
import com.editora.http.HttpFile;
import com.editora.http.HttpLayout;
import org.jspecify.annotations.Nullable;

/**
 * The editable parts of one request, read from and written back to its lines in the file: the request line
 * (method, URL, HTTP version), the headers and the body. Lines [{@code requestLine}, {@code bodyEnd}) are all
 * this touches; the prelude above and the handlers below stay as written.
 *
 * <p>Conventions that keep the file meaningful to Editora: a switched-off header is written as a comment,
 * {@code # Name: value} (Editora skips comments among headers), and a non-header comment there is kept as is.
 */
public final class RequestForm {

    /** One header row. {@code enabled == false} is the {@code # Name: value} comment form. */
    public static final class Header {
        public boolean enabled = true;
        public String name = "";
        public String value = "";

        public Header() {}

        public Header(boolean enabled, String name, String value) {
            this.enabled = enabled;
            this.name = name;
            this.value = value;
        }

        public boolean isBlank() {
            return name.isBlank() && value.isBlank();
        }
    }

    /** One query parameter, as typed in the URL ({@code {{vars}}} and escapes left alone). */
    public record Param(String key, @Nullable String value) {}

    private static final Pattern TOKEN = Pattern.compile("[!#$%&'*+.^_`|~0-9A-Za-z-]+");
    private static final Pattern METHOD = Pattern.compile("[A-Za-z]+");
    private static final Pattern VERSION = Pattern.compile("HTTP/(1\\.1|2|2 \\(Prior Knowledge\\))");

    public String method = "GET";
    public String url = "";
    public String version = "";
    public final List<Header> headers = new ArrayList<>();
    /** Comment lines among the headers that are not switched-off headers; written back after the headers. */
    public final List<String> otherHeaderLines = new ArrayList<>();

    public String body = "";
    /** Whether handlers or redirects follow (then the block keeps a blank line before them). */
    public boolean hasTrailer;

    public static RequestForm read(HttpDocument doc, HttpLayout.Layout l) {
        List<String> lines = doc.lines();
        var form = new RequestForm();

        var target = new StringBuilder(lines.get(l.requestLine()).strip());
        for (int i = l.requestLine() + 1; i < l.urlEnd(); i++) {
            target.append(lines.get(i).strip());
        }
        form.readRequestLine(target.toString());

        for (int i = l.urlEnd(); i < l.headersEnd(); i++) {
            String raw = lines.get(i);
            String t = raw.strip();
            if (t.isEmpty()) {
                continue;
            }
            if (t.startsWith("#") || t.startsWith("//")) {
                String inner = t.startsWith("//")
                        ? t.substring(2).strip()
                        : t.substring(1).strip();
                Header off = headerOf(inner);
                if (off != null && !inner.startsWith("@")) {
                    off.enabled = false;
                    form.headers.add(off);
                } else {
                    form.otherHeaderLines.add(raw);
                }
                continue;
            }
            Header h = headerOf(t);
            if (h != null) {
                form.headers.add(h);
            } else if (Character.isWhitespace(raw.charAt(0)) && !form.headers.isEmpty()) {
                Header prev = form.headers.getLast();
                prev.value = prev.value.isEmpty() ? t : prev.value + " " + t; // a folded header value
            } else {
                form.otherHeaderLines.add(raw); // malformed: Editora warns about it; keep it where the user can see
            }
        }

        if (l.bodyStart() < l.bodyEnd()) {
            List<String> body = new ArrayList<>(lines.subList(l.bodyStart(), l.bodyEnd()));
            while (!body.isEmpty() && body.getLast().isBlank()) {
                body.removeLast();
            }
            form.body = String.join("\n", body);
        }
        form.hasTrailer = l.trailerStart() <= l.endLine();
        return form;
    }

    private void readRequestLine(String line) {
        String rest = line.strip();
        int sp = rest.indexOf(' ');
        if (sp > 0 && METHOD.matcher(rest.substring(0, sp)).matches()) {
            method = rest.substring(0, sp).toUpperCase();
            rest = rest.substring(sp + 1).strip();
        } else {
            method = "GET";
        }
        var v = Pattern.compile("\\s+(" + VERSION.pattern() + ")$").matcher(rest);
        if (v.find()) {
            version = v.group(1);
            rest = rest.substring(0, v.start()).strip();
        }
        url = rest;
    }

    private static @Nullable Header headerOf(String t) {
        int colon = t.indexOf(':');
        if (colon <= 0) {
            return null;
        }
        String name = t.substring(0, colon).strip();
        if (!TOKEN.matcher(name).matches()) {
            return null;
        }
        return new Header(true, name, t.substring(colon + 1).strip());
    }

    /** The lines this form stands for, to replace [{@code requestLine}, {@code bodyEnd}). */
    public List<String> render() {
        List<String> out = new ArrayList<>();
        String line = method.strip().isEmpty() ? "GET" : method.strip().toUpperCase();
        line += " " + url.strip();
        if (!version.isBlank()) {
            line += " " + version.strip();
        }
        out.add(line);
        for (Header h : headers) {
            if (h.isBlank()) {
                continue;
            }
            String text = h.name.strip() + ": " + h.value.strip();
            out.add(h.enabled ? text : "# " + text);
        }
        out.addAll(otherHeaderLines);
        String b = body.stripTrailing();
        if (!b.isEmpty()) {
            out.add("");
            out.addAll(Sections.splitLines(b));
        }
        if (hasTrailer) {
            out.add("");
        }
        return out;
    }

    /** Writes this form over request {@code l}'s lines in {@code doc}. */
    public void writeTo(HttpDocument doc, HttpLayout.Layout l) {
        doc.replaceLines(l.requestLine(), l.bodyEnd(), render());
    }

    // ------------------------------------------------------------------------------------------------ graphql

    /** Whether this is a GraphQL request ({@code GRAPHQL <url>}): its body is the query, then its variables. */
    public boolean isGraphQl() {
        return GraphQl.is(method);
    }

    /** A GraphQL body's two parts; {@code variables} is empty when there are none. */
    public record GraphQlBody(String query, String variables) {}

    /** The query and the variables of the body, split as the engine splits them when it sends the request. */
    public GraphQlBody graphQl() {
        GraphQl.Split s = GraphQl.split(body);
        return new GraphQlBody(s.query(), s.variables() == null ? "" : s.variables());
    }

    /** Sets the body to {@code query}, then a blank line and {@code variables} when there are any. */
    public void setGraphQl(String query, String variables) {
        String q = query.stripTrailing();
        String v = variables.strip();
        body = v.isEmpty() ? q : q + "\n\n" + v;
    }

    // ------------------------------------------------------------------------------------------------- params

    public String baseUrl() {
        int q = url.indexOf('?');
        return q < 0 ? url : url.substring(0, q);
    }

    public List<Param> params() {
        int q = url.indexOf('?');
        List<Param> out = new ArrayList<>();
        if (q < 0) {
            return out;
        }
        String query = url.substring(q + 1);
        int hash = query.indexOf('#');
        if (hash >= 0) {
            query = query.substring(0, hash);
        }
        if (query.isEmpty()) {
            return out;
        }
        for (String part : query.split("&", -1)) {
            int eq = part.indexOf('=');
            out.add(eq < 0 ? new Param(part, null) : new Param(part.substring(0, eq), part.substring(eq + 1)));
        }
        return out;
    }

    public void setParams(List<Param> params) {
        var sb = new StringBuilder(baseUrl());
        String sep = "?";
        for (Param p : params) {
            if (p.key().isEmpty() && (p.value() == null || p.value().isEmpty())) {
                continue;
            }
            sb.append(sep).append(p.key());
            if (p.value() != null) {
                sb.append('=').append(p.value());
            }
            sep = "&";
        }
        url = sb.toString();
    }

    // --------------------------------------------------------------------------------------------------- auth

    public enum AuthKind {
        NONE("No auth"),
        BEARER("Bearer token"),
        BASIC("Basic"),
        DIGEST("Digest"),
        OTHER("Custom");

        private final String label;

        AuthKind(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    public record Auth(AuthKind kind, String user, String secret) {}

    /** The enabled {@code Authorization} header, read as Editora reads it ({@code Basic user pass}, etc.). */
    public Auth auth() {
        for (Header h : headers) {
            if (!h.enabled || !h.name.equalsIgnoreCase("Authorization")) {
                continue;
            }
            String v = h.value.strip();
            int sp = v.indexOf(' ');
            String scheme = sp < 0 ? v : v.substring(0, sp);
            String rest = sp < 0 ? "" : v.substring(sp + 1).strip();
            if (scheme.equalsIgnoreCase("Bearer")) {
                return new Auth(AuthKind.BEARER, "", rest);
            }
            if (scheme.equalsIgnoreCase("Basic") || scheme.equalsIgnoreCase("Digest")) {
                AuthKind kind = scheme.equalsIgnoreCase("Basic") ? AuthKind.BASIC : AuthKind.DIGEST;
                int split = indexOfWhitespace(rest);
                if (split > 0) {
                    return new Auth(
                            kind,
                            rest.substring(0, split),
                            rest.substring(split).strip());
                }
                int colon = rest.indexOf(':');
                if (colon > 0) {
                    return new Auth(kind, rest.substring(0, colon), rest.substring(colon + 1));
                }
                return new Auth(AuthKind.OTHER, "", v);
            }
            return new Auth(AuthKind.OTHER, "", v);
        }
        return new Auth(AuthKind.NONE, "", "");
    }

    /** Writes {@code auth} as the {@code Authorization} header (replacing the enabled one, or removing it). */
    public void setAuth(Auth auth) {
        Header existing = null;
        for (Header h : headers) {
            if (h.enabled && h.name.equalsIgnoreCase("Authorization")) {
                existing = h;
                break;
            }
        }
        String value = switch (auth.kind()) {
            case NONE -> null;
            case BEARER -> "Bearer " + auth.secret().strip();
            case BASIC -> "Basic " + auth.user().strip() + " " + auth.secret();
            case DIGEST -> "Digest " + auth.user().strip() + " " + auth.secret();
            case OTHER -> auth.secret().strip();
        };
        if (value == null) {
            if (existing != null) {
                headers.remove(existing);
            }
        } else if (existing != null) {
            existing.value = value;
        } else {
            headers.add(new Header(true, "Authorization", value));
        }
    }

    private static int indexOfWhitespace(String s) {
        for (int i = 0; i < s.length(); i++) {
            if (Character.isWhitespace(s.charAt(i))) {
                return i;
            }
        }
        return -1;
    }

    /** What the engine makes of the rendered request, for checks (the method a custom verb becomes, errors). */
    public HttpFile.Parsed parsed() {
        return HttpFile.parseRequest(String.join("\n", render()));
    }
}
