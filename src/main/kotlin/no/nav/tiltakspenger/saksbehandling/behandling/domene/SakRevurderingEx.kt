package no.nav.tiltakspenger.saksbehandling.behandling.domene

import arrow.core.Either
import arrow.core.getOrElse
import arrow.core.left
import arrow.core.right
import no.nav.tiltakspenger.libs.common.CorrelationId
import no.nav.tiltakspenger.libs.common.RammebehandlingId
import no.nav.tiltakspenger.libs.common.Saksbehandler
import no.nav.tiltakspenger.libs.common.VedtakId
import no.nav.tiltakspenger.libs.common.nå
import no.nav.tiltakspenger.saksbehandling.behandling.domene.saksopplysninger.HentSaksopplysninger
import no.nav.tiltakspenger.saksbehandling.behandling.domene.saksopplysninger.Saksopplysninger
import no.nav.tiltakspenger.saksbehandling.felles.krevSaksbehandlerRolle
import no.nav.tiltakspenger.saksbehandling.klage.domene.Klagebehandling
import no.nav.tiltakspenger.saksbehandling.klage.domene.hentKlagebehandling
import no.nav.tiltakspenger.saksbehandling.klage.domene.vurder.oppdaterBehandlingId
import no.nav.tiltakspenger.saksbehandling.omgjøring.OmgjørRammevedtak
import no.nav.tiltakspenger.saksbehandling.sak.Sak
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.domene.AutomatiskOpprettetRevurderingGrunn
import no.nav.tiltakspenger.saksbehandling.vedtak.Rammevedtak
import no.nav.tiltakspenger.saksbehandling.vedtak.forlengelseAv
import no.nav.tiltakspenger.saksbehandling.vedtak.kanOmgjøres
import java.time.Clock
import java.time.LocalDateTime

/** Generell funksjon for å starte revurdering (stans, forlengelse, omgjøring, opphør og ubestemt) */
suspend fun Sak.startRevurdering(
    kommando: StartRevurderingKommando,
    clock: Clock,
    hentSaksopplysninger: HentSaksopplysninger,
): Either<KanIkkeStarteRevurdering, Pair<Sak, Revurdering>> {
    // Null når revurderingen er automatisk opprettet; da er det ingen saksbehandler å kreve rollen av.
    kommando.saksbehandler?.let { krevSaksbehandlerRolle(it) }

    val nå = nå(clock)
    val behandlingId = RammebehandlingId.random()

    val klagebehandling: Klagebehandling? = when (kommando) {
        is StartRevurderingKommando.Innvilgelse -> kommando.klagebehandlingId

        is StartRevurderingKommando.Omgjøring -> kommando.klagebehandlingId

        is StartRevurderingKommando.Stans,
        is StartRevurderingKommando.Forlengelse,
        is StartRevurderingKommando.Ubestemt,
        -> null
    }?.let {
        hentKlagebehandling(it).oppdaterBehandlingId(
            behandlingId = behandlingId,
            saksbehandler = kommando.saksbehandler!!,
            sistEndret = nå,
        )
    }

    val revurdering = when (kommando) {
        is StartRevurderingKommando.Stans -> startRevurderingStans(
            revurderingId = behandlingId,
            saksbehandler = kommando.saksbehandler,
            hentSaksopplysninger = hentSaksopplysninger,
            correlationId = kommando.correlationId,
            opprettet = nå,
        )

        is StartRevurderingKommando.Innvilgelse -> startRevurderingInnvilgelse(
            revurderingId = behandlingId,
            saksbehandler = kommando.saksbehandler,
            hentSaksopplysninger = hentSaksopplysninger,
            correlationId = kommando.correlationId,
            opprettet = nå,
            klagebehandling = klagebehandling,
        )

        is StartRevurderingKommando.Omgjøring -> startRevurderingOmgjøring(
            revurderingId = behandlingId,
            saksbehandler = kommando.saksbehandler,
            hentSaksopplysninger = hentSaksopplysninger,
            correlationId = kommando.correlationId,
            rammevedtakIdSomOmgjøres = kommando.vedtakIdSomOmgjøres,
            opprettet = nå,
            klagebehandling = klagebehandling,
            automatiskOpprettetGrunn = kommando.automatiskOpprettetGrunn,
        ).getOrElse { return it.left() }

        is StartRevurderingKommando.Forlengelse -> startRevurderingForlengelse(
            revurderingId = behandlingId,
            saksbehandler = kommando.saksbehandler,
            hentSaksopplysninger = hentSaksopplysninger,
            correlationId = kommando.correlationId,
            rammevedtakIdSomForlenges = kommando.vedtakIdSomForlenges,
            opprettet = nå,
        ).getOrElse { return it.left() }

        is StartRevurderingKommando.Ubestemt -> startUbestemtRevurdering(
            revurderingId = behandlingId,
            automatiskOpprettetGrunn = kommando.automatiskOpprettetGrunn,
            hentSaksopplysninger = hentSaksopplysninger,
            correlationId = kommando.correlationId,
            opprettet = nå,
        )
    }

    return Pair(
        this.leggTilRevurdering(revurdering),
        revurdering,
    ).right()
}

