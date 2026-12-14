package no.nav.tiltakspenger.saksbehandling.utbetaling.domene

import io.github.oshai.kotlinlogging.KotlinLogging
import no.nav.tiltakspenger.libs.common.nå
import no.nav.tiltakspenger.saksbehandling.felles.Forsøkshistorikk
import no.nav.tiltakspenger.saksbehandling.felles.erHelligdag
import no.nav.tiltakspenger.saksbehandling.felles.erVirkedag
import java.time.Clock
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.concurrent.atomic.AtomicReference
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

/**
 * Økonomisystemets åpningstider, og en felles pause for jobbene som simulerer, se [kjørNårØkonomisystemetKanVæreÅpent].
 * De rene tidsberegningene ligger i companion-objektet.
 */
class ØkonomisystemÅpningstider {
    private val log = KotlinLogging.logger {}

    /**
     * Settes når simuleringen svarer at økonomisystemet er stengt i mulig åpningstid, slik at jobbene ikke simulerer på nytt hver kjøring.
     * Pausen er felles for alle jobbene som bruker denne instansen, siden et stengt økonomisystem gjelder alle.
     * Pausen blir lengre for hvert stengt-svar på rad, etter [PAUSER_NÅR_ØKONOMISYSTEMET_ER_STENGT].
     * Den nullstilles når en kjøring går gjennom uten at simuleringen svarer stengt.
     * Pausen ligger i minnet, så hver pod har sin egen pause, og den nullstilles ved omstart.
     */
    private val pause = AtomicReference<Forsøkshistorikk?>(null)

    /**
     * Kjører [kjøring] bare når økonomisystemet kan være åpent, og ikke mens jobbene står på pause.
     * Når økonomisystemet er stengt, hoppes kjøringen over.
     * [kjøring] får vite om et stengt-svar fra simuleringen skal sette jobbene på pause, noe det skal når økonomisystemet bare muligens er åpent.
     * I antatt åpningstid skal [kjøring] regne et stengt-svar som en vanlig feil.
     * Endres pausen av en annen jobb mens kjøringen pågår, beholdes den andre jobbens pause.
     * @param jobb brukes bare i loggmeldingene.
     */
    suspend fun kjørNårØkonomisystemetKanVæreÅpent(
        jobb: String,
        clock: Clock,
        kjøring: suspend (pauseVedStengt: Boolean) -> Kjøreutfall,
    ) {
        val pauseFørKjøring = pause.get()
        if (pauseFørKjøring != null && nå(clock) < pauseFørKjøring.nesteForsøk) {
            return
        }
        val åpningsstatus = økonomisystemetsÅpningsstatus(clock)
        if (åpningsstatus == Åpningsstatus.STENGT) {
            return
        }
        when (kjøring(åpningsstatus == Åpningsstatus.MULIG_ÅPENT)) {
            Kjøreutfall.FULLFØRT -> if (pauseFørKjøring != null && pause.compareAndSet(pauseFørKjøring, null)) {
                log.info { "Simuleringen svarte ikke stengt ved $jobb etter ${pauseFørKjøring.antallForsøk} pauser på rad - nullstiller pausen for jobbene som simulerer" }
            }

            Kjøreutfall.AVBRUTT -> Unit

            Kjøreutfall.ØKONOMISYSTEMET_ER_STENGT -> {
                val nyPause = (pauseFørKjøring ?: Forsøkshistorikk.opprett(clock = clock))
                    .inkrementer(delays = PAUSER_NÅR_ØKONOMISYSTEMET_ER_STENGT, clock = clock)
                if (pause.compareAndSet(pauseFørKjøring, nyPause)) {
                    log.info { "Økonomisystemet er stengt utenfor antatt åpningstid ved $jobb - setter jobbene som simulerer på pause til ${nyPause.nesteForsøk} (pause nr. ${nyPause.antallForsøk} på rad)" }
                }
            }
        }
    }

    enum class Åpningsstatus {
        ANTATT_ÅPENT,
        MULIG_ÅPENT,
        STENGT,
    }

    enum class Kjøreutfall {
        /** Kjøringen gikk gjennom uten at simuleringen svarte stengt, så pausen nullstilles. */
        FULLFØRT,

        /** Kjøringen ble avbrutt før den kunne si noe om økonomisystemet, så pausen beholdes som den er. */
        AVBRUTT,

        /** Simuleringen svarte stengt i mulig åpningstid, så jobbene settes på en lengre pause. */
        ØKONOMISYSTEMET_ER_STENGT,
    }

