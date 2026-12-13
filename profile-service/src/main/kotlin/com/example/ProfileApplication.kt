package com.example

import io.ktor.serialization.gson.*
import io.ktor.server.application.*
import io.ktor.server.engine.*
import io.ktor.server.netty.*
import io.ktor.server.plugins.contentnegotiation.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import java.util.concurrent.ConcurrentHashMap

data class ProfileData(
    val userId: String,
    val favoriteCourseIds: List<String>
)

fun main() {
    val favoritesByUser = ConcurrentHashMap<String, MutableSet<String>>()
    favoritesByUser["margarita_dev"] = ConcurrentHashMap.newKeySet<String>().apply {
        add("kotlin-101")
    }

    fun getOrCreateFavorites(userId: String): MutableSet<String> =
        favoritesByUser.computeIfAbsent(userId) { ConcurrentHashMap.newKeySet() }

    embeddedServer(Netty, port = 5003, host = "0.0.0.0") {
        install(ContentNegotiation) {
            gson()
        }
        routing {
            get("/api/profile/{userId}") {
                val userId = call.parameters["userId"] ?: "margarita_dev"
                val favs = getOrCreateFavorites(userId).toList().sorted()
                call.respond(ProfileData(userId = userId, favoriteCourseIds = favs))
            }

            post("/api/profile/{userId}/favorites/{courseId}") {
                val userId = call.parameters["userId"] ?: "margarita_dev"
                val courseId = call.parameters["courseId"] ?: ""
                val favs = getOrCreateFavorites(userId)
                if (courseId.isNotBlank()) {
                    if (!favs.add(courseId)) {
                        favs.remove(courseId)
                    }
                }
                call.respond(ProfileData(userId = userId, favoriteCourseIds = favs.toList().sorted()))
            }
        }
    }.start(wait = true)
}
