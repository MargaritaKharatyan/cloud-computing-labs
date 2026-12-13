package com.eduplatform.profile

import com.google.gson.Gson
import io.ktor.http.*
import io.ktor.serialization.gson.*
import io.ktor.server.application.*
import io.ktor.server.engine.*
import io.ktor.server.netty.*
import io.ktor.server.plugins.contentnegotiation.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import org.apache.kafka.clients.producer.KafkaProducer
import org.apache.kafka.clients.producer.ProducerConfig
import org.apache.kafka.clients.producer.ProducerRecord
import org.apache.kafka.common.serialization.StringSerializer
import java.time.Instant
import java.util.Properties
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

data class FavoriteToggledEvent(
    val eventId: String,
    val eventType: String,
    val timestamp: String,
    val userId: String,
    val courseId: String,
    val saved: Boolean
)

class FavoriteEventProducer(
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

    fun publishFavoriteToggled(event: FavoriteToggledEvent) {
        runCatching {
            val payload = gson.toJson(event)
            val record = ProducerRecord("favorite.toggled", event.userId, payload)
            producer.send(record)
        }.onFailure { ex ->
            println("Kafka publish warning (favorite.toggled): ${ex.message}")
        }
    }
}

fun main() {
    val favoritesByUser = ConcurrentHashMap<String, MutableSet<String>>().apply {
        this["margarita_dev"] = ConcurrentHashMap.newKeySet<String>().apply { add("kotlin-101") }
    }
    val eventProducer = FavoriteEventProducer()

    embeddedServer(Netty, port = 5003, host = "0.0.0.0") {
        install(ContentNegotiation) {
            gson()
        }
        routing {
            get("/api/profile/{userId}") {
                val userId = call.parameters["userId"] ?: return@get call.respond(HttpStatusCode.BadRequest)
                val favs = favoritesByUser[userId]?.toList() ?: emptyList()
                call.respond(mapOf("userId" to userId, "favoriteCourseIds" to favs))
            }

            post("/api/profile/{userId}/favorites/{courseId}") {
                val userId = call.parameters["userId"] ?: return@post call.respond(HttpStatusCode.BadRequest)
                val courseId = call.parameters["courseId"] ?: return@post call.respond(HttpStatusCode.BadRequest)

                val userFavs = favoritesByUser.computeIfAbsent(userId) { ConcurrentHashMap.newKeySet() }
                val isNowSaved = if (userFavs.contains(courseId)) {
                    userFavs.remove(courseId)
                    false
                } else {
                    userFavs.add(courseId)
                    true
                }

                eventProducer.publishFavoriteToggled(
                    FavoriteToggledEvent(
                        eventId = "evt-${UUID.randomUUID().toString().take(8)}",
                        eventType = "favorite.toggled",
                        timestamp = Instant.now().toString(),
                        userId = userId,
                        courseId = courseId,
                        saved = isNowSaved
                    )
                )

                call.respond(mapOf("userId" to userId, "favoriteCourseIds" to userFavs.toList()))
            }
        }
    }.start(wait = true)
}
