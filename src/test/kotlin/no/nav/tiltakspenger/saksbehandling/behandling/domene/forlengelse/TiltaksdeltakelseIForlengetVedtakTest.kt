package no.nav.tiltakspenger.saksbehandling.behandling.domene.forlengelse

import io.kotest.matchers.shouldBe
import no.nav.tiltakspenger.libs.dato.april
import no.nav.tiltakspenger.libs.dato.februar
import no.nav.tiltakspenger.libs.dato.januar
import no.nav.tiltakspenger.libs.dato.juni
import no.nav.tiltakspenger.libs.dato.mars
import no.nav.tiltakspenger.libs.periode.til
import no.nav.tiltakspenger.saksbehandling.behandling.domene.AntallDagerForMeldeperiode
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.TiltakDeltakerstatus
import org.junit.jupiter.api.Test

class TiltaksdeltakelseIForlengetVedtakTest {

    @Test
    fun `hver tiltaksdeltakelse forlenges fra dagen etter den sist var innvilget, sist innvilget først`() {
        val tidligInnvilget = ObjectMother.tiltaksdeltakelse(1.januar(2025) til 30.juni(2025))
        val forkortet = ObjectMother.tiltaksdeltakelse(1.januar(2025) til 30.juni(2025))
        val sistInnvilget = ObjectMother.tiltaksdeltakelse(1.januar(2025) til 30.juni(2025))
        val innvilgelsesperioder = ObjectMother.innvilgelsesperioder(
            ObjectMother.innvilgelsesperiode(1.januar(2025) til 15.januar(2025), tidligInnvilget, AntallDagerForMeldeperiode(4)),
            ObjectMother.innvilgelsesperiode(16.januar(2025) til 31.januar(2025), tidligInnvilget, AntallDagerForMeldeperiode(6)),
            ObjectMother.innvilgelsesperiode(1.februar(2025) til 28.februar(2025), forkortet),
            ObjectMother.innvilgelsesperiode(1.mars(2025) til 31.mars(2025), sistInnvilget, AntallDagerForMeldeperiode(10)),
        )
        val saksopplysninger = ObjectMother.saksopplysninger(
            fom = 1.januar(2025),
            tom = 30.juni(2025),
            tiltaksdeltakelse = listOf(
                tidligInnvilget,
                forkortet.copy(periode = 1.januar(2025) til 28.februar(2025)),
                sistInnvilget,
            ),
        )

        innvilgelsesperioder.tiltaksdeltakelserIForlengetVedtak(
            gjeldendeSlutt = 1.januar(2025) til 31.mars(2025),
            saksopplysninger = saksopplysninger,
        ) shouldBe listOf(
            TiltaksdeltakelseIForlengetVedtak(sistInnvilget.internDeltakelseId, listOf(1.mars(2025) til 31.mars(2025)), 1.april(2025), true),
            TiltaksdeltakelseIForlengetVedtak(forkortet.internDeltakelseId, listOf(1.februar(2025) til 28.februar(2025)), 1.mars(2025), false),
            TiltaksdeltakelseIForlengetVedtak(tidligInnvilget.internDeltakelseId, listOf(1.januar(2025) til 31.januar(2025)), 1.februar(2025), true),
        )
    }

    @Test
    fun `tiltaksdeltakelsene forlenges tidligst fra den gjeldende slutten av vedtaket, og periodene avgrenses til den`() {
        val deltakelse = ObjectMother.tiltaksdeltakelse(1.januar(2025) til 30.juni(2025))
        val innvilgelsesperioder = ObjectMother.innvilgelsesperioder(
            ObjectMother.innvilgelsesperiode(1.januar(2025) til 31.januar(2025), deltakelse),
            ObjectMother.innvilgelsesperiode(1.februar(2025) til 31.mars(2025), ObjectMother.tiltaksdeltakelse(1.januar(2025) til 30.juni(2025))),
        )
        val saksopplysninger = ObjectMother.saksopplysninger(fom = 1.januar(2025), tom = 30.juni(2025), tiltaksdeltakelse = listOf(deltakelse))

        innvilgelsesperioder.tiltaksdeltakelserIForlengetVedtak(
            gjeldendeSlutt = 15.januar(2025) til 31.mars(2025),
            saksopplysninger = saksopplysninger,
        ).last() shouldBe TiltaksdeltakelseIForlengetVedtak(deltakelse.internDeltakelseId, listOf(15.januar(2025) til 31.januar(2025)), 1.februar(2025), true)

        innvilgelsesperioder.tiltaksdeltakelserIForlengetVedtak(
            gjeldendeSlutt = 1.mars(2025) til 31.mars(2025),
            saksopplysninger = saksopplysninger,
        ).last() shouldBe TiltaksdeltakelseIForlengetVedtak(deltakelse.internDeltakelseId, emptyList(), 1.mars(2025), true)
    }

    @Test
    fun `tiltaksdeltakelser som ikke kan innvilges, kan ikke forlenges, selv om datoene varer etter vedtaket`() {
        val deltakelse = ObjectMother.tiltaksdeltakelse(1.januar(2025) til 30.juni(2025))
        val innvilgelsesperioder = ObjectMother.innvilgelsesperioder(
            ObjectMother.innvilgelsesperiode(1.januar(2025) til 31.mars(2025), deltakelse),
        )
        val saksopplysninger = ObjectMother.saksopplysninger(
            fom = 1.januar(2025),
            tom = 30.juni(2025),
            tiltaksdeltakelse = listOf(deltakelse.copy(deltakelseStatus = TiltakDeltakerstatus.IkkeAktuell)),
        )

        innvilgelsesperioder.tiltaksdeltakelserIForlengetVedtak(
            gjeldendeSlutt = null,
            saksopplysninger = saksopplysninger,
        ) shouldBe listOf(
            TiltaksdeltakelseIForlengetVedtak(deltakelse.internDeltakelseId, listOf(1.januar(2025) til 31.mars(2025)), 1.april(2025), false),
        )
    }
}