    companion object {
        /**
         * Sier om tidspunktet er innenfor økonomisystemets ordinære åpningstid.
         * Tar ikke høyde for vedlikehold i helger eller åpning utenom ordinær tid.
         * https://helved-docs.intern.dev.nav.no/v3/doc/faq
         */
        fun erInnenforØkonomisystemetsÅpningstider(clock: Clock): Boolean = erÅpent(nå(clock))

        /**
         * Sier om økonomisystemet antas å være åpent, muligens er åpent eller er stengt.
         * Økonomisystemet stenger av og til kl. 18 på hverdager, og er av og til åpent på lørdager kl. 07-18.
         * Tar ikke høyde for vedlikehold.
         */
        fun økonomisystemetsÅpningsstatus(clock: Clock): Åpningsstatus {
            val tidspunkt = nå(clock)
            val dato = tidspunkt.toLocalDate()
            val klokkeslett = tidspunkt.toLocalTime()
            return when {
                dato.erÅpenDag() && klokkeslett.erMellom(ÅPNINGSTIDSPUNKT, TIDLIG_STENGETIDSPUNKT) -> Åpningsstatus.ANTATT_ÅPENT
                erÅpent(tidspunkt) -> Åpningsstatus.MULIG_ÅPENT
                dato.erLørdagSomKanVæreÅpen() && klokkeslett.erMellom(LØRDAG_ÅPNINGSTIDSPUNKT, TIDLIG_STENGETIDSPUNKT) -> Åpningsstatus.MULIG_ÅPENT
                else -> Åpningsstatus.STENGT
            }
        }

        /** Finner første tidspunkt fra og med [tidspunkt] der økonomisystemet er åpent. */
        fun førsteÅpneTidspunkt(tidspunkt: LocalDateTime): LocalDateTime {
            val dato = tidspunkt.toLocalDate()
            return when {
                erÅpent(tidspunkt) -> tidspunkt
                dato.erÅpenDag() && tidspunkt.toLocalTime().isBefore(ÅPNINGSTIDSPUNKT) -> dato.atTime(ÅPNINGSTIDSPUNKT)
                else -> nesteÅpneDag(dato).atTime(ÅPNINGSTIDSPUNKT)
            }
        }

        /**
         * Finner grensen for når en utbetaling må være sendt for at den tidligst kan stå i reskontroen ved [nå].
         * En utbetaling sendt en åpen dag beregnes samme kveld, neste åpne dag er ventedag, og den står tidligst i reskontroen når den åpner dagen etter.
         * En utbetaling sendt etter stengetid eller på en stengt dag regnes som sendt neste åpne dag.
         */
        fun senesteSendetidspunktSomKanStåIReskontroen(nå: LocalDateTime): LocalDateTime {
            return generateSequence(nå.toLocalDate()) { it.minusDays(1) }
                .first { it.erÅpenDag() && nesteÅpneDag(nesteÅpneDag(it)).atTime(ÅPNINGSTIDSPUNKT) <= nå }
                .atTime(STENGETIDSPUNKT)
        }

        /**
         * Neste dag etter [etter] som verken er lørdag, søndag eller helligdag.
         * Lørdager regnes ikke som åpne dager, siden økonomisystemet kan være stengt da, selv om det av og til er åpent.
         */
        fun nesteÅpneDag(etter: LocalDate): LocalDate = generateSequence(etter.plusDays(1)) { it.plusDays(1) }.first { it.erÅpenDag() }

        /** Det seneste tidspunktet økonomisystemet er åpent på en åpen [dag], med sikkerhetsmargin. */
        fun senesteÅpneTidspunkt(dag: LocalDate): LocalDateTime = dag.atTime(STENGETIDSPUNKT)

        private fun erÅpent(tidspunkt: LocalDateTime): Boolean {
            return tidspunkt.toLocalDate().erÅpenDag() && tidspunkt.toLocalTime().erMellom(ÅPNINGSTIDSPUNKT, STENGETIDSPUNKT)
        }

        private fun LocalTime.erMellom(fraOgMed: LocalTime, tilOgMedEksklusiv: LocalTime): Boolean =
            !isBefore(fraOgMed) && isBefore(tilOgMedEksklusiv)

        private fun LocalDate.erÅpenDag(): Boolean = erVirkedag()

        private fun LocalDate.erLørdagSomKanVæreÅpen(): Boolean = dayOfWeek == DayOfWeek.SATURDAY && !erHelligdag()

        private val ÅPNINGSTIDSPUNKT: LocalTime = LocalTime.of(6, 10)
        private val STENGETIDSPUNKT: LocalTime = LocalTime.of(20, 50)

        /** Økonomisystemet åpner kl. 07 de lørdagene det er åpent. */
        private val LØRDAG_ÅPNINGSTIDSPUNKT: LocalTime = LocalTime.of(7, 10)

        /**
         * Økonomisystemet stenger av og til kl. 18 på hverdager.
         * Lørdagsåpningen varer også til kl. 18.
         */
        private val TIDLIG_STENGETIDSPUNKT: LocalTime = LocalTime.of(17, 50)

        /** Pausen etter første, andre osv. stengt-svar på rad; etter det siste varer hver pause like lenge som den siste. */
        private val PAUSER_NÅR_ØKONOMISYSTEMET_ER_STENGT: List<Duration> = listOf(
            5.minutes,
            15.minutes,
            30.minutes,
            45.minutes,
            60.minutes,
        )
    }
}
