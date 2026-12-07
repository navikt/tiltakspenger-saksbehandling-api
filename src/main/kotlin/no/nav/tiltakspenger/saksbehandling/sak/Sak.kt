package no.nav.tiltakspenger.saksbehandling.sak

import arrow.core.Either
import arrow.core.getOrElse
import arrow.core.left
import arrow.core.right
import no.nav.tiltakspenger.libs.common.BehandlingId
import no.nav.tiltakspenger.libs.common.MeldekortId
import no.nav.tiltakspenger.libs.common.RammebehandlingId
import no.nav.tiltakspenger.libs.common.SakId
import no.nav.tiltakspenger.libs.common.Saksnummer
import no.nav.tiltakspenger.libs.common.VedtakId
import no.nav.tiltakspenger.libs.common.personopplysning.Fnr
import no.nav.tiltakspenger.libs.meldekort.MeldeperiodeKjedeId
import no.nav.tiltakspenger.libs.periodisering.Periodisering
import no.nav.tiltakspenger.saksbehandling.barnetillegg.AntallBarn
import no.nav.tiltakspenger.saksbehandling.behandling.domene.AttesterbarBehandling
import no.nav.tiltakspenger.saksbehandling.behandling.domene.Behandlinger
import no.nav.tiltakspenger.saksbehandling.behandling.domene.Rammebehandling
import no.nav.tiltakspenger.saksbehandling.behandling.domene.Rammebehandlinger
import no.nav.tiltakspenger.saksbehandling.behandling.domene.Revurdering
import no.nav.tiltakspenger.saksbehandling.behandling.domene.Søknadsbehandling
import no.nav.tiltakspenger.saksbehandling.behandling.domene.avbryt.AvbrytRammebehandlingKommando
import no.nav.tiltakspenger.saksbehandling.behandling.domene.avbryt.KunneIkkeAvbryteBehandling
import no.nav.tiltakspenger.saksbehandling.behandling.domene.avbryt.avbryt
import no.nav.tiltakspenger.saksbehandling.behandling.domene.saksopplysninger.TiltaksdeltakelseDetErSøktTiltakspengerFor
import no.nav.tiltakspenger.saksbehandling.behandling.domene.saksopplysninger.Tiltaksdeltakelser
import no.nav.tiltakspenger.saksbehandling.behandling.domene.saksopplysninger.TiltaksdeltakelserDetErSøktTiltakspengerFor
import no.nav.tiltakspenger.saksbehandling.beregning.MeldeperiodeBeregningerVedtatt
import no.nav.tiltakspenger.saksbehandling.klage.domene.Klagevedtaksliste
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.brukersmeldekort.BrukersMeldekort
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.MeldekortBehandletAutomatisk
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.MeldekortUnderBehandling
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.Meldekortbehandling
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.Meldekortbehandlinger
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortvedtak.Meldekortvedtak
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortvedtak.Meldekortvedtaksliste
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldeperiode.Meldeperiode
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldeperiode.MeldeperiodeKjeder
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldeperiode.genererMeldeperioderOgOppdaterKjeder
import no.nav.tiltakspenger.saksbehandling.søknad.domene.Søknad
import no.nav.tiltakspenger.saksbehandling.tilbakekreving.domene.TilbakekrevingBehandling
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.domene.tiltakshistorikk.Tiltakshistorikkinnslag
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.Utbetalinger
import no.nav.tiltakspenger.saksbehandling.vedtak.Rammevedtak
import no.nav.tiltakspenger.saksbehandling.vedtak.Rammevedtaksliste
import no.nav.tiltakspenger.saksbehandling.vedtak.Vedtaksliste
import java.time.Clock
import java.time.LocalDateTime

