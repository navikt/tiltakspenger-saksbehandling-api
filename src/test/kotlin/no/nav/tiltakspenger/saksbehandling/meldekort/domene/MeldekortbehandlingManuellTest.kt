package no.nav.tiltakspenger.saksbehandling.meldekort.domene

import io.kotest.matchers.equality.shouldBeEqualToIgnoringFields
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import no.nav.tiltakspenger.libs.common.NonBlankString
import no.nav.tiltakspenger.libs.common.fixedClock
import no.nav.tiltakspenger.libs.common.getOrFail
import no.nav.tiltakspenger.libs.common.nå
import no.nav.tiltakspenger.saksbehandling.felles.Attestering
import no.nav.tiltakspenger.saksbehandling.felles.Begrunnelse
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.MeldekortUnderBehandling
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.MeldekortbehandlingStatus
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother
import org.junit.jupiter.api.Test

class MeldekortbehandlingManuellTest {
    @Test
    fun `underkjenner en MeldekortBehandlet`() {
        val meldekortBehandlet = ObjectMother.meldekortBehandletManuelt(
            status = MeldekortbehandlingStatus.UNDER_BESLUTNING,
            iverksattTidspunkt = null,
            beslutter = ObjectMother.beslutter().navIdent,
            opprettet = nå(fixedClock),
            begrunnelse = Begrunnelse.create("asdf"),
        )

        val actual = meldekortBehandlet.underkjenn(
            meldingTilSaksbehandler = NonBlankString.create("skal ikke kunne underkjenne"),
            beslutter = ObjectMother.beslutter(),
            clock = fixedClock,
        )

        val expectedHendelse = Attestering.SendtTilbake(
            tidspunkt = nå(fixedClock),
            utførtAv = ObjectMother.beslutter().navIdent,
            meldingTilSaksbehandler = NonBlankString.create("skal ikke kunne underkjenne"),
        )

        actual.getOrFail().let {
            it.shouldBeInstanceOf<MeldekortUnderBehandling>()
            it.attesteringer.size shouldBe 1
            it.attesteringer.first().shouldBeEqualToIgnoringFields(expectedHendelse, Attestering.SendtTilbake::id)
            it.erUnderkjent shouldBe true
            it.begrunnelse shouldBe Begrunnelse.create("asdf")
            it.beslutter shouldBe ObjectMother.beslutter().navIdent
        }
    }
}
