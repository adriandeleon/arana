package app.arana.report;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Takes private details out of a problem report before the user sees it (DIAG-11): home paths, the user and host
 * names, e-mail addresses, credentials in URLs, tokens and passwords, and IP addresses. The user still reads and
 * edits the result before anything leaves the machine.
 */
public final class Redactor {

    private record Rule(Pattern pattern, String replacement) {}

    private static final Pattern EMAIL = Pattern.compile("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}");

    private static final List<Rule> RULES = List.of(
            new Rule(Pattern.compile("\\b(gh[pousr]_[A-Za-z0-9]{20,}|github_pat_[A-Za-z0-9_]{20,})"), "<token>"),
            new Rule(Pattern.compile("(?i)\\b(bearer|basic|token)\\s+[A-Za-z0-9._~+/=-]{12,}"), "$1 <token>"),
            new Rule(
                    Pattern.compile(
                            // access_token=, X-Api-Key:, client_secret= and the like, in URLs and headers alike
                            "(?i)\\b([A-Za-z_-]*(?:password|passwd|pwd|secret|token|api[_-]?key|apikey|authorization))"
                                    + "(\\s*[=:]\\s*)[^\\s&]+"),
                    "$1$2<redacted>"),
            new Rule(Pattern.compile("://[^/@\\s:]+:[^/@\\s]+@"), "://<credentials>@"),
            new Rule(EMAIL, "<email>"),
            new Rule(Pattern.compile("\\b(?!127\\.0\\.0\\.1\\b)(?:\\d{1,3}\\.){3}\\d{1,3}\\b"), "<ip>"));

    private final String home;
    private final String user;
    private final String host;

    public Redactor(String home, String user, String host) {
        this.home = home;
        this.user = user;
        this.host = host;
    }

    /** A redactor for this machine's home folder, user and host names. */
    public static Redactor forThisMachine() {
        String host = System.getenv().getOrDefault("HOSTNAME", System.getenv().getOrDefault("COMPUTERNAME", ""));
        return new Redactor(System.getProperty("user.home", ""), System.getProperty("user.name", ""), host);
    }

    /**
     * The environment block's redaction: home paths, user and host names and e-mail addresses only. It holds no
     * address or secret, and its version numbers ({@code 27.0.1.1}) would read as IP addresses.
     */
    public String redactIdentity(String text) {
        String out = text;
        if (home.length() > 1) {
            out = out.replace(home, "~");
        }
        out = EMAIL.matcher(out).replaceAll("<email>");
        out = word(out, host, "<host>");
        return word(out, user, "<user>");
    }

    public String redact(String text) {
        String out = text;
        if (home.length() > 1) {
            out = out.replace(home, "~");
        }
        for (Rule rule : RULES) {
            out = rule.pattern.matcher(out).replaceAll(rule.replacement);
        }
        out = word(out, host, "<host>");
        return word(out, user, "<user>");
    }

    private static String word(String text, String word, String replacement) {
        if (word.length() < 2) {
            return text;
        }
        return Pattern.compile("(?i)(?<![A-Za-z0-9])" + Pattern.quote(word) + "(?![A-Za-z0-9])")
                .matcher(text)
                .replaceAll(Matcher.quoteReplacement(replacement));
    }
}
