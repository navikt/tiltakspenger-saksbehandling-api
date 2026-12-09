package no.nav.tiltakspenger.saksbehandling.tilbakekreving.infra.kafka

import io.github.oshai.kotlinlogging.KLogger
import io.github.oshai.kotlinlogging.KotlinLogging
import io.micrometer.core.instrument.MeterRegistry
import no.nav.tiltakspenger.libs.kafka.infra.Consumer
import no.nav.tiltakspenger.libs.kafka.infra.KafkaConfig
import no.nav.tiltakspenger.libs.kafka.infra.ManagedKafkaConsumer
import no.nav.tiltakspenger.saksbehandling.infra.setup.KAFKA_CONSUMER_GROUP_ID
import no.nav.tiltakspenger.saksbehandling.tilbakekreving.domene.TilbakekrevingHendelseRepo
import no.nav.tiltakspenger.saksbehandling.tilbakekreving.domene.hendelser.TilbakekrevinghendelseId
import no.nav.tiltakspenger.saksbehandling.tilbakekreving.infra.kafka.dto.tilNyTilbakekrevingshendelse
import org.apache.kafka.common.serialization.StringDeserializer
import java.time.Clock

private val logger = KotlinLogging.logger { }

class TilbakekrevingHendelseMottaker(
    private val tilbakekrevingHendelseRepo: TilbakekrevingHendelseRepo,
    private val clock: Clock,
    private val loggDeserialiseringsfeilSomError: Boolean,
) {
    /**
     * Konsumerer en tilbakekrevingshendelse fra Kafka.
     *
     * @return id-en til hendelsen dersom den ble lagret, ellers null.
     */
    fun konsumer(
        key: String,
        value: String?,
    ): TilbakekrevinghendelseId? {
        // OBS: Merk at key er fødselsnummer, så det skal ikke logges.
        if (value == null) {
            logger.warn { "Mottatt tilbakekrevingshendelse uten value, hendelsen forkastes." }
            return null
        }

        val hendelse = value.tilNyTilbakekrevingshendelse(clock, loggDeserialiseringsfeilSomError)

        if (hendelse == null) {
            logger.debug { "Mottatt tilbakekrevingshendelse som vi tp-sak har produsert, hendelsen forkastes." }
            return null
        }

        val bleLagret = tilbakekrevingHendelseRepo.lagreNy(hendelse, key, value)

        if (!bleLagret) {
            logger.error { "Tilbakekrevingshendelse ble ikke lagret - ${hendelse.hendelsestype} / ${hendelse.eksternFagsakId} / ${hendelse.opprettet}" }
            return null
        }

        logger.info { "Lagret ny tilbakekrevingshendelse - type ${hendelse.hendelsestype}." }
        return hendelse.id
    }
}

class TilbakekrevingConsumer(
    tilbakekrevingHendelseRepo: TilbakekrevingHendelseRepo,
    clock: Clock,
    loggDeserialiseringsfeilSomError: Boolean,
    topic: String,
    groupId: String = "$KAFKA_CONSUMER_GROUP_ID-v4",
    kafkaConfig: KafkaConfig,
    meterRegistry: MeterRegistry,
    log: KLogger? = logger,
) : Consumer<String, String?> {

    private val mottaker = TilbakekrevingHendelseMottaker(
        tilbakekrevingHendelseRepo = tilbakekrevingHendelseRepo,
        clock = clock,
        loggDeserialiseringsfeilSomError = loggDeserialiseringsfeilSomError,
    )

    private val consumer = ManagedKafkaConsumer(
        topic = topic,
        config = kafkaConfig.consumerConfig(
            keyDeserializer = StringDeserializer(),
            valueDeserializer = StringDeserializer(),
            groupId = groupId,
        ),
        log = log,
        consume = ::consume,
        kanLoggeKey = false,
        clock = clock,
        meterRegistry = meterRegistry,
    )

    override suspend fun consume(key: String, value: String?) {
        mottaker.konsumer(key, value)
    }

    override fun run() = consumer.run()
}