private suspend fun Sak.startRevurderingStans(
    revurderingId: RammebehandlingId = RammebehandlingId.random(),
    saksbehandler: Saksbehandler,
    hentSaksopplysninger: HentSaksopplysninger,
    correlationId: CorrelationId,
    opprettet: LocalDateTime,
): Revurdering {
    return Revurdering.opprettStans(
        revurderingId = revurderingId,
        sakId = this.id,
        saksnummer = this.saksnummer,
        fnr = this.fnr,
        saksbehandler = saksbehandler,
        saksopplysninger = hentSaksopplysningerForStans(hentSaksopplysninger, correlationId),
        opprettet = opprettet,
    )
}

/**
 * Starter en stans som behandles av den automatiske saksbehandleren, se [Revurdering.opprettAutomatiskStans].
 */
suspend fun Sak.startAutomatiskStans(
    automatiskOpprettetGrunn: AutomatiskOpprettetRevurderingGrunn,
    correlationId: CorrelationId,
    clock: Clock,
    hentSaksopplysninger: HentSaksopplysninger,
): Pair<Sak, Revurdering> {
    val revurdering = Revurdering.opprettAutomatiskStans(
        sakId = this.id,
        saksnummer = this.saksnummer,
        fnr = this.fnr,
        saksopplysninger = hentSaksopplysningerForStans(hentSaksopplysninger, correlationId),
        opprettet = nå(clock),
        automatiskOpprettetGrunn = automatiskOpprettetGrunn,
    )
    return Pair(this.leggTilRevurdering(revurdering), revurdering)
}

/**
 * Starter en omgjøring av [omgjørRammevedtak] klar til behandling for en saksbehandler, se [Revurdering.opprettAutomatiskOmgjøring].
 */
fun Sak.startAutomatiskOmgjøring(
    omgjørRammevedtak: OmgjørRammevedtak,
    saksopplysninger: Saksopplysninger,
    automatiskOpprettetGrunn: AutomatiskOpprettetRevurderingGrunn,
    clock: Clock,
): Pair<Sak, Revurdering> {
    val revurdering = Revurdering.opprettAutomatiskOmgjøring(
        sakId = id,
        saksnummer = saksnummer,
        fnr = fnr,
        saksopplysninger = saksopplysninger,
        omgjørRammevedtak = omgjørRammevedtak,
        opprettet = nå(clock),
        automatiskOpprettetGrunn = automatiskOpprettetGrunn,
    )
    return Pair(this.leggTilRevurdering(revurdering), revurdering)
}

private suspend fun Sak.hentSaksopplysningerForStans(
    hentSaksopplysninger: HentSaksopplysninger,
    correlationId: CorrelationId,
): Saksopplysninger = hentSaksopplysninger(
    fnr,
    correlationId,
    this.tiltaksdeltakelserDetErSøktTiltakspengerFor,
    // TODO jah: På sikt er det mer presist at saksbehandler velger denne når hen starter en stans.
    //  Vi kan begrense denne litt mer ved å fjerne de tiltaksdeltakelsene det ikke er innvilget for, men vi kan utsette det til etter satsingsperioden.
    this.tiltaksdeltakelserDetErSøktTiltakspengerFor.map { it.søknadstiltak.tiltaksdeltakerId }.distinct(),
    false,
    id,
)

