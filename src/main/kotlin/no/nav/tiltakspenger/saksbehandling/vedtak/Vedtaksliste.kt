package no.nav.tiltakspenger.saksbehandling.vedtak

import no.nav.tiltakspenger.libs.common.RammebehandlingId
import no.nav.tiltakspenger.libs.common.SakId
import no.nav.tiltakspenger.libs.common.Saksnummer
import no.nav.tiltakspenger.libs.common.SøknadId
import no.nav.tiltakspenger.libs.common.VedtakId
import no.nav.tiltakspenger.libs.common.nonDistinctBy
import no.nav.tiltakspenger.libs.common.personopplysning.Fnr
import no.nav.tiltakspenger.libs.periode.Periode
import no.nav.tiltakspenger.saksbehandling.behandling.domene.Behandling
import no.nav.tiltakspenger.saksbehandling.behandling.domene.Rammebehandling
import no.nav.tiltakspenger.saksbehandling.behandling.domene.Søknadsbehandling
import no.nav.tiltakspenger.saksbehandling.beregning.MeldeperiodeBeregningerVedtatt
import no.nav.tiltakspenger.saksbehandling.felles.singleOrNullOrThrow
import no.nav.tiltakspenger.saksbehandling.journalføring.JournalpostId
import no.nav.tiltakspenger.saksbehandling.klage.domene.Klagevedtak
import no.nav.tiltakspenger.saksbehandling.klage.domene.Klagevedtaksliste
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortvedtak.Meldekortvedtak
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortvedtak.Meldekortvedtaksliste
import no.nav.tiltakspenger.saksbehandling.omgjøring.OmgjørRammevedtak
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * En kombinasjon av [Meldekortvedtak], [Rammevedtak] og [Klagevedtak].
 */
