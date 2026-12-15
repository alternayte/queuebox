package org.nxtspec

/**
 * Prepares an error text for the `last_error` column. See F-016.
 *
 * The text can carry a destination header, so the sanitiser redacts the value of every known
 * secret-bearing header, and of any key that names a token, a secret or a password. It then
 * truncates the result, so one row cannot hold an unbounded string.
 */
/**
 * A throwable that carries extra text worth reporting, which can hold a secret.
 *
 * `ErrorSanitizer` lives in `core`, so every module can redact a log line. It therefore cannot
 * name a type of another module. A throwable that wants its detail reported implements this.
 */
interface SanitizableDetail {
    /** The extra text, for example the response body of a failed HTTP publish. */
    val detail: String?
}

object ErrorSanitizer {

    const val MAX_LENGTH: Int = 2000

    private val SECRET_KEYS = listOf(
        "authorization",
        "proxy-authorization",
        "x-api-key",
        "api-key",
        "apikey",
        "cookie",
        "set-cookie",
        "x-auth-token",
        "token",
        "access_token",
        "refresh_token",
        "client_secret",
        "secret",
        "password",
        // Eighth review gate B1 and B2. `PGPASSWORD` was redacted and `PGPASSWD` was not, and a
        // destination error body that names `credentials` passed through untouched. The key
        // pattern matches a prefix, so one entry covers `db_pwd`, `PGPASSWD` and `credentials`.
        "pwd",
        "passwd",
        "credential",
        "credentials",
        "passphrase",
        "private_key"
    )

    private const val REDACTED = "[REDACTED]"

    // The schemes that carry the credential directly after the scheme name, with no "key=value"
    // shape. See F-016.
    private val AUTH_SCHEMES = listOf("Basic", "Bearer", "Digest", "Negotiate", "Token")

    // A key writes its word separator as '-', '_' or '.', so every form of one key matches one
    // pattern. The pattern also accepts a key with no separator at all.
    private fun keyAlternative(key: String): String =
        key.split('-', '_', '.').joinToString("[-_.]?") { Regex.escape(it) }

    // Matches "<key><separator><value>". The key can carry a closing quote, as it does in JSON.
    //
    // The key accepts a prefix, so an environment variable such as "PGPASSWORD" matches. The key
    // still ends on a word boundary, so "passwordless" does not match.
    //
    // The prefix is BOUNDED. An unbounded run in front of a required literal makes the whole
    // pattern quadratic in the length of the text, because the engine scans to the end of the
    // text at every start position. The redaction runs on every failure, and an error text can
    // be long, so a five thousand character message cost about two hundred milliseconds. No real
    // key carries a prefix of more than sixty four characters.
    //
    // A quoted value ends at its closing quote, so a comma inside the quotes cannot cut the
    // redaction short.
    //
    // An unquoted value depends on the separator, because the two separators belong to two
    // notations.
    //
    // A ':' separator is the log, the YAML and the header notation. A value there can hold a
    // space, so the value runs to a comma, a semicolon, a closing brace, a closing bracket, an
    // ampersand, a quote or the end of the line. "password: my secret pass" therefore loses its
    // whole tail.
    //
    // An '=' separator is the environment and the query notation. A value there ends at the first
    // whitespace, so "PGPASSWORD=hunter2 psql failed" keeps the words that follow.
    //
    // An unquoted value can start with an authentication scheme name, so
    // "Authorization: Bearer <token>" redacts the token as well.
    private const val QUOTED_VALUE = "\"(?:\\\\.|[^\"\\\\\\n])*\"?|'(?:\\\\.|[^'\\\\\\n])*'?"

    // A braced value is the connection string notation of SQL Server and .NET. It ends at its
    // closing brace, so a semicolon inside the braces cannot cut the redaction short, and "}}" is
    // an escaped brace.
    private const val BRACED_VALUE = "\\{(?:\\}\\}|[^}\\n])*\\}?"