// TODO forlengelse jah: Konverter til forlengelse.
private suspend fun Sak.startRevurderingInnvilgelse(
    saksbehandler: Saksbehandler,
    hentSaksopplysninger: HentSaksopplysninger,
    correlationId: CorrelationId,
    opprettet: LocalDateTime,
    klagebehandling: Klagebehandling?,
    revurderingId: RammebehandlingId = RammebehandlingId.random(),
): Revurdering {
    require(harFørstegangsvedtak) {
        "Må ha en tidligere vedtatt innvilgelse for å kunne revurdere"
    }
    return Revurdering.opprettInnvilgelse(
        revurderingId = revurderingId,
        sakId = this.id,
        saksnummer = this.saksnummer,
        fnr = this.fnr,
        saksbehandler = saksbehandler,
        saksopplysninger = hentSaksopplysningerForInnvilgelse(hentSaksopplysninger, correlationId),
        opprettet = opprettet,
        klagebehandling = klagebehandling,
    )
}

/**
 * Starter en forlengelse av [rammevedtakIdSomForlenges] fra dagen etter at vedtaket slutter.
 * Vedtaket må kunne forlenges, se [no.nav.tiltakspenger.saksbehandling.vedtak.forlengelseAv].
 * Saksbehandler fyller ut ny til og med-dato i behandlingen.
 */
private suspend fun Sak.startRevurderingForlengelse(
    revurderingId: RammebehandlingId,
    saksbehandler: Saksbehandler,
    hentSaksopplysninger: HentSaksopplysninger,
    correlationId: CorrelationId,
    rammevedtakIdSomForlenges: VedtakId,
    opprettet: LocalDateTime,
): Either<KanIkkeStarteRevurdering, Revurdering> {
    val rammevedtak: Rammevedtak = this.hentRammevedtakForId(rammevedtakIdSomForlenges)

    val forlenger = rammevedtaksliste.forlengelseAv(rammevedtak)
        ?: return KanIkkeStarteRevurdering.VedtaketKanIkkeForlenges(
            vedtakId = rammevedtakIdSomForlenges,
            saksnummer = this.saksnummer,
        ).left()

    return Revurdering.opprettForlengelse(
        revurderingId = revurderingId,
        sakId = this.id,
        saksnummer = this.saksnummer,
        fnr = this.fnr,
        saksbehandler = saksbehandler,
        saksopplysninger = hentSaksopplysningerForInnvilgelse(hentSaksopplysninger, correlationId),
        opprettet = opprettet,
        forlenger = forlenger,
    ).right()
}

/**
 * Starter en forlengelse av [vedtakIdSomForlenges] som behandles av den automatiske saksbehandleren, se [Revurdering.opprettAutomatiskForlengelse].
 * Vedtaket må kunne forlenges, se [no.nav.tiltakspenger.saksbehandling.vedtak.forlengelseAv].
 */
suspend fun Sak.startAutomatiskForlengelse(
    automatiskOpprettetGrunn: AutomatiskOpprettetRevurderingGrunn,
    vedtakIdSomForlenges: VedtakId,
    correlationId: CorrelationId,
    clock: Clock,
    hentSaksopplysninger: HentSaksopplysninger,
): Pair<Sak, Revurdering> {
    val forlenger = rammevedtaksliste.forlengelseAv(hentRammevedtakForId(vedtakIdSomForlenges))
    requireNotNull(forlenger) {
        "Vedtaket $vedtakIdSomForlenges på saksnummer $saksnummer kan ikke forlenges"
    }
    val revurdering = Revurdering.opprettAutomatiskForlengelse(
        sakId = this.id,
        saksnummer = this.saksnummer,
        fnr = this.fnr,
        saksopplysninger = hentSaksopplysningerForInnvilgelse(hentSaksopplysninger, correlationId),
        opprettet = nå(clock),
        forlenger = forlenger,
        automatiskOpprettetGrunn = automatiskOpprettetGrunn,
    )
    return Pair(this.leggTilRevurdering(revurdering), revurdering)
}

/**
 * Starter en ubestemt revurdering, se [Revurdering.opprettUbestemt].
 * Saksopplysningene hentes for alle tiltaksdeltakelsene det er søkt om, siden typen revurdering ikke er kjent ennå.
 */
