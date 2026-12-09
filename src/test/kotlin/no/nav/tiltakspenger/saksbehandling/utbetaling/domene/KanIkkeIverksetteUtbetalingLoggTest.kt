package no.nav.tiltakspenger.saksbehandling.utbetaling.domene

import arrow.core.nonEmptyListOf
import io.github.oshai.kotlinlogging.Level
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import no.nav.tiltakspenger.libs.dato.januar
import no.nav.tiltakspenger.libs.periode.Periode
import no.nav.tiltakspenger.saksbehandling.common.Loggfanger
import org.junit.jupiter.api.Test
import java.time.YearMonth

class KanIkkeIverksetteUtbetalingLoggTest {

    @Test
    fun `SimuleringMangler logges som error med utfallet stemplet på meldingen`() {
        val logger = Loggfanger("KanIkkeIverksetteUtbetalingLoggTest")

        KanIkkeIverksetteUtbetaling.SimuleringMangler.logg(logger) { "kontekst" }

        logger.linjerPå(Level.ERROR).single().melding shouldBe "kontekst - KanIkkeIverksetteUtbetaling.SimuleringMangler"
        logger.linjerPå(Level.WARN).shouldBeEmpty()
    }

    @Test
    fun `KontrollSimuleringHarEndringer logges som warn med ulikhetene i meldingen`() {
        val logger = Loggfanger("KanIkkeIverksetteUtbetalingLoggTest")

        KanIkkeIverksetteUtbetaling.KontrollSimuleringHarEndringer(
            nonEmptyListOf("første ulikhet", "andre ulikhet"),
        ).logg(logger) { "kontekst" }

        logger.linjerPå(Level.WARN).single().melding shouldBe
            "kontekst - KanIkkeIverksetteUtbetaling.KontrollSimuleringHarEndringer(første ulikhet; andre ulikhet)"
        logger.linjerPå(Level.ERROR).shouldBeEmpty()
    }

    @Test
    fun `øvrige utfall logges som warn`() {
        val logger = Loggfanger("KanIkkeIverksetteUtbetalingLoggTest")

        listOf(
            KanIkkeIverksetteUtbetaling.JusteringStøttesIkke(
                nonEmptyListOf(
                    KanIkkeIverksetteUtbetaling.JusteringStøttesIkke.UbalansertJustering(
                        meldeperiode = Periode(6.januar(2025), 19.januar(2025)),
                        beløpPerMåned = mapOf(YearMonth.of(2025, 1) to 106),
                    ),
                ),
            ),
            KanIkkeIverksetteUtbetaling.BehandlingstypeStøtterIkkeFeilutbetaling,
            KanIkkeIverksetteUtbetaling.BehandlingstypeStøtterIkkeJustering,
        ).forEach { it.logg(logger) { "kontekst" } }

        logger.linjerPå(Level.WARN).size shouldBe 3
        logger.linjerPå(Level.ERROR).shouldBeEmpty()
    }
}
