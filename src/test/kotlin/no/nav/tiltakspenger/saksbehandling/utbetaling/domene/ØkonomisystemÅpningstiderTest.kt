package no.nav.tiltakspenger.saksbehandling.utbetaling.domene

import io.kotest.matchers.shouldBe
import kotlinx.coroutines.test.runTest
import no.nav.tiltakspenger.libs.common.fixedClockAt
import no.nav.tiltakspenger.libs.dato.april
import no.nav.tiltakspenger.libs.dato.desember
import no.nav.tiltakspenger.libs.dato.mai
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.ØkonomisystemÅpningstider.Companion.erInnenforØkonomisystemetsÅpningstider
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.ØkonomisystemÅpningstider.Companion.økonomisystemetsÅpningsstatus
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.ØkonomisystemÅpningstider.Kjøreutfall
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.ØkonomisystemÅpningstider.Åpningsstatus
import org.junit.jupiter.api.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.test.assertEquals

class ØkonomisystemÅpningstiderTest {
    val mandag = 1.desember(2025)

    @Test
    fun `er åpent i hverdager 06-21`() {
        for (dagOffset in DayOfWeek.MONDAY.ordinal..DayOfWeek.FRIDAY.ordinal) {
            val dag = mandag.plusDays(dagOffset.toLong())
            assertÅpningstid(forventetÅpent = false, dato = dag, time = 6, minutt = 0)
            assertÅpningstid(forventetÅpent = true, dato = dag, time = 6, minutt = 10)
            assertÅpningstid(forventetÅpent = true, dato = dag, time = 6, minutt = 11)
            assertÅpningstid(forventetÅpent = true, dato = dag, time = 20, minutt = 49)
            assertÅpningstid(forventetÅpent = false, dato = dag, time = 20, minutt = 50)
            assertÅpningstid(forventetÅpent = false, dato = dag, time = 20, minutt = 51)
        }
    }

    @Test
    fun `stengt i helgen`() {
        for (offset in DayOfWeek.SATURDAY.ordinal..DayOfWeek.SUNDAY.ordinal) {
            val dag = mandag.plusDays(offset.toLong())
            assertÅpningstid(forventetÅpent = false, dato = dag, time = 6, minutt = 0)
            assertÅpningstid(forventetÅpent = false, dato = dag, time = 6, minutt = 10)
            assertÅpningstid(forventetÅpent = false, dato = dag, time = 6, minutt = 11)
            assertÅpningstid(forventetÅpent = false, dato = dag, time = 20, minutt = 49)
            assertÅpningstid(forventetÅpent = false, dato = dag, time = 20, minutt = 50)
            assertÅpningstid(forventetÅpent = false, dato = dag, time = 20, minutt = 51)
        }
    }

    @Test
    fun `stengt på første juledag`() {
        val forsteJuledag = LocalDate.of(2025, 12, 25)

        assertÅpningstid(forventetÅpent = false, dato = forsteJuledag, time = 10, minutt = 0)
    }

    private fun assertÅpningstid(forventetÅpent: Boolean, dato: LocalDate, time: Int, minutt: Int) {
        val tidspunkt = dato.atTime(time, minutt)
        val clock = fixedClockAt(tidspunkt)
        assertEquals(
            forventetÅpent,
            erInnenforØkonomisystemetsÅpningstider(clock),
            "forventetÅpent=$forventetÅpent for ${dato.dayOfWeek} $tidspunkt",
        )
    }

    /** 5. mai 2025 er en mandag, 10. mai en lørdag, og 1. mai er en fast helligdag på en torsdag. */
    @Test
    fun `første åpne tidspunkt er tidspunktet selv når det er åpent, ellers neste åpning`() {
        val mandag = 5.mai(2025)

        ØkonomisystemÅpningstider.førsteÅpneTidspunkt(mandag.atTime(12, 0)) shouldBe mandag.atTime(12, 0)
        ØkonomisystemÅpningstider.førsteÅpneTidspunkt(mandag.atTime(6, 10)) shouldBe mandag.atTime(6, 10)
        ØkonomisystemÅpningstider.førsteÅpneTidspunkt(mandag.atTime(6, 9)) shouldBe mandag.atTime(6, 10)
        ØkonomisystemÅpningstider.førsteÅpneTidspunkt(mandag.atTime(20, 49)) shouldBe mandag.atTime(20, 49)
        ØkonomisystemÅpningstider.førsteÅpneTidspunkt(mandag.atTime(20, 50)) shouldBe mandag.plusDays(1).atTime(6, 10)
        ØkonomisystemÅpningstider.førsteÅpneTidspunkt(mandag.plusDays(5).atTime(12, 0)) shouldBe mandag.plusDays(7).atTime(6, 10)
        ØkonomisystemÅpningstider.førsteÅpneTidspunkt(1.mai(2025).atTime(12, 0)) shouldBe 2.mai(2025).atTime(6, 10)
    }

