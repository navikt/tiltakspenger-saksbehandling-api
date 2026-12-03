package no.nav.tiltakspenger.saksbehandling.lokal.søknad.service

import kotlinx.coroutines.runBlocking
import no.nav.tiltakspenger.libs.common.CorrelationId
import no.nav.tiltakspenger.libs.common.Saksnummer
import no.nav.tiltakspenger.libs.common.personopplysning.Fnr
import no.nav.tiltakspenger.libs.common.random
import no.nav.tiltakspenger.libs.dato.april
import no.nav.tiltakspenger.libs.periode.Periode
import no.nav.tiltakspenger.libs.periode.til
import no.nav.tiltakspenger.saksbehandling.behandling.service.SøknadService
import no.nav.tiltakspenger.saksbehandling.behandling.service.sak.SakService
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother
import no.nav.tiltakspenger.saksbehandling.søknad.domene.BarnetilleggFraSøknad
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.TiltaksdeltakerRepo

/** Lager innvilgbare søknader for lokal kjøring. */
class LokalSøknadService(
    private val sakService: SakService,
    private val søknadService: SøknadService,
    private val tiltaksdeltakerRepo: TiltaksdeltakerRepo,
) {
    fun nySakMedNySøknad(
        deltakelsesperiode: Periode? = null,
        barnetillegg: List<BarnetilleggFraSøknad> = emptyList(),
    ): Saksnummer = nySøknadForFnr(Fnr.random(), deltakelsesperiode, barnetillegg)

    fun nySøknadForFnr(
        fnr: Fnr,
        deltakelsesperiode: Periode? = null,
        barnetillegg: List<BarnetilleggFraSøknad> = emptyList(),
    ): Saksnummer {
        val periode = deltakelsesperiode ?: 1.til(10.april(2025))

        return runBlocking {
            val (sak, _) = sakService.hentEllerOpprettSak(fnr, CorrelationId.generate())
            val søknad = ObjectMother.nyInnvilgbarSøknad(
                fnr = fnr,
                sakId = sak.id,
                saksnummer = sak.saksnummer,
                periode = periode,
                barnetillegg = barnetillegg,
            )

            // Søknadstiltaket peker på tiltaksdeltakeren, så den må finnes før søknaden lagres.
            tiltaksdeltakerRepo.lagre(
                eksternId = søknad.tiltak.id,
                id = søknad.tiltak.tiltaksdeltakerId,
                tiltakskode = "GRUPPEAMO",
                sakId = sak.id,
            )

            søknadService.nySøknad(søknad = søknad)

            sak.saksnummer
        }
    }
}
