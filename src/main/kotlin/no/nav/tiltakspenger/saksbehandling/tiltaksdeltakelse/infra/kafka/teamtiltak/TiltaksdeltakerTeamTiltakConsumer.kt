package no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.infra.kafka.teamtiltak

import io.github.oshai.kotlinlogging.KLogger
import io.github.oshai.kotlinlogging.KotlinLogging
import io.micrometer.core.instrument.MeterRegistry
import no.nav.tiltakspenger.libs.common.SakId
import no.nav.tiltakspenger.libs.common.nå
import no.nav.tiltakspenger.libs.common.personopplysning.Fnr
import no.nav.tiltakspenger.libs.json.deserialize
import no.nav.tiltakspenger.libs.kafka.infra.Consumer
import no.nav.tiltakspenger.libs.kafka.infra.KafkaConfig
import no.nav.tiltakspenger.libs.kafka.infra.ManagedKafkaConsumer
import no.nav.tiltakspenger.libs.persistering.domene.SessionFactory
import no.nav.tiltakspenger.saksbehandling.behandling.domene.SakRepo
import no.nav.tiltakspenger.saksbehandling.behandling.domene.SøknadRepo
import no.nav.tiltakspenger.saksbehandling.felles.lukketEllerÅpenPeriode
import no.nav.tiltakspenger.saksbehandling.infra.setup.KAFKA_CONSUMER_GROUP_ID
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.TiltaksdeltakerRepo
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.domene.hendelse.TiltaksdeltakerHendelseId
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.domene.hendelse.TiltaksdeltakerHendelseKilde
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.domene.hendelse.TiltaksdeltakerHendelseRepo
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.infra.jobb.OppdatertTiltaksdeltakelseJobb
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.infra.jobb.harInnvilgelseSomKanOverlappeMed
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.infra.jobb.vurderTiltakSomFratarRett
import org.apache.kafka.common.serialization.StringDeserializer
import java.time.Clock

private val logger = KotlinLogging.logger { }

/**
 * Leser avtalemeldinger fra Team Tiltak og setter en markør på deltakeren, som plukkes opp av [OppdatertTiltaksdeltakelseJobb].
 * Hendelser for deltakelser det er søkt tiltakspenger for lagres alltid.
 *
 * Deltakelser i tiltak som fratar retten til tiltakspenger (lønnstilskudd) har vi i utgangspunktet ikke lagret, siden det ikke kan søkes om tiltakspenger for dem.
 * En slik deltakelse lagres dersom brukeren har en sak, avtalen gjennomføres, og saken enten har en åpen behandling eller en innvilgelse som kan overlappe med deltakelsen.
 * Da får deltakelsen en intern id, slik at senere hendelser for den alltid lagres.
 * Jobben vurderer deltakelsen mot saken, se [vurderTiltakSomFratarRett].
 */
