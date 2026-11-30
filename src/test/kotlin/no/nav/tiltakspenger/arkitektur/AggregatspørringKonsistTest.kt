package no.nav.tiltakspenger.arkitektur

import com.lemonappdev.konsist.api.Konsist
import com.lemonappdev.konsist.api.declaration.KoFileDeclaration
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.shouldBe
import no.nav.tiltakspenger.libs.konsist.assertIngenBrudd
import no.nav.tiltakspenger.libs.konsist.kildefiler
import org.junit.jupiter.api.Test
import java.nio.file.Path

/**
 * Håndhever aggregat-disiplinen i testtaksonomien, jf. `AGENTS.md` og `../AGENTS-backend.md`.
 *
 * `hent*(limit)`-metodene på repo-portene finnes for jobbkøene: de velger ut rader på tvers av alle saker.
 * Brukes en slik spørring som lesekanal for én sak, testes verken utvalget, grensen eller sorteringen — testen består selv om spørringen plukker feil rader for alle andre saker.
 * Derfor skal de kun kalles fra `*AggregatTest`-filer, som asserter kontrakten deres direkte, og fra fake-repoene som implementerer dem.
 *
 * Begge reglene er en ratchet: whitelistene er tomme nå, og `whitelistene inneholder ingen filer som allerede er ryddet` sørger for at en oppføring ikke kan bli stående etter at fila er ryddet.
 *
 * Reglene ligger lokalt her først.
 * Når mønsteret er bevist, hører de hjemme i `konsist-regler` i tiltakspenger-libs.
 */
class AggregatspørringKonsistTest {

    /**
     * Filer som fortsatt kaller en `hent*(limit)`-metode utenfor en aggregat-test.
     *
     * Lista er tom, og det er meningen at den skal forbli det.
     * Trenger du å legge til en fil her, spør først om testen egentlig skulle lest tilstanden på en annen måte: gjennom domenemodellen, eller med egen SQL hvis feltet aldri leses ut i prod.
     */
    private val kallendeFilerSomVenterPåOpprydding = emptySet<String>()

    /**
     * Filer som fortsatt sender `Int.MAX_VALUE` som limit.
     * Skal forbli tom.
     */
    private val maxValueFilerSomVenterPåOpprydding = emptySet<String>()

    @Test
    fun `hent-metoder med limit kalles kun fra aggregat-tester og fake-repoer`() {
        assertIngenBrudd(
            kallendeBrudd.filterNot { it.filnavn in kallendeFilerSomVenterPåOpprydding }.map { it.tekst },
            "Spørringer med limit velger ut på tvers av saker og hører hjemme i en *AggregatTest som asserter utvalg, limit og sortering (se testtaksonomien i AGENTS.md).",
        )
    }

    @Test
    fun `Int MAX_VALUE sendes ikke som limit til en repo-port`() {
        assertIngenBrudd(
            maxValueBrudd.filterNot { it.filnavn in maxValueFilerSomVenterPåOpprydding }.map { it.tekst },
            "limit = Int.MAX_VALUE slår av grensen spørringen finnes for, så den blir aldri testet (se testtaksonomien i AGENTS.md).",
        )
    }

    /**
     * Ratchet-en: en whitelistet fil som ikke lenger bryter regelen, skal ut av whitelisten.
     * Uten denne ville en ryddet fil blitt liggende og stilltiende dekket over et nytt brudd senere.
     */
    @Test
    fun `whitelistene inneholder ingen filer som allerede er ryddet`() {
        val fortsattKallende = kallendeBrudd.map { it.filnavn }.toSet()
        val fortsattMaxValue = maxValueBrudd.map { it.filnavn }.toSet()

        assertIngenBrudd(
            (kallendeFilerSomVenterPåOpprydding - fortsattKallende).map { "$it står i whitelisten for hent-metoder med limit, men kaller ingen" } +
                (maxValueFilerSomVenterPåOpprydding - fortsattMaxValue).map { "$it står i whitelisten for Int.MAX_VALUE, men bruker det ikke" },
            "Fjern filene fra whitelisten i AggregatspørringKonsistTest.",
        )
    }

    /**
     * Reglene utleder metodenavnene fra portene, slik at en ny jobbspørring dekkes uten at noen husker å oppdatere en liste.
     * Denne testen sikrer at utledningen faktisk finner noe: slår den feil, ville begge reglene over passert tomme.
     */
    @Test
    fun `portmetodene med limit utledes fra produksjonskoden`() {
        val metoder = portmetoderMedLimit

        metoder shouldContain "hentDeSomSkalJournalføres"
        metoder shouldContain "hentSakerTilDatadeling"
        (metoder.size >= 20) shouldBe true
    }

    private data class Brudd(val filnavn: String, val tekst: String)

    /*
     * Analysen er dyr, så den gjøres én gang og deles av testene.
     * Klassen har én instans for alle testene (per_class-livssyklus), og `lazy` er trådsikker når testene kjører samtidig.
     */
    private val kallendeBrudd: List<Brudd> by lazy {
        testfilerMedKall
            .filterNot { (fil, _) -> fil.filnavn.endsWith("AggregatTest.kt") || fil.filnavn.endsWith("FakeRepo.kt") }
            .flatMap { (fil, kall) ->
                kall.map { (linjenummer, metode) ->
                    Brudd(fil.filnavn, "${fil.file.path}:$linjenummer: kaller $metode utenfor en *AggregatTest")
                }
            }
    }

