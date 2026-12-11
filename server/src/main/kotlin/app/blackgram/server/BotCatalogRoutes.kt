package app.blackgram.server

import io.ktor.server.application.call
import io.ktor.server.auth.authenticate
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.delete
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.put
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.jetbrains.exposed.sql.ResultRow
import org.jetbrains.exposed.sql.SortOrder
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.and
import org.jetbrains.exposed.sql.deleteWhere
import org.jetbrains.exposed.sql.insert
import org.jetbrains.exposed.sql.selectAll
import org.jetbrains.exposed.sql.update
import java.time.Instant

private fun parseStringList(raw: String): List<String> =
    runCatching { Json.decodeFromString<List<String>>(raw) }.getOrDefault(emptyList())

fun botDto(
    r: ResultRow,
    urls: Urls,
    favIds: Set<Long>,
    userPerms: Map<Long, List<String>>,
): BotDto {
    val id = r[Bots.id]
    val defaultPerms = parseStringList(r[Bots.permissionsJson])
    return BotDto(
        id = id,
        slug = r[Bots.slug],
        name = r[Bots.name],
        username = r[Bots.username],
        description = r[Bots.description],
        category = r[Bots.category],
        iconUrl = urls.file(r[Bots.iconFile]),
        permissions = defaultPerms,
        userPermissions = userPerms[id] ?: defaultPerms,
        ageRestricted = r[Bots.ageRestricted],
        isApproved = r[Bots.isApproved],
        isActive = r[Bots.isActive],
        isFavorite = id in favIds,
    )
}

fun Route.botCatalogRoutes(urls: Urls) {
    authenticate("auth") {
        get("/api/bots") {
            val uid = call.requireActiveUser()
            val q = call.request.queryParameters["q"]?.trim()?.lowercase().orEmpty()
            val category = call.request.queryParameters["category"]?.trim()?.uppercase()?.takeIf { it.isNotEmpty() }
            val favoritesOnly = call.request.queryParameters["favorites"] == "true"

            val list = dbQuery {
                val favIds = BotFavorites.selectAll().where { BotFavorites.userId eq uid }.map { it[BotFavorites.botId] }.toSet()
                val perms = BotUserPermissions.selectAll().where { BotUserPermissions.userId eq uid }
                    .associate { it[BotUserPermissions.botId] to parseStringList(it[BotUserPermissions.permissionsJson]) }
                Bots.selectAll()
                    .where { (Bots.isApproved eq true) and (Bots.isActive eq true) }
                    .orderBy(Bots.id, SortOrder.ASC)
                    .map { botDto(it, urls, favIds, perms) }
                    .filter { b ->
                        (!favoritesOnly || b.isFavorite) &&
                            (category == null || b.category == category) &&
                            (q.isEmpty() || b.name.lowercase().contains(q) || b.username.lowercase().contains(q) || b.description.lowercase().contains(q))
                    }
            }
            call.respond(list)
        }

        get("/api/bots/{id}") {
            val uid = call.requireActiveUser()
            val id = call.parameters["id"]?.toLongOrNull() ?: badRequest("Некорректный id")
            val dto = dbQuery {
                val row = Bots.selectAll().where { Bots.id eq id }.singleOrNull() ?: notFound("Бот не найден")
                if (!row[Bots.isApproved] || !row[Bots.isActive]) forbidden("Бот недоступен")
                val favIds = BotFavorites.selectAll().where { (BotFavorites.userId eq uid) and (BotFavorites.botId eq id) }
                    .map { it[BotFavorites.botId] }.toSet()
                val perms = BotUserPermissions.selectAll().where { (BotUserPermissions.userId eq uid) and (BotUserPermissions.botId eq id) }
                    .associate { it[BotUserPermissions.botId] to parseStringList(it[BotUserPermissions.permissionsJson]) }
                botDto(row, urls, favIds, perms)
            }
            call.respond(dto)
        }

        post("/api/bots/{id}/favorite") {
            val uid = call.requireActiveUser()
            val id = call.parameters["id"]?.toLongOrNull() ?: badRequest("Некорректный id")
            dbQuery {
                if (Bots.selectAll().where { (Bots.id eq id) and (Bots.isActive eq true) }.empty()) notFound("Бот не найден")
                val exists = BotFavorites.selectAll().where { (BotFavorites.userId eq uid) and (BotFavorites.botId eq id) }.any()
                if (!exists) {
                    BotFavorites.insert {
                        it[BotFavorites.userId] = uid
                        it[BotFavorites.botId] = id
                    }
                }
            }
            call.respond(OkBody(message = "Бот добавлен в избранное"))
        }

        delete("/api/bots/{id}/favorite") {
            val uid = call.requireActiveUser()
            val id = call.parameters["id"]?.toLongOrNull() ?: badRequest("Некорректный id")
            dbQuery {
                BotFavorites.deleteWhere { (BotFavorites.userId eq uid) and (BotFavorites.botId eq id) }
            }
            call.respond(OkBody(message = "Бот удалён из избранного"))
        }

        put("/api/bots/{id}/permissions") {
            val uid = call.requireActiveUser()
            val id = call.parameters["id"]?.toLongOrNull() ?: badRequest("Некорректный id")
            val req = call.receive<UpdateBotPermissionsRequest>()
            val clean = req.permissions.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(20)
            val encoded = Json.encodeToString(clean)
            dbQuery {
                if (Bots.selectAll().where { Bots.id eq id }.empty()) notFound("Бот не найден")
                val exists = BotUserPermissions.selectAll()
                    .where { (BotUserPermissions.userId eq uid) and (BotUserPermissions.botId eq id) }.any()
                if (exists) {
                    BotUserPermissions.update({ (BotUserPermissions.userId eq uid) and (BotUserPermissions.botId eq id) }) {
                        it[BotUserPermissions.permissionsJson] = encoded
                        it[BotUserPermissions.updatedAt] = Instant.now()
                    }
                } else {
                    BotUserPermissions.insert {
                        it[BotUserPermissions.userId] = uid
                        it[BotUserPermissions.botId] = id
                        it[BotUserPermissions.permissionsJson] = encoded
                    }
                }
            }
            call.respond(OkBody(message = "Разрешения бота сохранены"))
        }
    }
}
