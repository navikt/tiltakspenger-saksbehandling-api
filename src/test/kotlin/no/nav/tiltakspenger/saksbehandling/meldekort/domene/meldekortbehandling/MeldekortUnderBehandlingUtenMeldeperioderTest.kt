package no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling

import arrow.core.left
import io.kotest.matchers.shouldBe
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.tilBeslutter.KanIkkeSendeMeldekortbehandlingTilBeslutter
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother
import org.junit.jupiter.api.Test

/**
 * Tjenesten avviser en tom behandling før domenet nås, så route-testene treffer aldri sperren i domenet.
 * Denne testen sikrer at domenet selv ikke lar en behandling uten meldeperioder gå til beslutning.
 */
class MeldekortUnderBehandlingUtenMeldeperioderTest {

    @Test
    fun `behandling uten meldeperioder kan ikke sendes til beslutning`() {
        val saksbehandler = ObjectMother.saksbehandler()
        val behandling = ObjectMother.meldekortUnderBehandling(saksbehandler = saksbehandler.navIdent)
            .copy(meldeperioder = null)

        behandling.sendTilBeslutter(
            kommando = ObjectMother.sendMeldekortTilBeslutterKommando(
                sakId = behandling.sakId,
                meldekortId = behandling.id,
                saksbehandler = saksbehandler,
            ),
            clock = ObjectMother.clock,
        ) shouldBe KanIkkeSendeMeldekortbehandlingTilBeslutter.IngenMeldeperioder.left()
    }
}