data class Sak(
    val id: SakId,
    val fnr: Fnr,
    val saksnummer: Saksnummer,
    val behandlinger: Behandlinger,
    val vedtaksliste: Vedtaksliste,
    val meldeperiodeKjeder: MeldeperiodeKjeder,
    val brukersMeldekort: List<BrukersMeldekort>,
    val søknader: List<Søknad>,
    val tilbakekrevinger: List<TilbakekrevingBehandling>,
    val kanSendeInnHelgForMeldekort: Boolean,
    /** Innhentet tiltakshistorikk for sakens tiltaksdeltakelser, sortert etter når den ble innhentet. */
    val tiltakshistorikk: List<Tiltakshistorikkinnslag>,
) {
    val utbetalinger: Utbetalinger by lazy {
        Utbetalinger(
            rammevedtaksliste.utbetalinger
                .plus(meldekortvedtaksliste.utbetalinger)
                .sortedBy { it.opprettet },
        )
    }
    val rammevedtaksliste: Rammevedtaksliste = vedtaksliste.rammevedtaksliste
    val meldekortvedtaksliste: Meldekortvedtaksliste = vedtaksliste.meldekortvedtaksliste
    val klagevedtaksliste: Klagevedtaksliste = vedtaksliste.klagevedtaksliste
    val rammebehandlinger: Rammebehandlinger = behandlinger.rammebehandlinger
    val meldekortbehandlinger: Meldekortbehandlinger = behandlinger.meldekortbehandlinger

    val meldeperiodeBeregninger: MeldeperiodeBeregningerVedtatt by lazy {
        vedtaksliste.meldeperiodeBeregninger
    }

    /**
     * Nåtilstand.
     * Tar utgangspunkt i tidslinja på saken og henter den første innvilget dagen.
     */
    val førsteDagSomGirRett = rammevedtaksliste.førsteDagSomGirRett

    /**
     * Nåtilstand.
     * Tar utgangspunkt i tidslinja på saken og henter den siste innvilget dagen.
     */
    val sisteDagSomGirRett = rammevedtaksliste.sisteDagSomGirRett

    val revurderinger = rammebehandlinger.revurderinger

    val barnetilleggsperioder: Periodisering<AntallBarn> by lazy { rammevedtaksliste.barnetilleggsperioder }

    /** Et førstegangsvedtak defineres som den første søknadsbehandlingen som førte til innvilgelse. */
    val harFørstegangsvedtak: Boolean by lazy { this.vedtaksliste.harFørstegangsvedtak }

    /**
     * Tidspunktet for det sist opprettede ramme- eller meldekortvedtaket på saken, eller `null` dersom saken ikke har noen slike vedtak ennå.
     * Brukes blant annet til å avgjøre om saken må sendes til meldekort-api på nytt fordi det har kommet nye vedtak siden forrige sending.
     */
    val nyesteRammeEllerMeldekortvedtakOpprettet: LocalDateTime? =
        vedtaksliste.nyesteRammeEllerMeldekortvedtakOpprettet

    val tiltaksdeltakelserDetErSøktTiltakspengerFor by lazy {
        TiltaksdeltakelserDetErSøktTiltakspengerFor(
            this.søknader.mapNotNull { søknad ->
                søknad.tiltak?.let { tiltak ->
                    TiltaksdeltakelseDetErSøktTiltakspengerFor(tiltak, søknad.mottatt)
                }
            },
        )
    }

    /** Null når saken verken har søknad med tiltak eller rammevedtak. */
    val behandlingsgrunnlagsperioder: Behandlingsgrunnlagsperioder? by lazy {
        Behandlingsgrunnlagsperioder.fra(tiltaksdeltakelserDetErSøktTiltakspengerFor, rammevedtaksliste)
    }

    fun hentMeldekortbehandling(meldekortId: MeldekortId): Meldekortbehandling? {
        return meldekortbehandlinger.hentMeldekortbehandling(meldekortId)
    }

    fun hentSisteMeldeperiodeForKjede(kjedeId: MeldeperiodeKjedeId): Meldeperiode {
        return meldeperiodeKjeder.hentSisteMeldeperiodeForKjede(kjedeId)
    }

    fun hentRammebehandling(rammebehandlingId: RammebehandlingId): Rammebehandling? =
        rammebehandlinger.hentRammebehandling(rammebehandlingId)

    fun hentAttesterbarBehandling(behandlingId: BehandlingId): AttesterbarBehandling? = when (behandlingId) {
        is RammebehandlingId -> hentRammebehandling(behandlingId)
        is MeldekortId -> hentMeldekortbehandling(behandlingId)
        else -> null
    }

    fun hentTilbakekrevingForRammebehandling(id: RammebehandlingId): TilbakekrevingBehandling? {
        return utbetalinger.hentUtbetalingForRammebehandling(id)?.let { utbetaling ->
            tilbakekrevinger.singleOrNull { it.utbetalingId == utbetaling.id }
        }
    }

    fun hentTilbakekrevingForMeldekortbehandling(id: MeldekortId): TilbakekrevingBehandling? {
        return utbetalinger.hentUtbetalingForMeldekort(id)?.let { utbetaling ->
            tilbakekrevinger.singleOrNull { it.utbetalingId == utbetaling.id }
        }
    }

    fun harSoknadUnderBehandling(): Boolean {
        val avsluttedeSoknadsbehandlinger = rammebehandlinger
            .filterIsInstance<Søknadsbehandling>()
            .filter { it.erAvsluttet }

        val apneSoknader = søknader.filterNot { it.erAvbrutt }

        return apneSoknader.any { soknad ->
            avsluttedeSoknadsbehandlinger.find { it.søknad.id == soknad.id } == null ||
                rammebehandlinger.åpneSøknadsbehandlinger.find { it.søknad.id == soknad.id } != null
        }
    }

    fun erSisteVersjonAvMeldeperiode(meldeperiode: Meldeperiode): Boolean {
        return meldeperiodeKjeder.erSisteVersjonAvMeldeperiode(meldeperiode)
    }

    fun harSisteMeldeperiodeVersjoner(meldekortbehandlingId: MeldekortId): Boolean {
        return hentMeldekortbehandling(meldekortbehandlingId)!!.meldeperioder.orEmpty().all {
            erSisteVersjonAvMeldeperiode(it.meldeperiode)
        }
    }

    fun avbrytSøknadOgBehandling(
        command: AvbrytRammebehandlingKommando,
        avbruttTidspunkt: LocalDateTime,
    ): Either<KunneIkkeAvbryteBehandling, Triple<Sak, Søknad?, Rammebehandling>> {
        val rammebehandling: Rammebehandling = this.hentRammebehandling(command.behandlingId)
            ?: return KunneIkkeAvbryteBehandling.FantIkkeBehandling(command.behandlingId).left()
        if (rammebehandling is Revurdering && rammebehandling.harNyeAutomatiskOpprettedeGrunner(command.antallVisteAutomatiskOpprettedeGrunner)) {
            return KunneIkkeAvbryteBehandling.HarNyeAutomatiskOpprettedeGrunner(
                behandlingId = rammebehandling.id,
                antallViste = command.antallVisteAutomatiskOpprettedeGrunner,
                antall = rammebehandling.automatiskOpprettedeGrunner!!.grunner.size,
            ).left()
        }
        val skalAvbryteSøknad =
            rammebehandling is Søknadsbehandling && this.rammebehandlinger.filter { it.id != rammebehandling.id }
                .none { it is Søknadsbehandling && it.søknad.id == rammebehandling.søknad.id && !it.erAvbrutt }
        val avbruttBehandling = rammebehandling.avbryt(
            avbruttAv = command.avsluttetAv,
            begrunnelse = command.begrunnelse,
            tidspunkt = avbruttTidspunkt,
            skalAvbryteSøknad = skalAvbryteSøknad,
        ).getOrElse { return it.left() }
        val avbruttSøknad = if (skalAvbryteSøknad) (avbruttBehandling as Søknadsbehandling).søknad else null

        val oppdatertSak = this.copy(
            søknader = if (avbruttSøknad != null) oppdaterSøknad(avbruttSøknad) else this.søknader,
            behandlinger = this.behandlinger.oppdaterRammebehandling(avbruttBehandling),
        )
        return Triple(oppdatertSak, avbruttSøknad, avbruttBehandling).right()
    }

    fun oppdaterSøknad(søknad: Søknad): List<Søknad> {
        require(this.søknader.count { it.id == søknad.id } == 1) { "Søknad med id ${søknad.id} finnes ikke på saken og kan derfor ikke oppdateres." }
        return this.søknader.map {
            if (it.id == søknad.id) søknad else it
        }
    }

    fun genererMeldeperioder(clock: Clock): Pair<Sak, List<Meldeperiode>> {
        return this.meldeperiodeKjeder
            .genererMeldeperioderOgOppdaterKjeder(this.rammevedtaksliste, clock)
            .getOrElse { throw IllegalStateException("Kunne ikke generere meldeperioder for sak ${this.id}: $it") }
            .let { this.copy(meldeperiodeKjeder = it.first) to it.second }
    }

    fun leggTilSøknad(søknad: Søknad): Sak {
        require(this.søknader.none { it.id == søknad.id }) { "Søknad med id ${søknad.id} finnes allerede på saken." }
        return this.copy(søknader = this.søknader + søknad)
    }

    fun leggTilSøknadsbehandling(behandling: Søknadsbehandling): Sak {
        return this.copy(behandlinger = this.behandlinger.leggTilSøknadsbehandling(behandling))
    }

    fun leggTilRevurdering(revurdering: Revurdering): Sak {
        return this.copy(behandlinger = this.behandlinger.leggTilRevurdering(revurdering))
    }

    fun leggTilMeldekortbehandling(behandling: MeldekortUnderBehandling): Sak {
        return this.copy(behandlinger = this.behandlinger.leggTilMeldekortUnderBehandling(behandling))
    }

    fun leggTilMeldekortbehandling(behandling: MeldekortBehandletAutomatisk): Sak {
        return this.copy(
            behandlinger = this.behandlinger.leggTilMeldekortBehandletAutomatisk(behandling),
            brukersMeldekort = this.brukersMeldekort.oppdaterMed(behandling),
        )
    }

    // TODO jah: Bør kun oppdatere den behandlingen som er endret, ikke hele settet
    fun oppdaterMeldekortbehandlinger(behandlinger: Meldekortbehandlinger): Sak {
        return this.copy(behandlinger = this.behandlinger.copy(meldekortbehandlinger = behandlinger))
    }

    /** Sakens meldekort fra bruker oppdateres med behandlingens versjon, slik at markeringen fra en iverksettelse også gjelder saken. */
    fun oppdaterMeldekortbehandling(behandling: Meldekortbehandling): Sak {
        return this.copy(
            behandlinger = this.behandlinger.oppdaterMeldekortbehandling(behandling),
            brukersMeldekort = this.brukersMeldekort.oppdaterMed(behandling),
        )
    }

    private fun List<BrukersMeldekort>.oppdaterMed(behandling: Meldekortbehandling): List<BrukersMeldekort> {
        val behandlingensMeldekort = behandling.meldeperioder?.brukersMeldekort.orEmpty().associateBy { it.id }
        return this.map { behandlingensMeldekort[it.id] ?: it }
    }

    /**
     * Oppdaterer også klagebehandlinger dersom rammebehandlingen har en koblet klagebehandling.
     */
    fun oppdaterRammebehandling(behandling: Rammebehandling): Sak {
        return this.copy(behandlinger = this.behandlinger.oppdaterRammebehandling(behandling))
    }

    fun leggTilMeldekortvedtak(vedtak: Meldekortvedtak): Sak {
        return this.copy(vedtaksliste = this.vedtaksliste.leggTilMeldekortvedtak(vedtak))
    }

    fun leggTilRammevedtak(vedtak: Rammevedtak): Sak {
        return this.copy(vedtaksliste = this.vedtaksliste.leggTilRammevedtak(vedtak))
    }

    fun hentRammevedtakForId(rammevedtakId: VedtakId): Rammevedtak {
        return rammevedtaksliste.hentRammevedtakForId(rammevedtakId)
    }

    fun oppdaterKanSendeInnHelgForMeldekort(kanSendeInnHelgForMeldekort: Boolean): Sak =
        this.copy(kanSendeInnHelgForMeldekort = kanSendeInnHelgForMeldekort)

    // Et meldeperiode har ikke informasjon om tiltaksdeltakelsen, så vi må hente det fra rammevedtakene som gjelder for dette meldekortvedtaket.
    // Det er mulig at flere rammevedtak gjelder for samme meldekortvedtak, f.eks. ved revurdering.
    // Ved flere rammevedtak kan de inneholde de samme tiltaksdeltakelsene.
    // Derfor må vi gruppere på internDeltakelseId og ta den nyeste.
    fun hentNyesteTiltaksdeltakelserForRammevedtakIder(rammevedtakIder: List<VedtakId>): Tiltaksdeltakelser =
        rammevedtakIder
            .map { this.hentRammevedtakForId(it) }
            .mapNotNull { vedtak -> vedtak.valgteTiltaksdeltakelser?.let { vedtak.opprettet to it } }
            .flatMap { (opprettet, deltakelser) -> deltakelser.verdier.flatten().map { opprettet to it } }
            .groupBy { it.second.internDeltakelseId }
            .map { (_, verdi) -> verdi.maxBy { it.first }.second }
            .let { Tiltaksdeltakelser(it) }

    init {
        val meldekortbehandlingerMedKlagebehandling = this.meldekortbehandlinger.filter { it.klagebehandling != null }

        require(
            meldekortbehandlingerMedKlagebehandling.all { meldekortbehandling ->
                this.meldekortvedtaksliste.any { it.id == meldekortbehandling.klagebehandling!!.formkrav.vedtakDetKlagesPå }
            },
        ) {
            "Fant meldekortbehandling med klagebehandling uten tilhørende meldekortvedtak på saken. sakId=$id, saksnummer=$saksnummer"
        }
    }
}
