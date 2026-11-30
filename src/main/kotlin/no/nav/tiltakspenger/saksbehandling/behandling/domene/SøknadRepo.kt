package no.nav.tiltakspenger.saksbehandling.behandling.domene

import no.nav.tiltakspenger.libs.common.SakId
import no.nav.tiltakspenger.libs.common.SøknadId
import no.nav.tiltakspenger.libs.common.personopplysning.Fnr
import no.nav.tiltakspenger.libs.persistering.domene.TransactionContext
import no.nav.tiltakspenger.saksbehandling.søknad.domene.InnvilgbarSøknad
import no.nav.tiltakspenger.saksbehandling.søknad.domene.Søknad
import no.nav.tiltakspenger.saksbehandling.søknad.domene.SøknadshendelseTilSøknadApi
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.TiltaksdeltakerId

interface SøknadRepo {
    fun lagre(
        søknad: Søknad,
        txContext: TransactionContext? = null,
    )

    fun finnSakIdForTiltaksdeltakelse(tiltaksdeltakerId: TiltaksdeltakerId): SakId?

    /**
     * Avbrytingen skjer alltid sammen med avbrytingen av rammebehandlingen, så [txContext] har ingen default.
     * Se «Ingen defaults i prod for testenes skyld» i AGENTS-backend.md.
     * TODO jah: Siden/hvis denne eies av behandlingen, bør den lagres sammen med behandlingen fra RammebehandlingPostgresRepo via en companion object-funksjon i SøknadPostgresRepo.
     *  Slett så dette interfacet.
     */
    fun lagreAvbruttSøknad(avbruttBehandling: Søknadsbehandling, txContext: TransactionContext)

    fun lagreGjenåpnetSøknad(søknad: Søknad, txContext: TransactionContext)

    fun oppdaterFnr(gammeltFnr: Fnr, nyttFnr: Fnr, context: TransactionContext?)

    fun hentUbehandledeSøknadIder(limit: Int): List<SøknadId>

    /** Henter søknaden kun dersom den fortsatt er ubehandlet (digital, ikke avbrutt og uten behandling). */
    fun hentUbehandletSøknad(søknadId: SøknadId): InnvilgbarSøknad?

    /**
     * Siste avbrudd eller gjenåpning for digitale søknader med hendelser som ikke er sendt til søknad-api ennå, eldst først.
     * Andre søknadstyper kom ikke fra søknad-api.
     */
    fun hentSøknadshendelserTilSøknadApi(limit: Int = 100): List<SøknadshendelseTilSøknadApi>

    /** Markerer de første [antallHendelser] hendelsene på søknaden som sendt til søknad-api. */
    fun markerSøknadshendelserSendtTilSøknadApi(søknadId: SøknadId, antallHendelser: Int)
}