class TiltaksdeltakerTeamTiltakConsumer(
    private val tiltaksdeltakerRepo: TiltaksdeltakerRepo,
    private val søknadRepo: SøknadRepo,
    private val sakRepo: SakRepo,
    private val tiltaksdeltakerHendelseRepo: TiltaksdeltakerHendelseRepo,
    private val sessionFactory: SessionFactory,
    topic: String,
    groupId: String = KAFKA_CONSUMER_GROUP_ID,
    kafkaConfig: KafkaConfig,
    private val clock: Clock,
    meterRegistry: MeterRegistry,
    log: KLogger? = logger,
) : Consumer<String, String?> {

    private val consumer = ManagedKafkaConsumer(
        topic = topic,
        config = kafkaConfig.consumerConfig(
            keyDeserializer = StringDeserializer(),
            valueDeserializer = StringDeserializer(),
            groupId = groupId,
        ),
        log = log,
        kanLoggeKey = true,
        consume = ::consume,
        clock = clock,
        meterRegistry = meterRegistry,
    )

    override suspend fun consume(key: String, value: String?) {
        consume(
            deltakerId = key,
            melding = value,
            tiltaksdeltakerRepo = tiltaksdeltakerRepo,
            søknadRepo = søknadRepo,
            sakRepo = sakRepo,
            tiltaksdeltakerHendelseRepo = tiltaksdeltakerHendelseRepo,
            sessionFactory = sessionFactory,
            clock = clock,
        )
    }

    override fun run() = consumer.run()

    companion object {

        /**
         * @return id-en til hendelsen dersom den ble lagret, ellers null.
         */
        fun consume(
            deltakerId: String,
            melding: String?,
            tiltaksdeltakerRepo: TiltaksdeltakerRepo,
            søknadRepo: SøknadRepo,
            sakRepo: SakRepo,
            tiltaksdeltakerHendelseRepo: TiltaksdeltakerHendelseRepo,
            sessionFactory: SessionFactory,
            clock: Clock,
        ): TiltaksdeltakerHendelseId? {
            logger.info { "Mottatt tiltaksdeltakelse fra team tiltak med key $deltakerId" }
            if (melding == null) {
                logger.warn { "Ignorerer tombstonet deltaker med id $deltakerId" }
                return null
            }

            val hendelseDTO = deserialize<TeamTiltakHendelseDTO>(melding)
            val tiltaksdeltaker = tiltaksdeltakerRepo.hentTiltaksdeltaker(deltakerId)

            val (eksisterendeTiltaksdeltakerId, sakId) = when {
                tiltaksdeltaker != null -> {
                    val sakId = søknadRepo.finnSakIdForTiltaksdeltakelse(tiltaksdeltaker.id)
                        ?: tiltaksdeltaker.sakId.takeIf { hendelseDTO.erTiltakSomFratarRett() }
                    if (sakId == null) {
                        logger.error { "Fant ingen sak knyttet til team tiltak-deltaker med id $deltakerId, lagrer ikke" }
                        return null
                    }
                    tiltaksdeltaker.id to sakId
                }

                hendelseDTO.erTiltakSomFratarRett() -> {
                    val sakId = hendelseDTO.sakIdForNyDeltakelseSomFratarRett(deltakerId, sakRepo) ?: return null
                    null to sakId
                }

                else -> {
                    logger.info { "Fant ingen tiltaksdeltaker knyttet til team tiltak-deltaker med id $deltakerId, lagrer ikke" }
                    return null
                }
            }

            logger.info { "Fant sak $sakId for team tiltak-deltaker med id $deltakerId" }
            val hendelseId = sessionFactory.withTransactionContext { tx ->
                val tiltaksdeltakerId = eksisterendeTiltaksdeltakerId
                    ?: tiltaksdeltakerRepo.hentEllerLagre(
                        eksternId = deltakerId,
                        tiltakskode = hendelseDTO.tiltakstype!!,
                        sakId = sakId,
                        sessionContext = tx,
                    ).also {
                        logger.info { "Lagret ny tiltaksdeltaker $it for team tiltak-deltaker med id $deltakerId i tiltak som fratar rett, på sak $sakId" }
                    }
                val tiltaksdeltakerHendelse = hendelseDTO.tilTiltaksdeltakerHendelse(sakId, tiltaksdeltakerId)
                tiltaksdeltakerHendelseRepo.lagre(
                    tiltaksdeltakerHendelse,
                    melding,
                    TiltaksdeltakerHendelseKilde.TeamTiltak,
                    tx,
                )
                tiltaksdeltakerRepo.registrerUbehandletEndring(tiltaksdeltakerId, sakId, nå(clock), tx)
                tiltaksdeltakerHendelse.id
            }
            logger.info { "Lagret melding for team tiltak-deltaker med id $deltakerId" }
            return hendelseId
        }

        /**
         * Saken en ny deltakelse i et tiltak som fratar rett skal lagres på, eller null dersom den ikke skal lagres.
         * Bare en avtale som gjennomføres lagres, og bare når brukeren har en sak med en åpen behandling eller en innvilgelse som kan overlappe med deltakelsen.
         * Ugyldige datoer gjør at vi ikke vet når deltakelsen er, og regnes derfor som at den kan overlappe.
         */
        private fun TeamTiltakHendelseDTO.sakIdForNyDeltakelseSomFratarRett(deltakerId: String, sakRepo: SakRepo): SakId? {
            if (avtaleStatus != TeamTiltakHendelseDTO.AvtaleStatus.GJENNOMFØRES || feilregistrert) {
                return null
            }
            val fnr = deltakerFnr?.let { Fnr.tryFromString(it) } ?: run {
                logger.warn { "Team tiltak-deltaker med id $deltakerId i tiltak som fratar rett mangler gyldig fødselsnummer, lagrer ikke" }
                return null
            }
            val sak = sakRepo.hentForFnr(fnr) ?: return null
            val periode = if (startDato != null && sluttDato != null && startDato.isAfter(sluttDato)) {
                null
            } else {
                lukketEllerÅpenPeriode(startDato, sluttDato)
            }
            return sak.id.takeIf { sak.rammebehandlinger.harÅpenBehandling || sak.harInnvilgelseSomKanOverlappeMed(periode) }
        }
    }
}
