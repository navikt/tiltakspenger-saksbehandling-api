package no.nav.tiltakspenger.saksbehandling.behandling.domene.saksopplysninger

import io.kotest.matchers.shouldBe
import no.nav.tiltakspenger.libs.dato.februar
import no.nav.tiltakspenger.libs.dato.januar
import no.nav.tiltakspenger.libs.dato.juni
import no.nav.tiltakspenger.libs.dato.november
import no.nav.tiltakspenger.libs.periode.Periode
import no.nav.tiltakspenger.libs.periode.til
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother
import no.nav.tiltakspenger.saksbehandling.ytelser.domene.Ytelse
import no.nav.tiltakspenger.saksbehandling.ytelser.domene.Ytelsetype
import org.junit.jupiter.api.Test

class HarAndreYtelserEnnTiltakspengerSomOverlapperTest {

    private val sjekkperiode: Periode = 1.januar(2023) til 31.januar(2023)

    private fun saksopplysningerMed(ytelser: List<Ytelse>): Saksopplysninger = ObjectMother.saksopplysninger(
        ytelser = Ytelser.fromList(
            ytelser = ytelser,
            oppslagsperiode = sjekkperiode,
            oppslagstidspunkt = 1.januar(2023).atStartOfDay(),
        ),
    )

    @Test
    fun `ukjent ytelse som overlapper regnes som en annen ytelse`() {
        val saksopplysninger = saksopplysningerMed(
            listOf(
                Ytelse.Ukjent(kildetekst = "Økonomisk sosialhjelp", perioder = listOf(10.januar(2023) til 20.januar(2023))),
            ),
        )

        saksopplysninger.harAndreYtelserEnnTiltakspengerSomOverlapper(sjekkperiode) shouldBe true
    }

    @Test
    fun `tiltakspenger regnes ikke som en annen ytelse`() {
        val saksopplysninger = saksopplysningerMed(
            listOf(
                Ytelse.Kjent(ytelsetype = Ytelsetype.TILTAKSPENGER, kildetekst = "Tiltakspenger", perioder = listOf(10.januar(2023) til 20.januar(2023))),
            ),
        )

        saksopplysninger.harAndreYtelserEnnTiltakspengerSomOverlapper(sjekkperiode) shouldBe false
    }

    @Test
    fun `en annen kjent ytelse som overlapper regnes som en annen ytelse`() {
        val saksopplysninger = saksopplysningerMed(
            listOf(
                Ytelse.Kjent(ytelsetype = Ytelsetype.DAGPENGER, kildetekst = "Dagpenger", perioder = listOf(10.januar(2023) til 20.januar(2023))),
            ),
        )

        saksopplysninger.harAndreYtelserEnnTiltakspengerSomOverlapper(sjekkperiode) shouldBe true
    }

    @Test
    fun `ytelse uten overlapp regnes ikke med`() {
        val saksopplysninger = saksopplysningerMed(
            listOf(
                Ytelse.Kjent(ytelsetype = Ytelsetype.DAGPENGER, kildetekst = "Dagpenger", perioder = listOf(1.februar(2023) til 28.februar(2023))),
            ),
        )

        saksopplysninger.harAndreYtelserEnnTiltakspengerSomOverlapper(sjekkperiode) shouldBe false
    }

    @Test
    fun `overlapp i én av flere perioder regnes med`() {
        val saksopplysninger = saksopplysningerMed(
            listOf(
                Ytelse.Kjent(
                    ytelsetype = Ytelsetype.DAGPENGER,
                    kildetekst = "Dagpenger",
                    perioder = listOf(
                        1.november(2022) til 30.november(2022),
                        15.januar(2023) til 15.februar(2023),
                    ),
                ),
            ),
        )

        saksopplysninger.harAndreYtelserEnnTiltakspengerSomOverlapper(sjekkperiode) shouldBe true
    }

    @Test
    fun `ytelse fram i tid som overlapper regnes med`() {
        // Ytelsen starter etter oppslagstidspunktet 1. januar 2023 og varer forbi sjekkperioden.
        val saksopplysninger = saksopplysningerMed(
            listOf(
                Ytelse.Kjent(ytelsetype = Ytelsetype.DAGPENGER, kildetekst = "Dagpenger", perioder = listOf(15.januar(2023) til 30.juni(2023))),
            ),
        )

        saksopplysninger.harAndreYtelserEnnTiltakspengerSomOverlapper(sjekkperiode) shouldBe true
    }
}
