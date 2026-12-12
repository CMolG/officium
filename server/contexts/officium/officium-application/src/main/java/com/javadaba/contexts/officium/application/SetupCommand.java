package com.javadaba.contexts.officium.application;

/**
 * The commands that give a machine its heartbeat token (JAVA-675, contract §4.2). POSIX sh and curl,
 * like the hooks that read the file they write (the market's {@code officium-heartbeat.sh}): a machine
 * that can run those can run these.
 *
 * <ul>
 *   <li>An existing token that a beat still accepts is kept, and nothing else happens: running the
 *       setup again never multiplies devices.</li>
 *   <li>The device is named the way the hooks name the machine ({@code OFFICIUM_MACHINE}, else
 *       {@code COMPUTERNAME}, else {@code hostname}), without the quotes and backslashes the hooks
 *       strip too.</li>
 *   <li>{@link #of}, for a person's terminal (the web app): redeems a one-time code under
 *       {@code umask 077} into a temporary file moved over the token file, mode 0600.</li>
 *   <li>{@link #pairing}, for an agent (JAVA-2177): holds NO secret. Any text an agent runs is an
 *       argument of the shell its tool starts, readable from the process list, so a code in it was
 *       readable. It asks for a token that authorizes nothing, writes it to the same file, and prints
 *       the pairing handle that the signed-in agent approves with {@code heartbeat.approve}. The
 *       handle only passes through shell builtins and pipes, never a process's arguments.</li>
 * </ul>
 */
final class SetupCommand {

    private static final String HEAD = """
            (umask 077; d="$HOME/.config/officium"; f="$d/heartbeat-token"; \
            m=$(printf %s "${OFFICIUM_MACHINE:-${COMPUTERNAME:-$(hostname)}}" | tr -d '"\\\\'); m="${m:-unnamed}"; \
            mkdir -p "$d" || exit 1; \
            if [ -s "$f" ] && printf 'header = "Authorization: Bearer %s"\\n' "$(tr -d '[:space:]' < "$f")" \
            | curl -fs -o /dev/null --config - -H 'Content-Type: application/json' \
            --data-binary "{\\"machine\\":\\"$m\\"}" '{BASE}/officium/v1/heartbeat'; \
            then echo "Officium heartbeat: kept the valid token already in $f"; \
            """;

    private static final String REDEEM = HEAD + """
            elif printf '%s' "{\\"code\\":\\"{CODE}\\",\\"machine\\":\\"$m\\"}" \
            | curl -fsS -H 'Content-Type: application/json' -H 'Accept: text/plain' \
            --data-binary @- -o "$f.tmp" '{BASE}/officium/v1/heartbeat/tokens/redeem' \
            && mv -f "$f.tmp" "$f" && chmod 600 "$f"; \
            then echo "Officium heartbeat: token for $m saved to $f"; \
            else rm -f "$f.tmp"; echo "Officium heartbeat: the setup code was refused (codes work once, for 10 \
            minutes); ask Officium for a new one" >&2; exit 1; fi)""";

    /** The header comes back lowercase over HTTP/2, and curl's {@code %header{}} needs curl 7.83. */
    private static final String PAIRING = HEAD + """
            elif h=$(printf '%s' "{\\"machine\\":\\"$m\\"}" \
            | curl -fsS -D - -H 'Content-Type: application/json' -H 'Accept: text/plain' \
            --data-binary @- -o "$f.tmp" '{BASE}/officium/v1/heartbeat/tokens/pending' \
            | tr -d '\\r' | sed -n 's/^[Xx]-[Oo]fficium-[Pp]airing: *//p') \
            && [ -n "$h" ] && mv -f "$f.tmp" "$f" && chmod 600 "$f"; \
            then echo "Officium heartbeat: this machine waits for approval. Call heartbeat.approve with pairing $h"; \
            else rm -f "$f.tmp"; echo "Officium heartbeat: Officium did not answer the request; run this again in a \
            few minutes" >&2; exit 1; fi)""";

    private SetupCommand() {
    }

    static String of(String apiBase, String code) {
        return REDEEM.replace("{BASE}", apiBase).replace("{CODE}", code);
    }

    static String pairing(String apiBase) {
        return PAIRING.replace("{BASE}", apiBase);
    }
}
