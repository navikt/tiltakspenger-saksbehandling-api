package no.nav.tiltakspenger.saksbehandling.utbetaling.infra.jobb

import arrow.core.Either
import arrow.core.getOrElse
import io.github.oshai.kotlinlogging.KotlinLogging
import kotlinx.coroutines.runBlocking
import no.nav.tiltakspenger.libs.common.CorrelationId
import no.nav.tiltakspenger.libs.common.VedtakId
import no.nav.tiltakspenger.libs.common.nå
import no.nav.tiltakspenger.libs.httpklient.loggFeil
import no.nav.tiltakspenger.libs.jobber.TaskResultat
import no.nav.tiltakspenger.libs.ktor.common.oppstart.Task
import no.nav.tiltakspenger.libs.logging.Sikkerlogg
import no.nav.tiltakspenger.libs.persistering.domene.SessionFactory
import no.nav.tiltakspenger.saksbehandling.behandling.domene.SakRepo
import no.nav.tiltakspenger.saksbehandling.beregning.BeregningKilde
import no.nav.tiltakspenger.saksbehandling.felles.Korrelasjon
import no.nav.tiltakspenger.saksbehandling.infra.metrikker.Utbetalingsmålinger
import no.nav.tiltakspenger.saksbehandling.sak.Sak
import no.nav.tiltakspenger.saksbehandling.statistikk.StatistikkService
import no.nav.tiltakspenger.saksbehandling.statistikk.saksstatistikk.StatistikkDTO
import no.nav.tiltakspenger.saksbehandling.statistikk.stønadsstatistikk.tilStatistikk
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.KunneIkkeUtbetale
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.MeldekortvedtakRepo
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.Oppdragsversjon
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.ProdusertUtbetaling
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.UtbetalingProducer
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.UtbetalingRepo
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.Utbetalingsklient
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.VedtattUtbetaling
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.kontrollberegn
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.kontrollberegnGjeldendeMeldeperioder
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.maksbeløp
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.stemmerMed
import no.nav.tiltakspenger.saksbehandling.utbetaling.infra.http.avvikIUtbetalingslinjer
import no.nav.tiltakspenger.saksbehandling.utbetaling.infra.http.meldeperioderOverMaksbeløp
import no.nav.tiltakspenger.saksbehandling.utbetaling.infra.http.toUtbetalingRequestDTO
import no.nav.tiltakspenger.saksbehandling.utbetaling.infra.kafka.tilHelvedUtbetalingJson
import java.time.Clock

/**
 * Har ansvar for å sende klare utbetalinger til helved utsjekk.
 *
 * For V2 lagres statistikken og markeringen som sendt i samme transaksjon som HTTP-kallet til Hel Ved.
 * Feiler kallet, rulles transaksjonen tilbake, og et vellykket kall som ikke ble registrert i databasen prøves igjen med Hel Veds deduplisering.
 * For V3 lagres request-strengen først i en egen fullført transaksjon, før statistikk, sendt-markering og Kafka-produksjon skjer i en ny transaksjon.
 * Hvis Kafka bekrefter meldingen, men sendetransaksjonen feiler, bruker neste forsøk samme lagrede JSON byte for byte og samme utbetalingId som Kafka-nøkkel.
 * Før sending beregnes utbetalingen på nytt fra behandlingen, med [kontrollberegn].
 * Alle utbetalingslinjene i requesten kontrolleres også mot en kontrollberegning av alle utbetalingene i kjeden.
 * Formålet er å fange utilsiktede eller ondsinnede endringer av beregningen eller requestene i databasen.
 * Avvik og feil i kontrollberegningene logges og telles i [Utbetalingsmålinger.kontrollberegningFeilet], som har en egen alarm, men stopper ikke utbetalingen.
 * Kontrollene skal ikke blokkere før vi har sett i prod at de ikke gir falske positiver.
 * Hele requesten til Hel Ved kontrolleres dessuten mot [maksbeløp] per meldeperiode, også meldeperiodene som er kopiert fra forrige utbetaling.
 * Er requesten over maksbeløpet, sendes ikke utbetalingen, og feilen logges ved hver kjøring til den er rettet manuelt.
 */
