package no.nav.tiltakspenger.saksbehandling.meldekort.service

import arrow.core.Either
import arrow.core.left
import arrow.core.toNonEmptyListOrNull
import io.github.oshai.kotlinlogging.KotlinLogging
import no.nav.tiltakspenger.libs.common.CorrelationId
import no.nav.tiltakspenger.libs.common.MeldekortId
import no.nav.tiltakspenger.libs.common.NonBlankString
import no.nav.tiltakspenger.libs.common.Saksbehandler
import no.nav.tiltakspenger.libs.common.nå
import no.nav.tiltakspenger.libs.httpklient.loggFeil
import no.nav.tiltakspenger.libs.periode.Periode
import no.nav.tiltakspenger.saksbehandling.behandling.service.person.PersonService
import no.nav.tiltakspenger.saksbehandling.behandling.service.sak.SakService
import no.nav.tiltakspenger.saksbehandling.beregning.beregnMeldekort
import no.nav.tiltakspenger.saksbehandling.dokument.KunneIkkeGenererePdf
import no.nav.tiltakspenger.saksbehandling.dokument.PdfOgJson
import no.nav.tiltakspenger.saksbehandling.dokument.infra.GenererMeldekortvedtakBrevKommando
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.GenererVedtaksbrevForMeldekortKlient
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.MeldekortbehandlingRepo
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.MeldekortBehandletAutomatisk
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.oppdater.OppdaterMeldekortbehandlingKommando.OppdatertMeldeperiode
import no.nav.tiltakspenger.saksbehandling.saksbehandler.NavIdentClient
import no.nav.tiltakspenger.saksbehandling.saksbehandler.hentNavnForNavIdentEllerKast
import java.time.Clock
import java.time.LocalDate

class ForhåndsvisBrevMeldekortbehandlingService(
    val genererBrevClient: GenererVedtaksbrevForMeldekortKlient,
    val sakService: SakService,
    val meldekortbehandlingRepo: MeldekortbehandlingRepo,
    val navIdentClient: NavIdentClient,
    val personService: PersonService,
    val clock: Clock,
) {
    private val log = KotlinLogging.logger {}

    suspend fun forhåndsvisBrev(kommando: ForhåndsvisBrevMeldekortbehandlingKommando): Either<KunneIkkeForhåndsviseBrevMeldekortbehandling, PdfOgJson> {
        val meldekortbehandling = meldekortbehandlingRepo.hent(kommando.meldekortbehandlingId)
            ?: return KunneIkkeForhåndsviseBrevMeldekortbehandling.FantIkkeMeldekortbehandling.left()

        val meldeperioder = kommando.meldeperioder.toNonEmptyListOrNull()
            ?: return KunneIkkeForhåndsviseBrevMeldekortbehandling.IngenMeldeperioder.left()

        val sak = sakService.hentForSakId(meldekortbehandling.sakId)

        val sisteMeldeperioder = meldeperioder.map { sak.meldeperiodeKjeder.hentSisteMeldeperiodeForKjede(it.kjedeId) }

        val beregning = sak.beregnMeldekort(
            meldekortIdSomBeregnes = meldekortbehandling.id,
            meldeperioderSomBeregnes = meldeperioder.zip(sisteMeldeperioder) { meldeperiode, sisteMeldeperiode ->
                meldeperiode.tilUtfyltMeldeperiode(sisteMeldeperiode)
            },
            beregningstidspunkt = nå(clock),
        )

        val nåværendeBeregningMedTidligereBeregning =
            beregning.map { meldeperiodeBeregning ->
                val tidligereBeregning = sak.meldeperiodeBeregninger.hentForrigeBeregningEllerSiste(
                    meldeperiodeBeregning.id,
                    meldeperiodeBeregning.kjedeId,
                )

                tidligereBeregning to meldeperiodeBeregning
            }

        val hentSaksbehandlersNavn: suspend (String) -> String =
            if (meldekortbehandling is MeldekortBehandletAutomatisk) {
                { "Automatisk behandlet" }
            } else {
                navIdentClient::hentNavnForNavIdentEllerKast
            }

        val beregningsperiode = beregning.let {
            Periode(
                fraOgMed = it.minOf { it.fraOgMed },
                tilOgMed = it.maxOf { it.tilOgMed },
            )
        }
        // Tiltakene hentes fra meldeperiodene i forhåndsvisningen, som kan avvike fra de lagrede på behandlingen.
        val tiltaksdeltakelser = sisteMeldeperioder.toList().flatMap { it.rammevedtak.verdier }.distinct().let {
            sak.hentNyesteTiltaksdeltakelserForRammevedtakIder(it)
        }

        return genererBrevClient.genererMeldekortvedtakBrev(
            kommando = GenererMeldekortvedtakBrevKommando(
                sakId = meldekortbehandling.sakId,
                saksnummer = meldekortbehandling.saksnummer,
                fnr = meldekortbehandling.fnr,
                saksbehandler = meldekortbehandling.saksbehandler,
                beslutter = meldekortbehandling.beslutter,
                meldekortbehandlingId = meldekortbehandling.id,
                beregningsperiode = beregningsperiode,
                tiltaksdeltakelser = tiltaksdeltakelser,
                erKorrigering = meldekortbehandling.harKorrigering,
                beregninger = nåværendeBeregningMedTidligereBeregning,
                totaltBeløp = beregning.sumOf { it.totalBeløp },
                tekstTilVedtaksbrev = kommando.tekstTilVedtaksbrev,
                forhåndsvisning = true,
            ),
            hentBrukersNavn = personService::hentNavn,
            hentSaksbehandlersNavn = hentSaksbehandlersNavn,
            vedtaksdato = LocalDate.now(clock),
        ).mapLeft {
            it.feil.loggFeil(
                log,
                "generering av forhåndsvisning av meldekortvedtaksbrev",
                "SakId: ${meldekortbehandling.sakId}, saksnummer: ${meldekortbehandling.saksnummer}, meldekortbehandlingId: ${meldekortbehandling.id}",
            )
            KunneIkkeForhåndsviseBrevMeldekortbehandling.FeilVedGenereringAvPdf(it)
        }
    }
}

sealed interface KunneIkkeForhåndsviseBrevMeldekortbehandling {
    object FantIkkeMeldekortbehandling : KunneIkkeForhåndsviseBrevMeldekortbehandling

    /** Det finnes ikke noe vedtaksbrev å forhåndsvise for en behandling uten meldeperioder. */
    data object IngenMeldeperioder : KunneIkkeForhåndsviseBrevMeldekortbehandling

    data class FeilVedGenereringAvPdf(val feil: KunneIkkeGenererePdf) : KunneIkkeForhåndsviseBrevMeldekortbehandling
}

data class ForhåndsvisBrevMeldekortbehandlingKommando(
    val meldekortbehandlingId: MeldekortId,
    val correlationId: CorrelationId,
    val saksbehandler: Saksbehandler,
    val tekstTilVedtaksbrev: NonBlankString?,
    val meldeperioder: List<OppdatertMeldeperiode>,
)
