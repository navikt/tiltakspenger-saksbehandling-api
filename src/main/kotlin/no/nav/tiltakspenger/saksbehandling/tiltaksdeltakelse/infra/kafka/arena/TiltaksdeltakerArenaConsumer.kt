package no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.infra.kafka.arena

import io.github.oshai.kotlinlogging.KLogger
import io.github.oshai.kotlinlogging.KotlinLogging
import io.micrometer.core.instrument.MeterRegistry
import no.nav.tiltakspenger.libs.common.nå
import no.nav.tiltakspenger.libs.json.deserialize
import no.nav.tiltakspenger.libs.kafka.infra.Consumer
import no.nav.tiltakspenger.libs.kafka.infra.KafkaConfig
import no.nav.tiltakspenger.libs.kafka.infra.ManagedKafkaConsumer
import no.nav.tiltakspenger.libs.persistering.domene.SessionFactory
import no.nav.tiltakspenger.saksbehandling.behandling.domene.SøknadRepo
import no.nav.tiltakspenger.saksbehandling.infra.setup.KAFKA_CONSUMER_GROUP_ID
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.Tiltaksdeltaker
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.TiltaksdeltakerRepo
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.domene.hendelse.TiltaksdeltakerHendelseKilde
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.domene.hendelse.TiltaksdeltakerHendelseRepo
import org.apache.kafka.common.serialization.StringDeserializer
import java.time.Clock

private val logger = KotlinLogging.logger { }

class TiltaksdeltakerArenaConsumer(
    private val tiltaksdeltakerRepo: TiltaksdeltakerRepo,
    private val søknadRepo: SøknadRepo,
    private val tiltaksdeltakerHendelseRepo: TiltaksdeltakerHendelseRepo,
    private val sessionFactory: SessionFactory,
    private val clock: Clock,
    topic: String,
    groupId: String = KAFKA_CONSUMER_GROUP_ID,
    kafkaConfig: KafkaConfig,
    meterRegistry: MeterRegistry,
    log: KLogger? = logger,
) : Consumer<String, String> {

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

    override suspend fun consume(key: String, value: String) {
        logger.info { "Mottatt tiltaksdeltakelse fra arena med key $key" }
        val eksternId = "TA$key"

        val tiltaksdeltaker = tiltaksdeltakerRepo.hentTiltaksdeltaker(eksternId)
        if (tiltaksdeltaker == null) {
            logger.info { "Fant ingen tiltaksdeltaker knyttet til arena-deltaker med id $eksternId, lagrer ikke" }
            return
        }

        val sakId = søknadRepo.finnSakIdForTiltaksdeltakelse(tiltaksdeltaker.id)
        if (sakId == null) {
            logger.error { "Fant ingen sak knyttet til arena-deltaker med id $eksternId, lagrer ikke" }
            return
        }

        logger.info { "Fant sak $sakId for arena-deltaker med id $eksternId" }
        val arenaHendelseDTO = deserialize<ArenaHendelseDTO>(value)
        val oppdatertEksternId = oppdaterEksternId(
            arenaEksternId = arenaHendelseDTO.after?.EKSTERN_ID,
            arenaId = eksternId,
            tiltaksdeltaker = tiltaksdeltaker,
        )

        val tiltaksdeltakerHendelse = arenaHendelseDTO.tilTiltaksdeltakerHendelse(
            eksternId = oppdatertEksternId,
            sakId = sakId,
            tiltaksdeltakerId = tiltaksdeltaker.id,
        ) ?: return

        sessionFactory.withTransactionContext { tx ->
            tiltaksdeltakerHendelseRepo.lagre(
                tiltaksdeltakerHendelse,
                value,
                TiltaksdeltakerHendelseKilde.Arena,
                tx,
            )
            tiltaksdeltakerRepo.registrerUbehandletEndring(tiltaksdeltaker.id, sakId, nå(clock), tx)
        }
        logger.info { "Lagret melding for arenadeltaker med id $oppdatertEksternId" }
    }

    override fun run() = consumer.run()

    private fun oppdaterEksternId(
        arenaEksternId: String?,
        arenaId: String,
        tiltaksdeltaker: Tiltaksdeltaker,
    ): String {
        if (arenaEksternId.isNullOrEmpty()) {
            return arenaId
        }

        logger.info { "Tiltaksdeltakelse med eksternId $arenaId og internId ${tiltaksdeltaker.id} er flyttet ut av Arena med id $arenaEksternId" }
        tiltaksdeltakerRepo.oppdaterEksternIdForTiltaksdeltaker(
            tiltaksdeltaker = tiltaksdeltaker.copy(
                eksternId = arenaEksternId,
                utdatertEksternId = arenaId,
            ),
        )
        logger.info { "Har oppdatert eksternId for tiltaksdeltakelse med internId ${tiltaksdeltaker.id} og ny eksternId $arenaEksternId" }
        return arenaEksternId
    }
}
