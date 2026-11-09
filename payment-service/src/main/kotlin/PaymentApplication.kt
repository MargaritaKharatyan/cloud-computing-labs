package com.example

import io.ktor.serialization.gson.*
import io.ktor.server.application.*
import io.ktor.server.engine.*
import io.ktor.server.netty.*
import io.ktor.server.plugins.contentnegotiation.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import java.time.LocalDateTime

data class PaymentRequest(val courseId: String, val userId: String, val amount: Double)
data class PaymentResponse(val status: String, val transactionId: String, val message: String, val timestamp: String)

fun main() {
    embeddedServer(Netty, port = 5001, host = "0.0.0.0") {
        install(ContentNegotiation) {
            gson()
        }
        routing {
            post("/api/payments/buy") {
                val request = call.receive<PaymentRequest>()
                val txnId = "TXN-${System.currentTimeMillis()}"

                call.respond(
                    PaymentResponse(
                        status = "SUCCESS",
                        transactionId = txnId,
                        message = "Course ${request.courseId} successfully purchased by user ${request.userId}!",
                        timestamp = LocalDateTime.now().toString()
                    )
                )
            }
        }
    }.start(wait = true)
}