    private val maxValueBrudd: List<Brudd> by lazy {
        testfilerMedKall
            // Fake-repoene implementerer limit selv, og bruker Int.MAX_VALUE som «ingen grense» i sin egen kode.
            .filterNot { (fil, _) -> fil.filnavn.endsWith("FakeRepo.kt") }
            .flatMap { (fil, kall) ->
                kall
                    .filter { (_, _, kode) -> "Int.MAX_VALUE" in kode }
                    .map { (linjenummer, metode) ->
                        Brudd(fil.filnavn, "${fil.file.path}:$linjenummer: sender Int.MAX_VALUE som limit til $metode")
                    }
            }
    }

    private val testfilerMedKall: List<Pair<Testfil, List<Triple<Int, String, String>>>> by lazy {
        val kallRegex = Regex("""\.(${portmetoderMedLimit.joinToString("|") { Regex.escape(it) }})\s*\(""")
        testfiler().map { fil -> fil to fil.kall(kallRegex) }
    }

    /**
     * Portene kjennes igjen på at de er `interface` med navn på `Repo`, ikke på hvor de ligger.
     * Utledningen sto tidligere på pakkenavnet `ports`, men den infixen er fjernet — portene bor nå sammen med domenekoden de tilhører.
     * Navnet er den samme kilden som Kover-gaten bruker (`*Repo*` i `build.gradle.kts`), og det er derfor én konvensjon å bryte, ikke to.
     */
    private val portmetoderMedLimit: Set<String> by lazy {
        Konsist.scopeFromProduction().kildefiler()
            .filterNot { it.path.iEtArbeidstre() }
            .flatMap { it.interfaces(includeNested = true) }
            .filter { it.name.endsWith("Repo") }
            .flatMap { it.functions(includeNested = true) }
            .filter { funksjon -> funksjon.parameters.any { it.name == "limit" } }
            .map { it.name }
            .toSet()
    }

    private fun testfiler(): List<Testfil> =
        Konsist.scopeFromTest().kildefiler()
            .filterNot { it.path.iEtArbeidstre() }
            .map { Testfil(it, it.path.substringAfterLast('/')) }

    /**
     * Et git-arbeidstre som ligger under repo-rota er en egen utsjekk av det samme repoet.
     * Konsist walker inn i det, og reglene ville da rapportert brudd på filer som ikke hører til utsjekken vi kjører i.
     *
     * Sjekken er relativ til arbeidskatalogen, ikke absolutt.
     * Kjører du bygget *inne* i et arbeidstre, er arbeidskatalogen selve arbeidstreet, og da skal reglene kjøre som vanlig — det er kun arbeidstrær under oss som skal utelates.
     */
    private fun String.iEtArbeidstre(): Boolean {
        val relativ = runCatching { arbeidskatalog.relativize(Path.of(this)) }.getOrNull() ?: return false
        return relativ.any { segment -> segment.toString() in arbeidstrekataloger }
    }

    private val arbeidskatalog: Path = Path.of(System.getProperty("user.dir")).toAbsolutePath().normalize()

    private val arbeidstrekataloger = setOf(".worktrees", ".worktree")

    private data class Testfil(val file: KoFileDeclaration, val filnavn: String)

    /**
     * Kallene som [kallRegex] finner i fila, som (linjenummer, metodenavn, kodelinje).
     * Regexen samler alle portmetodene i én alternasjon, slik at hver linje bare matches én gang.
     *
     * Tekstbasert med vilje: reglene ser etter kallsteder, og Konsists deklarasjons-API dekker deklarasjoner.
     * Kommentarlinjer hoppes over og strengliteraler maskeres, slik at tekst om et kall ikke teller som et kall.
     */
    private fun Testfil.kall(kallRegex: Regex): List<Triple<Int, String, String>> =
        file.text.lines().mapIndexedNotNull { indeks, linje ->
            val trimmet = linje.trim()
            if (trimmet.startsWith("//") || trimmet.startsWith("*") || trimmet.startsWith("/*")) {
                return@mapIndexedNotNull null
            }
            val kode = linje.replace(strengliteralRegex, "\"\"")
            if (mockkBlokkRegex.containsMatchIn(kode)) {
                return@mapIndexedNotNull null
            }
            kallRegex.find(kode)?.let { treff -> Triple(indeks + 1, treff.groupValues[1], kode) }
        }

    private val strengliteralRegex = Regex(""""[^"]*"""")

    /**
     * En mockk-stub eller -verifisering nevner metoden, men kaller ikke spørringen.
     * Slike linjer er ikke et brudd på aggregat-disiplinen; at de finnes er et mock-problem som løses ved å bytte til en fake.
     */
    private val mockkBlokkRegex = Regex("""\b(every|verify|coEvery|coVerify)\s*[({]""")
}
