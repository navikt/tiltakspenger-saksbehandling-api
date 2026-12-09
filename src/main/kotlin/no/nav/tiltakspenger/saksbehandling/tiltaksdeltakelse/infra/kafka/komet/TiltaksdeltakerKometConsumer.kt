package no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.infra.kafka.komet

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
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.TiltaksdeltakerRepo
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.domene.hendelse.TiltaksdeltakerHendelseKilde
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.domene.hendelse.TiltaksdeltakerHendelseRepo
import org.apache.kafka.common.serialization.StringDeserializer
import org.apache.kafka.common.serialization.UUIDDeserializer
import java.time.Clock
import java.util.UUID

private val logger = KotlinLogging.logger { }

class TiltaksdeltakerKometConsumer(
    private val tiltaksdeltakerRepo: TiltaksdeltakerRepo,
    private val søknadRepo: SøknadRepo,
    private val tiltaksdeltakerHendelseRepo: TiltaksdeltakerHendelseRepo,
    private val sessionFactory: SessionFactory,
    topic: String,
    groupId: String = KAFKA_CONSUMER_GROUP_ID,
    kafkaConfig: KafkaConfig,
    private val clock: Clock,
    meterRegistry: MeterRegistry,
    log: KLogger? = logger,
) : Consumer<UUID, String?> {

    private val consumer = ManagedKafkaConsumer(
        topic = topic,
        config = kafkaConfig.consumerConfig(
            keyDeserializer = UUIDDeserializer(),
            valueDeserializer = StringDeserializer(),
            groupId = groupId,
        ),
        log = log,
        kanLoggeKey = true,
        consume = ::consume,
        clock = clock,
        meterRegistry = meterRegistry,
    )

    override suspend fun consume(key: UUID, value: String?) {
        logger.info { "Mottatt tiltaksdeltakelse fra komet med key $key" }
        if (value == null) {
            logger.warn { "Ignorerer tombstonet deltaker med id $key" }
            return
        }

        val tiltaksdeltakerId = tiltaksdeltakerRepo.hentInternId(key.toString())
        if (tiltaksdeltakerId == null) {
            logger.info { "Fant ingen tiltaksdeltaker knyttet til komet-deltaker med id $key, lagrer ikke" }
            return
        }

        val sakId = søknadRepo.finnSakIdForTiltaksdeltakelse(tiltaksdeltakerId)
        if (sakId == null) {
            logger.error { "Fant ingen sak knyttet til komet-deltaker med id $key, lagrer ikke" }
            return
        }

        logger.info { "Fant sak $sakId for komet-deltaker med id $key" }
        val kometHendelseDTO = deserialize<KometTiltakHendelseDTO>(value)
        val tiltaksdeltakerHendelse = kometHendelseDTO.tilTiltaksdeltakerHendelse(sakId, tiltaksdeltakerId)
        sessionFactory.withTransactionContext { tx ->
            tiltaksdeltakerHendelseRepo.lagre(
                tiltaksdeltakerHendelse,
                value,
                TiltaksdeltakerHendelseKilde.Komet,
                tx,
            )
            tiltaksdeltakerRepo.registrerUbehandletEndring(tiltaksdeltakerId, sakId, nå(clock), tx)
        }
        logger.info { "Lagret melding for kometdeltaker med id $key" }
    }

    override fun run() = consumer.run()
}