    @Test
    fun `neste åpne dag hopper over helg og fast helligdag`() {
        ØkonomisystemÅpningstider.nesteÅpneDag(5.mai(2025)) shouldBe 6.mai(2025)
        ØkonomisystemÅpningstider.nesteÅpneDag(9.mai(2025)) shouldBe 12.mai(2025)
        ØkonomisystemÅpningstider.nesteÅpneDag(30.april(2025)) shouldBe 2.mai(2025)
    }

    /** Fredag 2. mai er sendedag, mandag 5. mai er ventedag, og tirsdag 6. mai 06:10 er første åpning etter det. */
    @Test
    fun `en utbetaling kan stå i reskontroen to åpne dager etter at den ble sendt`() {
        ØkonomisystemÅpningstider.senesteSendetidspunktSomKanStåIReskontroen(6.mai(2025).atTime(6, 10)) shouldBe 2.mai(2025).atTime(20, 50)
        ØkonomisystemÅpningstider.senesteSendetidspunktSomKanStåIReskontroen(6.mai(2025).atTime(6, 9)) shouldBe 30.april(2025).atTime(20, 50)
        ØkonomisystemÅpningstider.senesteSendetidspunktSomKanStåIReskontroen(5.mai(2025).atTime(12, 0)) shouldBe 30.april(2025).atTime(20, 50)
        ØkonomisystemÅpningstider.senesteSendetidspunktSomKanStåIReskontroen(7.mai(2025).atTime(12, 0)) shouldBe 5.mai(2025).atTime(20, 50)
        ØkonomisystemÅpningstider.senesteSendetidspunktSomKanStåIReskontroen(10.mai(2025).atTime(12, 0)) shouldBe 7.mai(2025).atTime(20, 50)
    }

    /** 5. mai 2025 er en mandag, 10. mai en lørdag, 11. mai en søndag, og 1. mai og 17. mai er faste helligdager. */
    @Test
    fun `åpningsstatus skiller mellom antatt åpent, mulig åpent og stengt`() {
        fun status(dato: LocalDate, time: Int, minutt: Int) = økonomisystemetsÅpningsstatus(fixedClockAt(dato.atTime(time, minutt)))

        val mandag = 5.mai(2025)
        status(mandag, 6, 9) shouldBe Åpningsstatus.STENGT
        status(mandag, 6, 10) shouldBe Åpningsstatus.ANTATT_ÅPENT
        status(mandag, 17, 49) shouldBe Åpningsstatus.ANTATT_ÅPENT
        status(mandag, 17, 50) shouldBe Åpningsstatus.MULIG_ÅPENT
        status(mandag, 20, 49) shouldBe Åpningsstatus.MULIG_ÅPENT
        status(mandag, 20, 50) shouldBe Åpningsstatus.STENGT

        val lørdag = 10.mai(2025)
        status(lørdag, 7, 9) shouldBe Åpningsstatus.STENGT
        status(lørdag, 7, 10) shouldBe Åpningsstatus.MULIG_ÅPENT
        status(lørdag, 17, 49) shouldBe Åpningsstatus.MULIG_ÅPENT
        status(lørdag, 17, 50) shouldBe Åpningsstatus.STENGT

        status(11.mai(2025), 12, 0) shouldBe Åpningsstatus.STENGT
        status(1.mai(2025), 12, 0) shouldBe Åpningsstatus.STENGT
        status(17.mai(2025), 12, 0) shouldBe Åpningsstatus.STENGT
        // Påskeaften 19. april 2025 er en vanlig lørdag, mens langfredag og 2. påskedag er bevegelige helligdager.
        status(18.april(2025), 12, 0) shouldBe Åpningsstatus.STENGT
        status(19.april(2025), 12, 0) shouldBe Åpningsstatus.MULIG_ÅPENT
        status(21.april(2025), 12, 0) shouldBe Åpningsstatus.STENGT
    }

