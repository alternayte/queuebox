package org.nxtspec

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The state set on the docs page `site/src/content/docs/concepts/how-queuebox-works.mdx` must equal
 * the set of state literals that the repositories write. The test reads both sides at run time, so
 * a change on either side breaks it.
 */
class DocumentedStateSetTest {

    private val repositoryRoot: File = findRepositoryRoot()

    private val statePagePath = "site/src/content/docs/concepts/how-queuebox-works.mdx"

    private val architectureDocument: File = File(repositoryRoot, statePagePath)

    private val outboxRepositorySources = listOf(
        "postgres/src/main/kotlin/OutboxRepository.kt",
        "sqlserver/src/main/kotlin/org/nxtspec/SqlServerOutboxRepository.kt"
    )

    private val inboxRepositorySources = listOf(
        "postgres/src/main/kotlin/InboxRepository.kt",
        "sqlserver/src/main/kotlin/org/nxtspec/SqlServerInboxRepository.kt"
    )

    // The inbox migration was not checked. A width that drifted there failed nothing.
    private val migrationSources = listOf(
        "postgres/src/main/resources/db/postgresql/V1__create_outbox.sql",
        "postgres/src/main/resources/db/postgresql/V2__create_inbox.sql",
        "sqlserver/src/main/resources/db/sqlserver/V1__create_outbox.sql",
        "sqlserver/src/main/resources/db/sqlserver/V2__create_inbox.sql"
    )

    /**
     * The documents that must NOT enumerate a state set: the README and every site page except the
     * one that owns the list.
     *
     * The state page owns the list, and this test guards that page. A second page that repeats the
     * list drifts in silence, which is how an old guide came to state a `failed` outbox state that
     * no repository writes. The walk covers a page that a later change adds, so no list here can
     * fall behind the site.
     */
    private val documentsThatMustNotListStates: List<String> by lazy {
        val pages = File(repositoryRoot, "site/src/content/docs").walkTopDown()
            .filter { it.isFile && (it.extension == "md" || it.extension == "mdx") }
            .map { it.relativeTo(repositoryRoot).invariantSeparatorsPath }
            .filter { it != statePagePath }
            .sorted()
            .toList()
        assertTrue(pages.isNotEmpty(), "No site page was found under site/src/content/docs.")
        listOf("README.md") + pages
    }

    @Test
    fun `documented outbox states equal the literals the outbox repositories write`() {
        val documented = documentedStates("outbox")
        val written = writtenStates(outboxRepositorySources)
        assertSetsAreEqual("outbox", documented, written)
    }

    @Test
    fun `documented inbox states equal the literals the inbox repositories write`() {
        val documented = documentedStates("inbox")
        val written = writtenStates(inboxRepositorySources)
        assertSetsAreEqual("inbox", documented, written)
    }

    @Test
    fun `every written state maps to a MessageState variant`() {
        val variants = setOf("Pending", "Processing", "Sent", "Dead", "Failed")
        val mapped = MessageState::class.sealedSubclasses.mapNotNull { it.simpleName }.toSet()
        assertEquals(variants, mapped, "MessageState changed. Correct $statePagePath too.")
        val written = writtenStates(outboxRepositorySources) + writtenStates(inboxRepositorySources)
        assertTrue(written.isNotEmpty(), "No state literal was found in the repository sources.")
    }

    @Test
    fun `only the architecture document enumerates a state set`() {
        // Three or more state names on one line is an enumeration, not a passing mention.
        val names = setOf("pending", "processing", "sent", "processed", "dead", "failed")
        val offenders = mutableListOf<String>()
        for (path in documentsThatMustNotListStates) {
            val file = File(repositoryRoot, path)
            if (!file.isFile) continue
            file.readLines().forEachIndexed { index, line ->
                val hits = names.count { line.contains("'$it'") || line.contains("`$it`") }
                if (hits >= 3) offenders += "$path:${index + 1}"
            }
        }
        assertTrue(
            offenders.isEmpty(),
            "Only $statePagePath enumerates the state set. These lines repeat it: $offenders"
        )
    }

    @Test
    fun `the documented column width equals the migration column width`() {
        val widths = migrationSources
            .map { readSource(it) }
            .flatMap { WIDTH_PATTERN.findAll(it).map { match -> match.groupValues[1] }.toList() }
            .toSet()
        assertEquals(setOf("50"), widths, "The migrations changed the state column width.")
        val documentText = readDocument()
        assertTrue(
            documentText.contains("VARCHAR(50)"),
            "$statePagePath must state the real column width VARCHAR(50)."
        )
    }