    private val schemePrefix: String = "(?:(?:" + AUTH_SCHEMES.joinToString("|") + ")\\s+)?"

    private val secretPattern: Regex = Regex(
        "(?i)([A-Za-z0-9_]{0,64}(?:" + SECRET_KEYS.joinToString("|") { keyAlternative(it) } +
            "))\\b\"?\\s*(?:" +
            ":+\\s*(?:" + QUOTED_VALUE + "|" + BRACED_VALUE + "|" + schemePrefix + "[^,;}\\]&\\n\"]*)" +
            "|" +
            "=+\\s*(?:" + QUOTED_VALUE + "|" + BRACED_VALUE + "|" + schemePrefix + "[^\\s,;}\\]&\\n\"]*)" +
            ")"
    )

    // Matches a bare authentication scheme and the token that follows it.
    //
    // The token must LOOK like a credential, or an ordinary sentence loses a word. `Token` is
    // both a scheme name and an English word, so "the token bucket is empty" became "the token
    // [REDACTED] is empty" and an operator lost the meaning. A credential is long, or it carries
    // a character that a word does not. `bucket` is neither. A real bearer token, a JSON web
    // token and a base64 basic credential all are.
    //
    // The sixteen character line is deliberate. It keeps "Digest authentication failed" readable,
    // because `authentication` is fourteen letters. The cost is that a credential of fifteen
    // lower-case letters and no digit escapes. No token format in use produces that shape: a
    // bearer token, a JSON web token and a base64 credential all carry a digit or an `=`.
    private val schemePattern: Regex = Regex(
        "(?i)\\b(" + AUTH_SCHEMES.joinToString("|") + ")\\s+" +
            "(?=[A-Za-z0-9._~+/\\-]*[0-9=]|[A-Za-z0-9._~+/\\-]{16})" +
            "[A-Za-z0-9._~+/\\-]+=*"
    )

    /**
     * Redacts the secret values in the text and truncates the result.
     */
    fun sanitize(text: String?): String? {
        if (text == null) return null

        var redacted = secretPattern.replace(text) { match ->
            "${match.groupValues[1]}=$REDACTED"
        }

        // F-038: the password of an AMQP URI or a JDBC URL is not a "key=value" pair. The host
        // and the port stay, because an operator needs them. CredentialMasking owns the one
        // URL pattern, so the two files cannot drift apart.
        redacted = CredentialMasking.maskUrl(redacted)

        redacted = schemePattern.replace(redacted) { match ->
            "${match.groupValues[1]} $REDACTED"
        }

        return if (redacted.length <= MAX_LENGTH) {
            redacted
        } else {
            redacted.take(MAX_LENGTH - TRUNCATION_MARKER.length) + TRUNCATION_MARKER
        }
    }

    /**
     * Builds the error text of a throwable and sanitises it.
     *
     * A failed HTTP publish carries the response body, which helps an operator. The body can
     * carry a secret, so it passes through the same redaction.
     */
    fun sanitize(error: Throwable): String? {
        val head = describeChain(error)
        val body = (error as? SanitizableDetail)?.detail
        val text = if (body.isNullOrBlank()) head else "$head | body: $body"
        return sanitize(text)
    }

    /**
     * Names the throwable and every cause below it.
     *
     * A driver puts the connection URL in the message of the cause, not of the wrapper. The
     * chain therefore reaches the redaction, and no cause message escapes it.
     */
    private fun describeChain(error: Throwable): String {
        val parts = mutableListOf<String>()
        var current: Throwable? = error
        var depth = 0
        while (current != null && depth < MAX_CAUSE_DEPTH) {
            parts += "${current::class.simpleName}: ${current.message ?: "no message"}"
            val next = current.cause
            current = if (next === current) null else next
            depth++
        }
        return parts.joinToString(" | caused by ")
    }

    private const val MAX_CAUSE_DEPTH = 5

    private const val TRUNCATION_MARKER = "...[truncated]"
}