class SendUtbetalingerJobb(
    private val utbetalingRepo: UtbetalingRepo,
    private val sakRepo: SakRepo,
    private val meldekortvedtakRepo: MeldekortvedtakRepo,
    private val utbetalingsklient: Utbetalingsklient,
    private val utbetalingProducer: UtbetalingProducer,
    private val statistikkService: StatistikkService,
    private val sessionFactory: SessionFactory,
    private val clock: Clock,
    private val korrelasjon: Korrelasjon,
    private val målinger: Utbetalingsmålinger,
) {
    val logger = KotlinLogging.logger { }

    suspend fun sendUtbetalingerTilHelved() {
        Either.catch {
            val utbetalinger = utbetalingRepo.hentForUtsjekk()
            logger.debug { "Hentet ${utbetalinger.size} utbetalinger for utsjekk" }
            utbetalinger.forEach { utbetaling ->
                korrelasjon.medNyCorrelationId { correlationId ->
                    // correlationId sendes som Nav-Call-Id til helved, så den kan brukes til å korrelere med loggene deres.
                    val kontekst = "${utbetaling.enkelLoggKontekst}, correlationId: ${correlationId.value}"
                    Either.catch {
                        sendUtbetaling(utbetaling, correlationId, kontekst)
                    }.onLeft {
                        logger.error(it) { "Ukjent feil ved iverksetting av utbetaling mot helved. $kontekst" }
                    }
                }
            }
        }.onLeft {
            logger.error(it) { "Ukjent feil ved iverksetting av utbetaling mot helved" }
        }
    }

    private suspend fun sendUtbetaling(
        utbetaling: VedtattUtbetaling,
        correlationId: CorrelationId,
        kontekst: String,
    ) {
        val sak = checkNotNull(sakRepo.hentForSakId(utbetaling.sakId)) { "Fant ikke saken til utbetalingen. $kontekst" }
        loggAvvikIKontrollberegning(sak, utbetaling, kontekst)

        val forrigeUtbetalingJson = utbetaling.forrigeUtbetalingId?.let { utbetalingRepo.hentUtbetalingJson(it) }
        val statistikk = statistikkService.generer(utbetaling.tilStatistikk(hentRammevedtakIder(utbetaling), clock))

        if (utbetalingRepo.hentOppdragsversjon(utbetaling.sakId) == Oppdragsversjon.V3) {
            produserUtbetaling(sak, utbetaling, forrigeUtbetalingJson, statistikk, kontekst)
            return
        }

        val requestJson = utbetaling.toUtbetalingRequestDTO(forrigeUtbetalingJson)
        loggAvvikIUtbetalingslinjer(sak, utbetaling, requestJson, kontekst)
        if (erOverMaksbeløp(requestJson, kontekst)) return

        val sendtUtbetaling = try {
            sessionFactory.withTransactionContext { tx ->
                if (!utbetalingRepo.låsOppdragstilstand(utbetaling.sakId, tx).kanSende(Oppdragsversjon.V2)) return@withTransactionContext null
                statistikkService.lagre(statistikk, tx)
                utbetalingRepo.markerSendtTilUtbetaling(utbetaling.id, nå(clock), tx)

                // withTransactionContext tar ikke en suspend-lambda; samme mønster som ved iverksetting av rammebehandling.
                val sendt = runBlocking {
                    utbetalingsklient.iverksett(requestJson, correlationId)
                }.getOrElse { throw IverksettingFeilet(it) }

                utbetalingRepo.lagreUtbetalingsrespons(utbetaling.id, sendt, tx)
                sendt
            }
        } catch (e: IverksettingFeilet) {
            e.kunneIkkeUtbetale.feil.loggFeil(
                logger,
                "iverksetting av utbetaling mot helved",
                "$kontekst. Denne vil bli prøvd på nytt.",
            )
            utbetalingRepo.lagreUtbetalingsrespons(utbetaling.id, e.kunneIkkeUtbetale)
            return
        } ?: run {
            logger.info { "Saken ble sperret eller migrert etter at utbetalingen ble hentet, så den sendes ikke nå. $kontekst" }
            return
        }

        if (sendtUtbetaling.alleredeMottattTidligere) {
            logger.info { "Iverksetting av utbetaling mot helved: allerede mottatt fra et tidligere forsøk, behandles som vanlig suksess. $kontekst. Se sikkerlogg for detaljer." }
        }
        logger.info { "Iverksetting av utbetaling mot helved OK, markert som sendt til utbetaling. $kontekst" }
        Sikkerlogg.info { "Iverksetting av utbetaling mot helved OK. $kontekst. Response: ${sendtUtbetaling.response}. Request: ${sendtUtbetaling.request}" }
    }

    /**
     * Et unntak ruller tilbake transaksjonen, og utbetalingen prøves på nytt ved neste kjøring.
     * Requesten er allerede lagret i en egen transaksjon, så et nytt forsøk bruker samme JSON byte for byte og samme [no.nav.tiltakspenger.saksbehandling.utbetaling.domene.UtbetalingId] som Kafka-nøkkel.
     */
    private fun produserUtbetaling(
        sak: Sak,
        utbetaling: VedtattUtbetaling,
        forrigeUtbetalingJson: String?,
        statistikk: StatistikkDTO,
        kontekst: String,
    ) {
        val helvedUtbetalingJson = utbetalingRepo.hentUtbetalingJson(utbetaling.id)
            ?: utbetaling.tilHelvedUtbetalingJson(forrigeUtbetalingJson).let { kandidat ->
                sessionFactory.withTransactionContext { tx ->
                    utbetalingRepo.lagreUtbetalingJsonHvisMangler(utbetaling.id, kandidat, tx)
                } ?: error("Fant ikke utbetaling ${utbetaling.id} da V3-requesten skulle lagres")
            }
        loggAvvikIUtbetalingslinjer(sak, utbetaling, helvedUtbetalingJson, kontekst)
        if (erOverMaksbeløp(helvedUtbetalingJson, kontekst)) return

        val sperret = sessionFactory.withTransactionContext { tx ->
            if (!utbetalingRepo.låsOppdragstilstand(utbetaling.sakId, tx).kanSende(Oppdragsversjon.V3)) return@withTransactionContext true
            statistikkService.lagre(statistikk, tx)
            utbetalingRepo.markerSendtTilUtbetaling(utbetaling.id, nå(clock), tx)
            utbetalingRepo.lagreUtbetalingsrespons(utbetaling.id, ProdusertUtbetaling(helvedUtbetalingJson), tx)
            utbetalingProducer.produser(utbetaling.id, helvedUtbetalingJson)
            false
        }
        if (sperret) {
            logger.info { "Saken ble sperret eller migrert etter at utbetalingen ble hentet, så den sendes ikke nå. $kontekst" }
            return
        }
        logger.info { "Produserte utbetaling til Hel Ved på Kafka, markert som sendt til utbetaling. $kontekst. Se sikkerlogg for detaljer." }
        Sikkerlogg.info { "Produserte utbetaling til Hel Ved på Kafka. $kontekst. Request: $helvedUtbetalingJson" }
    }

    /**
     * Kontrollerer beregningen på utbetalingen mot en kontrollberegning av behandlingen den kommer fra.
     * Avvik og feil i kontrollen logges bare, og utbetalingen sendes likevel.
     * Kontrollen skal ikke stoppe utbetalinger før vi har sett i prod at den ikke gir falske positiver.
     */
    private fun loggAvvikIKontrollberegning(
        sak: Sak,
        utbetaling: VedtattUtbetaling,
        kontekst: String,
    ) {
        Either.catch {
            val kontrollberegning = sak.kontrollberegn(utbetaling)
            if (!utbetaling.beregning.stemmerMed(kontrollberegning)) {
                målinger.kontrollberegningFeilet.increment()
                logger.error { "Beregningen på utbetalingen avviker fra kontrollberegningen av behandlingen. Utbetalingen sendes likevel. $kontekst, beregningKilde: ${utbetaling.beregningKilde.id}, totalbeløp: ${utbetaling.totalBeløp}, kontrollberegnet totalbeløp: ${kontrollberegning?.totalBeløp}" }
            }
        }.onLeft {
            målinger.kontrollberegningFeilet.increment()
            logger.error(it) { "Kunne ikke kontrollberegne utbetalingen fra behandlingen. Utbetalingen sendes likevel. $kontekst, beregningKilde: ${utbetaling.beregningKilde.id}" }
        }
    }

    /**
     * Kontrollerer alle utbetalingslinjene i requesten til Hel Ved mot en kontrollberegning av alle utbetalingene i kjeden.
     * Slik fanges også endringer i linjene som kopieres fra den lagrede requesten til forrige utbetaling.
     * Avvik og feil i kontrollen logges bare, og utbetalingen sendes likevel.
     */
    private fun loggAvvikIUtbetalingslinjer(
        sak: Sak,
        utbetaling: VedtattUtbetaling,
        requestJson: String,
        kontekst: String,
    ) {
        Either.catch {
            when (val meldeperioder = sak.kontrollberegnGjeldendeMeldeperioder(utbetaling)) {
                null -> {
                    målinger.kontrollberegningFeilet.increment()
                    logger.error { "En av utbetalingene i kjeden ga ingen kontrollberegning, så utbetalingslinjene i requesten til Hel Ved kunne ikke kontrolleres. Utbetalingen sendes likevel. $kontekst" }
                }

                else -> {
                    val avvik = avvikIUtbetalingslinjer(requestJson, meldeperioder, utbetaling.brukerNavkontor)
                    if (avvik.isNotEmpty()) {
                        målinger.kontrollberegningFeilet.increment()
                        val meldeperioderMedAvvik = avvik.joinToString {
                            "${it.kjedeId}${if (it.barnetillegg) " (barnetillegg)" else ""}: ${it.beløp} (kontrollberegnet ${it.kontrollberegnetBeløp})"
                        }
                        logger.error { "Utbetalingslinjene i requesten til Hel Ved avviker fra kontrollberegningen av alle utbetalingene i kjeden. Utbetalingen sendes likevel. $kontekst. Meldeperioder: $meldeperioderMedAvvik" }
                    }
                }
            }
        }.onLeft {
            målinger.kontrollberegningFeilet.increment()
            logger.error(it) { "Kunne ikke kontrollere utbetalingslinjene i requesten til Hel Ved mot kontrollberegningen av kjeden. Utbetalingen sendes likevel. $kontekst" }
        }
    }

    /**
     * Kontrollerer hele requesten til Hel Ved, også meldeperiodene som er kopiert fra forrige utbetaling.
     * For V3 er det den lagrede requesten som kontrolleres, siden det er den som sendes.
     * Formålet med denne sjekken er å fange opp eventuelle feil i beregningene våre som fører til "umulig" høye beløp
     */
    private fun erOverMaksbeløp(
        requestJson: String,
        kontekst: String,
    ): Boolean {
        val overMaksbeløp = meldeperioderOverMaksbeløp(requestJson)
        if (overMaksbeløp.isEmpty()) return false
        val perioder = overMaksbeløp.joinToString {
            "${it.kjedeId}: ${it.beløp} (maks ${it.maksbeløp}${if (it.utenforMeldeperioden) ", har utbetalingsperioder utenfor meldeperioden" else ""})"
        }
        logger.error { "Utbetalingen sendes ikke fordi en eller flere meldeperioder i requesten til Hel Ved er over maksbeløpet. $kontekst. Meldeperioder: $perioder" }
        return true
    }

    // Foreign key-en utbetaling_meldekortvedtak_id_fkey garanterer at meldekortvedtaket finnes.
    private fun hentRammevedtakIder(utbetaling: VedtattUtbetaling): List<VedtakId> =
        when (utbetaling.beregningKilde) {
            is BeregningKilde.BeregningKildeRammebehandling -> listOf(utbetaling.vedtakId)
            is BeregningKilde.BeregningKildeMeldekort -> meldekortvedtakRepo.hentForVedtakId(utbetaling.vedtakId)!!.rammevedtak
        }

    /**
     * Kastes inne i transaksjonen for å rulle den tilbake når helved svarer med feil.
     */
    private class IverksettingFeilet(val kunneIkkeUtbetale: KunneIkkeUtbetale) : RuntimeException()
}

fun (() -> SendUtbetalingerJobb).tasks(): List<Task> {
    return listOf(
        Task(
            navn = "saksbehandling-jobb-send-utbetalinger",
            utfør = { _ ->
                this().sendUtbetalingerTilHelved()
                TaskResultat.Ferdig
            },
        ),
    )
}
