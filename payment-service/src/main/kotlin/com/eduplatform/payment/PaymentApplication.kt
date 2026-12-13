package com.eduplatform.payment

import com.google.gson.Gson
import io.ktor.http.*
import io.ktor.serialization.gson.*
import io.ktor.server.application.*
import io.ktor.server.engine.*
import io.ktor.server.netty.*
import io.ktor.server.plugins.contentnegotiation.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import org.apache.kafka.clients.producer.KafkaProducer
import org.apache.kafka.clients.producer.ProducerConfig
import org.apache.kafka.clients.producer.ProducerRecord
import org.apache.kafka.common.serialization.StringSerializer
import java.time.Instant
import java.util.Properties
import java.util.UUID

data class BuyRequest(
    val courseId: String,
    val userId: String,
    val amount: Double
)

data class CoursePurchasedEvent(
    val eventId: String,
    val eventType: String,
    val timestamp: String,
    val userId: String,
    val courseId: String,
    val amount: Double,
    val transactionId: String
)

class CourseEventProducer(
    bootstrapServers: String = System.getenv("KAFKA_BOOTSTRAP_SERVERS") ?: "kafka:9092"
) {
    private val gson = Gson()
    private val producer: KafkaProducer<String, String> by lazy {
        val props = Properties().apply {
            put(ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrapServers)
            put(ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer::class.java.name)
            put(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, StringSerializer::class.java.name)
            put(ProducerConfig.ACKS_CONFIG, "1")
        }
        KafkaProducer(props)
    }

    fun publishCoursePurchased(event: CoursePurchasedEvent) {
        runCatching {
            val payload = gson.toJson(event)
            val record = ProducerRecord("course.purchased", event.userId, payload)
            producer.send(record)
        }.onFailure { ex ->
            println("Kafka publish warning (course.purchased): ${ex.message}")
        }
    }
}

fun main() {
    val eventProducer = CourseEventProducer()
    embeddedServer(Netty, port = 5001, host = "0.0.0.0") {
        install(ContentNegotiation) {
            gson()
        }
        routing {
            post("/api/payments/buy") {
                val req = call.receive<BuyRequest>()
                val txnId = "TXN-${System.currentTimeMillis()}"
                val event = CoursePurchasedEvent(
                    eventId = "evt-${UUID.randomUUID().toString().take(8)}",
                    eventType = "course.purchased",
                    timestamp = Instant.now().toString(),
                    userId = req.userId,
                    courseId = req.courseId,
                    amount = req.amount,
                    transactionId = txnId
                )
                eventProducer.publishCoursePurchased(event)

                call.respond(
                    HttpStatusCode.OK,
                    mapOf(
                        "status" to "success",
                        "message" to "Course ${req.courseId} purchased successfully!",
                        "transactionId" to txnId,
                        "userId" to req.userId,
                        "courseId" to req.courseId,
                        "amount" to req.amount
                    )
                )
            }
        }
    }.start(wait = true)
}