private suspend fun Sak.startUbestemtRevurdering(
    revurderingId: RammebehandlingId,
    automatiskOpprettetGrunn: AutomatiskOpprettetRevurderingGrunn,
    hentSaksopplysninger: HentSaksopplysninger,
    correlationId: CorrelationId,
    opprettet: LocalDateTime,
): Revurdering {
    require(harFørstegangsvedtak) {
        "Må ha en tidligere vedtatt innvilgelse for å kunne revurdere"
    }
    return Revurdering.opprettUbestemt(
        revurderingId = revurderingId,
        sakId = this.id,
        saksnummer = this.saksnummer,
        fnr = this.fnr,
        saksopplysninger = hentSaksopplysningerForInnvilgelse(hentSaksopplysninger, correlationId),
        opprettet = opprettet,
        automatiskOpprettetGrunn = automatiskOpprettetGrunn,
    )
}

private suspend fun Sak.hentSaksopplysningerForInnvilgelse(
    hentSaksopplysninger: HentSaksopplysninger,
    correlationId: CorrelationId,
): Saksopplysninger = hentSaksopplysninger(
    fnr,
    correlationId,
    this.tiltaksdeltakelserDetErSøktTiltakspengerFor,
    // TODO jah: På sikt er det mer presist at saksbehandler velger disse når hen starter en revurdering innvilgelse.
    //  Det er vanskelig å begrense denne så lenge vi ikke vet på forhånd om dette er en revurdering av tidligere innvilget perioder, forlengelse eller en kombinasjon.
    this.tiltaksdeltakelserDetErSøktTiltakspengerFor.map { it.søknadstiltak.tiltaksdeltakerId }.distinct(),
    false,
    id,
)

/**
 * Starter en omgjøring, med eller uten et utgangspunkt i et bestemt vedtak.
 * Med [rammevedtakIdSomOmgjøres] forhåndsutfylles omgjøringen med den gjeldende perioden til vedtaket.
 * Uten starter den uten vedtak som omgjøres, og saksbehandler velger selv vedtaksperioden.
 * I begge tilfeller er det vedtaksperioden saksbehandler lagrer som avgjør hvilke vedtak som omgjøres.
 */
private suspend fun Sak.startRevurderingOmgjøring(
    saksbehandler: Saksbehandler?,
    hentSaksopplysninger: HentSaksopplysninger,
    correlationId: CorrelationId,
    rammevedtakIdSomOmgjøres: VedtakId?,
    klagebehandling: Klagebehandling?,
    opprettet: LocalDateTime,
    revurderingId: RammebehandlingId = RammebehandlingId.random(),
    automatiskOpprettetGrunn: AutomatiskOpprettetRevurderingGrunn? = null,
): Either<KanIkkeStarteRevurdering, Revurdering> {
    val omgjørRammevedtak = if (rammevedtakIdSomOmgjøres != null) {
        val rammevedtak: Rammevedtak = this.hentRammevedtakForId(rammevedtakIdSomOmgjøres)

        if (!rammevedtak.kanOmgjøres()) {
            return KanIkkeStarteRevurdering.VedtaketKanIkkeOmgjøres(
                vedtakId = rammevedtakIdSomOmgjøres,
                saksnummer = this.saksnummer,
            ).left()
        }

        OmgjørRammevedtak.create(rammevedtak)
    } else {
        require(harFørstegangsvedtak) {
            "Må ha en tidligere vedtatt innvilgelse for å kunne omgjøre"
        }
        OmgjørRammevedtak.empty
    }

    return Revurdering.opprettOmgjøring(
        revurderingId = revurderingId,
        sakId = this.id,
        saksnummer = this.saksnummer,
        fnr = this.fnr,
        saksbehandler = saksbehandler,
        saksopplysninger = hentSaksopplysninger(
            fnr,
            correlationId,
            this.tiltaksdeltakelserDetErSøktTiltakspengerFor,
            // TODO jah: På sikt er det mer presist at saksbehandler velger disse når hen starter en revurdering innvilgelse.
            //  Det er vanskelig å begrense denne så lenge vi ikke vet på forhånd om dette er en revurdering av tidligere innvilget perioder, forlengelse eller en kombinasjon.
            this.tiltaksdeltakelserDetErSøktTiltakspengerFor.map { it.søknadstiltak.tiltaksdeltakerId }.distinct(),
            false,
            id,
        ),
        opprettet = opprettet,
        omgjørRammevedtak = omgjørRammevedtak,
        klagebehandling = klagebehandling,
        automatiskOpprettetGrunn = automatiskOpprettetGrunn,
    ).right()
}