    /** Mandag 5. mai 2025 kl 18 er økonomisystemet muligens åpent. */
    @Test
    fun `et stengt-svar fra én jobb setter alle jobbene på pause, og bare en fullført kjøring nullstiller pausen`() = runTest {
        val åpningstider = ØkonomisystemÅpningstider()
        val start = 5.mai(2025).atTime(18, 0)
        val kjøringer = mutableListOf<String>()

        suspend fun kjør(jobb: String, tidspunkt: LocalDateTime, utfall: Kjøreutfall) =
            åpningstider.kjørNårØkonomisystemetKanVæreÅpent(jobb, fixedClockAt(tidspunkt)) { pauseVedStengt ->
                pauseVedStengt shouldBe true
                kjøringer.add(jobb)
                utfall
            }

        kjør("meldekort", start, Kjøreutfall.ØKONOMISYSTEMET_ER_STENGT)
        kjør("revurderinger", start.plusMinutes(4), Kjøreutfall.FULLFØRT)
        kjør("revurderinger", start.plusMinutes(5), Kjøreutfall.AVBRUTT)
        kjør("meldekort", start.plusMinutes(5), Kjøreutfall.FULLFØRT)
        kjør("revurderinger", start.plusMinutes(6), Kjøreutfall.ØKONOMISYSTEMET_ER_STENGT)

        // Pausen startet på nytt med 5 minutter, siden den ble nullstilt av den fullførte kjøringen.
        kjør("meldekort", start.plusMinutes(10), Kjøreutfall.FULLFØRT)
        kjør("meldekort", start.plusMinutes(11), Kjøreutfall.FULLFØRT)

        kjøringer shouldBe listOf("meldekort", "revurderinger", "meldekort", "revurderinger", "meldekort")
    }

    @Test
    fun `en fullført kjøring nullstiller ikke en pause som en annen jobb satte mens den kjørte`() = runTest {
        val åpningstider = ØkonomisystemÅpningstider()
        val start = 5.mai(2025).atTime(18, 0)
        var revurderingerKjørte = false

        åpningstider.kjørNårØkonomisystemetKanVæreÅpent("meldekort", fixedClockAt(start)) { Kjøreutfall.ØKONOMISYSTEMET_ER_STENGT }
        åpningstider.kjørNårØkonomisystemetKanVæreÅpent("meldekort", fixedClockAt(start.plusMinutes(5))) {
            åpningstider.kjørNårØkonomisystemetKanVæreÅpent("revurderinger", fixedClockAt(start.plusMinutes(5))) { Kjøreutfall.ØKONOMISYSTEMET_ER_STENGT }
            Kjøreutfall.FULLFØRT
        }
        // Den andre pausen på rad varer 15 minutter.
        åpningstider.kjørNårØkonomisystemetKanVæreÅpent("revurderinger", fixedClockAt(start.plusMinutes(19))) {
            revurderingerKjørte = true
            Kjøreutfall.FULLFØRT
        }

        revurderingerKjørte shouldBe false
    }

    @Test
    fun `kjører ikke når økonomisystemet er stengt, og sier fra at et stengt-svar ikke skal gi pause i antatt åpningstid`() = runTest {
        val åpningstider = ØkonomisystemÅpningstider()
        val pauseVedStengt = mutableListOf<Boolean>()

        åpningstider.kjørNårØkonomisystemetKanVæreÅpent("meldekort", fixedClockAt(1.mai(2025).atTime(12, 0))) {
            pauseVedStengt.add(it)
            Kjøreutfall.FULLFØRT
        }
        åpningstider.kjørNårØkonomisystemetKanVæreÅpent("meldekort", fixedClockAt(2.mai(2025).atTime(12, 0))) {
            pauseVedStengt.add(it)
            Kjøreutfall.FULLFØRT
        }

        pauseVedStengt shouldBe listOf(false)
    }
}