    /**
     * PostgreSQL keeps a comment on each state column, and a reader of the catalog trusts it. V1
     * named a `failed` outbox state and V2 left out `dead`, and nothing failed. The latest
     * migration that sets a comment decides it, because each later COMMENT ON replaces the last.
     */
    @Test
    fun `the PostgreSQL state column comments name the documented states`() {
        val migrations = File(repositoryRoot, "postgres/src/main/resources/db/postgresql")
            .listFiles { file -> file.name.matches(MIGRATION_NAME) }
            .orEmpty()
            .sortedBy { MIGRATION_NAME.find(it.name)!!.groupValues[1].toInt() }
        assertTrue(migrations.isNotEmpty(), "No PostgreSQL migration was found.")

        for (table in listOf("outbox", "inbox")) {
            val pattern = Regex("""COMMENT ON COLUMN $table\.state IS 'Message state: ([^']*)'""")
            val latest = migrations.mapNotNull { pattern.findAll(it.readText()).lastOrNull() }.lastOrNull()
            assertTrue(latest != null, "No PostgreSQL migration sets a comment on $table.state.")
            val commented = latest.groupValues[1].split(",").map { it.trim() }.toSet()
            assertEquals(documentedStates(table), commented, "The $table.state comment differs from $statePagePath.")
        }
    }

    private fun assertSetsAreEqual(name: String, documented: Set<String>, written: Set<String>) {
        val undocumented = written - documented
        val extra = documented - written
        assertTrue(
            undocumented.isEmpty(),
            "The $name states $undocumented are written by the code and absent from $statePagePath."
        )
        assertTrue(
            extra.isEmpty(),
            "The $name states $extra are in $statePagePath and no repository writes them."
        )
        assertEquals(written, documented, "The documented $name state set differs from the code.")
    }

    /** Reads the state names from the fenced block that carries the marker for [name]. */
    private fun documentedStates(name: String): Set<String> {
        val text = readDocument()
        // MDX has no HTML comment, so the marker is an MDX comment.
        val marker = "{/* states:$name */}"
        val markerIndex = text.indexOf(marker)
        assertTrue(markerIndex >= 0, "$statePagePath must contain the marker $marker.")
        val afterMarker = text.substring(markerIndex + marker.length)
        val start = afterMarker.indexOf("```")
        assertTrue(start >= 0, "The marker $marker must be followed by a fenced block.")
        val bodyStart = afterMarker.indexOf('\n', start) + 1
        val end = afterMarker.indexOf("```", bodyStart)
        assertTrue(end >= 0, "The fenced block after $marker is not closed.")
        return afterMarker.substring(bodyStart, end)
            .lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toSet()
    }

    /** Reads every state literal that the named repository sources write or match. */
    private fun writtenStates(sources: List<String>): Set<String> = sources
        .map { readSource(it) }
        .flatMap { source -> STATE_PATTERNS.flatMap { pattern -> literalsOf(pattern, source) } }
        .toSet()

    private fun literalsOf(pattern: Regex, source: String): List<String> =
        pattern.findAll(source).map { it.groupValues[1] }.toList()

    private fun readDocument(): String {
        assertTrue(
            architectureDocument.isFile,
            "$statePagePath does not exist at ${architectureDocument.path}."
        )
        return architectureDocument.readText()
    }

    private fun readSource(relativePath: String): String {
        val file = File(repositoryRoot, relativePath)
        assertTrue(file.isFile, "The source $relativePath does not exist.")
        return file.readText()
    }

    private fun findRepositoryRoot(): File {
        var candidate: File? = File(".").absoluteFile
        while (candidate != null) {
            if (File(candidate, "settings.gradle.kts").isFile) return candidate
            candidate = candidate.parentFile
        }
        error("The repository root was not found from ${File(".").absolutePath}.")
    }

    private companion object {
        val WIDTH_PATTERN = Regex("""state\s+N?VARCHAR\((\d+)\)""", RegexOption.IGNORE_CASE)

        val MIGRATION_NAME = Regex("""^V(\d+)__.+\.sql$""")

        /** Each pattern matches one way a repository names a state literal. */
        val STATE_PATTERNS = listOf(
            Regex("""\[\s*(?:table\.)?state\s*\]\s*=\s*"([a-z]+)""""),
            Regex("""updateState\([^,]+,\s*"([a-z]+)"\)"""),
            Regex("""state\s+eq\s+"([a-z]+)""""),
            Regex("""stateCol\s*=\s*'([a-z]+)'"""),
            Regex("""\bstate\s*=\s*'([a-z]+)'"""),
            Regex("""VALUES\s*\([^)]*'([a-z]+)'[^)]*\)""")
        )
    }
}
