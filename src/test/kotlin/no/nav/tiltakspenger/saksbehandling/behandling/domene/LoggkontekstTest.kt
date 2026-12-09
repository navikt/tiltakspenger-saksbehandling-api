package no.nav.tiltakspenger.saksbehandling.behandling.domene

import io.kotest.matchers.shouldBe
import no.nav.tiltakspenger.libs.common.CorrelationId
import no.nav.tiltakspenger.libs.common.RammebehandlingId
import no.nav.tiltakspenger.libs.common.SakId
import no.nav.tiltakspenger.libs.common.Saksnummer
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother
import org.junit.jupiter.api.Test

class LoggkontekstTest {
    private val sakId = SakId.random()
    private val behandlingId = RammebehandlingId.random()
    private val saksnummer = Saksnummer("202501011001")

    private fun behandling(
        saksbehandler: String?,
        beslutter: String?,
    ): AttesterbarBehandling = object : AttesterbarBehandling by ObjectMother.nyRammevedtakInnvilgelse().rammebehandling {
        override val sakId: SakId = this@LoggkontekstTest.sakId
        override val saksnummer: Saksnummer = this@LoggkontekstTest.saksnummer
        override val id: RammebehandlingId = behandlingId
        override val saksbehandler: String? = saksbehandler
        override val beslutter: String? = beslutter
    }

    @Test
    fun `tar med alle feltene når de finnes`() {
        val correlationId = CorrelationId.generate()

        behandling(saksbehandler = "Z111111", beslutter = "Z222222").loggkontekst(correlationId) shouldBe
            "sakId: $sakId, saksnummer: 202501011001, behandlingId: $behandlingId, saksbehandler: Z111111, beslutter: Z222222, correlationId: $correlationId"
    }

    @Test
    fun `utelater feltene som mangler`() {
        behandling(saksbehandler = null, beslutter = null).loggkontekst() shouldBe
            "sakId: $sakId, saksnummer: 202501011001, behandlingId: $behandlingId"
    }
}
