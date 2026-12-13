package com.eduplatform.activity

import com.google.gson.Gson
import com.google.gson.JsonObject
import io.ktor.http.*
import io.ktor.serialization.gson.*
import io.ktor.server.application.*
import io.ktor.server.engine.*
import io.ktor.server.netty.*
import io.ktor.server.plugins.contentnegotiation.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import org.apache.kafka.clients.consumer.ConsumerConfig
import org.apache.kafka.clients.consumer.KafkaConsumer
import org.apache.kafka.common.serialization.StringDeserializer
import java.time.Duration
import java.util.Properties
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue

data class ActivityRecord(
    val eventId: String,
    val eventType: String,
    val timestamp: String,
    val userId: String,
    val courseId: String,
    val rawPayload: String
)

fun startKafkaConsumerLoop(
    bootstrapServers: String,
    activitiesByUser: ConcurrentHashMap<String, ConcurrentLinkedQueue<ActivityRecord>>
) {
    val gson = Gson()
    Thread({
        val props = Properties().apply {
            put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrapServers)
            put(ConsumerConfig.GROUP_ID_CONFIG, "edu-activity-consumer")
            put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer::class.java.name)
            put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer::class.java.name)
            put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest")
        }
        val consumer = KafkaConsumer<String, String>(props)
        consumer.subscribe(listOf("course.purchased", "favorite.toggled"))
        println("Activity KafkaConsumer started on $bootstrapServers with group edu-activity-consumer")

        while (true) {
            try {
                val records = consumer.poll(Duration.ofMillis(500))
                for (record in records) {
                    val json = gson.fromJson(record.value(), JsonObject::class.java)
                    val eventType = json?.get("eventType")?.asString ?: record.topic()
                    val userId = json?.get("userId")?.asString ?: (record.key() ?: "unknown")
                    val courseId = json?.get("courseId")?.asString ?: "unknown"
                    val eventId = json?.get("eventId")?.asString ?: ""
                    val timestamp = json?.get("timestamp")?.asString ?: ""

                    println("Consumed Kafka event -> eventType=$eventType, userId=$userId, courseId=$courseId")

                    val queue = activitiesByUser.computeIfAbsent(userId) { ConcurrentLinkedQueue() }
                    queue.add(
                        ActivityRecord(
                            eventId = eventId,
                            eventType = eventType,
                            timestamp = timestamp,
                            userId = userId,
                            courseId = courseId,
                            rawPayload = record.value()
                        )
                    )
                }
            } catch (ex: Exception) {
                println("Kafka consumer loop error: ${ex.message}")
                Thread.sleep(1500)
            }
        }
    }, "kafka-activity-consumer-thread").apply {
        isDaemon = true
        start()
    }
}

fun main() {
    val bootstrapServers = System.getenv("KAFKA_BOOTSTRAP_SERVERS") ?: "kafka:9092"
    val activitiesByUser = ConcurrentHashMap<String, ConcurrentLinkedQueue<ActivityRecord>>()

    startKafkaConsumerLoop(bootstrapServers, activitiesByUser)

    embeddedServer(Netty, port = 5004, host = "0.0.0.0") {
        install(ContentNegotiation) {
            gson()
        }
        routing {
            get("/api/activity/{userId}") {
                val userId = call.parameters["userId"] ?: return@get call.respond(HttpStatusCode.BadRequest)
                val events = activitiesByUser[userId]?.toList() ?: emptyList()
                call.respond(mapOf("userId" to userId, "activities" to events))
            }
        }
    }.start(wait = true)
}
