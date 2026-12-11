package app.blackgram.server

import io.ktor.server.application.call
import io.ktor.server.auth.authenticate
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import org.jetbrains.exposed.sql.JoinType
import org.jetbrains.exposed.sql.SortOrder
import org.jetbrains.exposed.sql.selectAll

/** Дополнительные инструменты OWNER-панели: журнал аудита, история релизов и экономический журнал. */
fun Route.ownerToolsRoutes(releases: ReleaseService) {
    authenticate("auth") {
        get("/api/owner/audit") {
            call.requireOwner()
            val limit = (call.request.queryParameters["limit"]?.toIntOrNull() ?: 50).coerceIn(1, 200)
            val list = dbQuery {
                AuditLog.join(Users, JoinType.LEFT, AuditLog.actorId, Users.id)
                    .selectAll()
                    .orderBy(AuditLog.id, SortOrder.DESC)
                    .limit(limit)
                    .map {
                        AuditDto(
                            id = it[AuditLog.id],
                            actor = it.getOrNull(Users.username),
                            action = it[AuditLog.action],
                            details = it[AuditLog.details],
                            createdAt = it[AuditLog.createdAt].toString(),
                        )
                    }
            }
            call.respond(list)
        }

        get("/api/owner/releases") {
            call.requireOwner()
            val list = releases.recent(20).map { it.toMeta() }
            call.respond(list)
        }
    }
}
