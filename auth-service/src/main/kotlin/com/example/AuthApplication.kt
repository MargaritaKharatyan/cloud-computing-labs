package com.example

import io.ktor.http.*
import io.ktor.serialization.gson.*
import io.ktor.server.application.*
import io.ktor.server.engine.*
import io.ktor.server.netty.*
import io.ktor.server.plugins.contentnegotiation.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

data class RegisterRequest(val name: String, val email: String, val password: String)
data class LoginRequest(val email: String, val password: String)
data class AuthResponse(val userId: String, val name: String, val email: String, val token: String)
data class UserProfileInfo(val userId: String, val name: String, val email: String)
data class ErrorResponse(val error: String)

private data class StoredUser(
    val userId: String,
    val name: String,
    val email: String,
    val password: String
)

fun main() {
    val usersByEmail = ConcurrentHashMap<String, StoredUser>()
    val tokensToUserId = ConcurrentHashMap<String, String>()
    val usersById = ConcurrentHashMap<String, StoredUser>()

    // Default demo user for convenience
    val defaultUser = StoredUser(
        userId = "margarita_dev",
        name = "Margarita",
        email = "margarita@example.com",
        password = "password123"
    )
    usersByEmail[defaultUser.email] = defaultUser
    usersById[defaultUser.userId] = defaultUser

    embeddedServer(Netty, port = 5002, host = "0.0.0.0") {
        install(ContentNegotiation) {
            gson()
        }
        routing {
            post("/api/auth/register") {
                val req = call.receive<RegisterRequest>()
                val normalizedEmail = req.email.trim().lowercase()
                if (normalizedEmail.isBlank() || req.password.isBlank()) {
                    call.respond(HttpStatusCode.BadRequest, ErrorResponse("Email and password are required"))
                    return@post
                }
                if (usersByEmail.containsKey(normalizedEmail)) {
                    call.respond(HttpStatusCode.Conflict, ErrorResponse("User with this email already exists"))
                    return@post
                }

                val userId = "user-${UUID.randomUUID().toString().take(8)}"
                val displayName = req.name.trim().ifBlank { normalizedEmail.substringBefore("@") }
                val newUser = StoredUser(
                    userId = userId,
                    name = displayName,
                    email = normalizedEmail,
                    password = req.password
                )
                val token = "tok_${UUID.randomUUID()}"

                usersByEmail[normalizedEmail] = newUser
                usersById[userId] = newUser
                tokensToUserId[token] = userId

                call.respond(
                    HttpStatusCode.Created,
                    AuthResponse(
                        userId = userId,
                        name = displayName,
                        email = normalizedEmail,
                        token = token
                    )
                )
            }

            post("/api/auth/login") {
                val req = call.receive<LoginRequest>()
                val normalizedEmail = req.email.trim().lowercase()
                val user = usersByEmail[normalizedEmail]
                if (user == null || user.password != req.password) {
                    call.respond(HttpStatusCode.Unauthorized, ErrorResponse("Invalid email or password"))
                    return@post
                }

                val token = "tok_${UUID.randomUUID()}"
                tokensToUserId[token] = user.userId

                call.respond(
                    AuthResponse(
                        userId = user.userId,
                        name = user.name,
                        email = user.email,
                        token = token
                    )
                )
            }

            get("/api/auth/me") {
                val authHeader = call.request.headers["Authorization"] ?: ""
                val token = authHeader.removePrefix("Bearer ").trim()
                val userId = tokensToUserId[token]
                val user = if (userId != null) usersById[userId] else null

                if (user == null) {
                    call.respond(HttpStatusCode.Unauthorized, ErrorResponse("Invalid or missing token"))
                    return@get
                }

                call.respond(
                    UserProfileInfo(
                        userId = user.userId,
                        name = user.name,
                        email = user.email
                    )
                )
            }
        }
    }.start(wait = true)
}