data class Vedtaksliste(
    val rammevedtaksliste: Rammevedtaksliste,
    val meldekortvedtaksliste: Meldekortvedtaksliste,
    val klagevedtaksliste: Klagevedtaksliste,
) {
    val alle: List<Vedtak> by lazy {
        slåSammenVedtakslistene(rammevedtaksliste, meldekortvedtaksliste, klagevedtaksliste)
    }

    val fnr: Fnr? by lazy { alle.distinctBy { it.fnr }.map { it.fnr }.singleOrNullOrThrow() }
    val sakId: SakId? by lazy { alle.distinctBy { it.sakId }.map { it.sakId }.singleOrNullOrThrow() }
    val saksnummer: Saksnummer? by lazy {
        alle.distinctBy { it.saksnummer }.map { it.saksnummer }.singleOrNullOrThrow()
    }

    val avslagsvedtak: List<Rammevedtak> by lazy { rammevedtaksliste.avslagsvedtak }
    val avslåtteBehandlinger: List<Søknadsbehandling> by lazy {
        avslagsvedtak.map { it.rammebehandling as Søknadsbehandling }
    }

    val meldeperiodeBeregninger: MeldeperiodeBeregningerVedtatt by lazy {
        MeldeperiodeBeregningerVedtatt.fraVedtaksliste(this)
    }

    fun hentAvslåtteBehandlingerForSøknadId(søknadId: SøknadId): List<Søknadsbehandling> {
        return avslåtteBehandlinger.filter { it.søknad.id == søknadId }
    }

    val harFørstegangsvedtak: Boolean by lazy {
        rammevedtaksliste.harFørstegangsvedtak
    }

    /**
     * Tidspunktet for det sist opprettede vedtaket på saken (ramme- eller meldekortvedtak), eller `null` dersom det ikke finnes noen slike vedtak.
     * Klagevedtak er ikke inkludert, ettersom de ikke skal flagge saken for ny sending til meldekort-api.
     */
    val nyesteRammeEllerMeldekortvedtakOpprettet: LocalDateTime? =
        listOfNotNull(
            rammevedtaksliste.sisteVedtakOpprettet,
            meldekortvedtaksliste.sisteVedtakOpprettet,
        ).maxOrNull()

    fun harInnvilgetTiltakspengerPåDato(dato: LocalDate): Boolean {
        return rammevedtaksliste.harInnvilgetTiltakspengerPåDato(dato)
    }

    fun harInnvilgetTiltakspengerEtterDato(dato: LocalDate): Boolean {
        return rammevedtaksliste.harInnvilgetTiltakspengerEtterDato(dato)
    }

    /**
     * Legger til et rammevedtak i vedtaklisten og oppdaterer omgjortAvRammevedtak per vedtak
     */
    fun leggTilRammevedtak(rammevedtak: Rammevedtak): Vedtaksliste {
        return copy(rammevedtaksliste = rammevedtaksliste.leggTil(rammevedtak))
    }

    /**
     * Vedtakslista slik den så ut rett før [tidspunkt], uten vedtak opprettet på eller etter tidspunktet.
     */
    fun opprettetFør(tidspunkt: LocalDateTime): Vedtaksliste {
        return Vedtaksliste(
            rammevedtaksliste = rammevedtaksliste.opprettetFør(tidspunkt),
            meldekortvedtaksliste = Meldekortvedtaksliste(meldekortvedtaksliste.filter { it.opprettet.isBefore(tidspunkt) }),
            klagevedtaksliste = Klagevedtaksliste(klagevedtaksliste.filter { it.opprettet.isBefore(tidspunkt) }),
        )
    }

    fun leggTilMeldekortvedtak(meldekortvedtak: Meldekortvedtak): Vedtaksliste {
        return copy(meldekortvedtaksliste = meldekortvedtaksliste.leggTil(meldekortvedtak))
    }

    fun leggTilKlagevedtak(klagevedtak: Klagevedtak): Vedtaksliste {
        return copy(klagevedtaksliste = klagevedtaksliste.leggTil(klagevedtak))
    }

    /**
     * Tenkt kalt under behandlingen for å avgjøre hvilke rammevedtak som vil bli omgjort.
     * Husk og dobbeltsjekk denne ved iverksettelse.
     * @param vedtaksperiode Kan være en ren innvilgelse, et rent opphør eller en blanding.
     */
    fun finnRammevedtakSomOmgjøres(
        vedtaksperiode: Periode,
    ): OmgjørRammevedtak {
        return rammevedtaksliste.finnVedtakSomOmgjøres(vedtaksperiode)
    }

    fun hentRammevedtakForBehandlingId(behandlingId: RammebehandlingId): Rammevedtak {
        return rammevedtaksliste.hentVedtakForBehandlingId(behandlingId)
    }

    fun hentJournalpostIdForVedtakId(vedtakId: VedtakId): JournalpostId {
        return alle.single { it.id == vedtakId }.journalpostId!!
    }

    fun hentRammebehandlingForVedtakId(vedtakId: VedtakId): Rammebehandling {
        return rammevedtaksliste.hentRammevedtakForId(vedtakId).rammebehandling
    }

    fun hentBehandlingForVedtakId(vedtakId: VedtakId): Behandling {
        val vedtak = this.alle.single { it.id == vedtakId }

        return when (vedtak) {
            is Rammevedtak -> vedtak.rammebehandling
            is Meldekortvedtak -> vedtak.meldekortbehandling
            is Klagevedtak -> vedtak.behandling
            else -> throw IllegalStateException("Ukjent vedtakstype for vedtakId=$vedtakId")
        }
    }

    init {
        require(alle.nonDistinctBy { it.opprettet }.isEmpty()) {
            "Vedtakene i Vedtaksliste kan ikke ha samme opprettet-tidspunkt."
        }
        require(alle.nonDistinctBy { it.id }.isEmpty()) {
            "Vedtakene i Vedtaksliste må ha unike IDer."
        }
    }

    companion object {
        fun empty(): Vedtaksliste {
            return Vedtaksliste(
                rammevedtaksliste = Rammevedtaksliste.empty(),
                meldekortvedtaksliste = Meldekortvedtaksliste.empty(),
                klagevedtaksliste = Klagevedtaksliste.empty(),
            )
        }
    }
}

private fun slåSammenVedtakslistene(
    rammevedtaksliste: Rammevedtaksliste,
    meldekortvedtaksliste: Meldekortvedtaksliste,
    klagevedtaksliste: Klagevedtaksliste,
): List<Vedtak> {
    return (rammevedtaksliste.verdi + meldekortvedtaksliste + klagevedtaksliste.verdi).sortedBy { it.opprettet }
}
