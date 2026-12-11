package no.nav.tiltakspenger.saksbehandling.meldekort.domene

import io.kotest.matchers.shouldBe
import no.nav.tiltakspenger.libs.common.fixedClock
import no.nav.tiltakspenger.libs.common.nå
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.MeldekortbehandlingStatus
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.avbryt.avbrytIkkeRettTilTiltakspenger
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother
import org.junit.jupiter.api.Test

class MeldekortbehandlingAvbrytTest {

    /**
     * En akkumulator som ingen har tatt, avbrytes automatisk når en revurdering fjerner retten i hele perioden.
     * Den avbrutte behandlingen samler ikke lenger meldekort, og skal ikke vises som en akkumulator.
     */
    @Test
    fun `avbrutt akkumulator er ikke lenger en akkumulator`() {
        val akkumulator = ObjectMother.meldekortUnderBehandling(
            saksbehandler = null,
            status = MeldekortbehandlingStatus.KLAR_TIL_BEHANDLING,
            erAkkumulator = true,
        )

        val avbrutt = akkumulator.avbrytIkkeRettTilTiltakspenger(tidspunkt = nå(fixedClock))

        avbrutt.status shouldBe MeldekortbehandlingStatus.AVBRUTT
        avbrutt.erAkkumulator shouldBe false
    }
}
