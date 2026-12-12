package app.blackgram.server
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.call
import io.ktor.server.auth.authenticate
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.route
import kotlinx.serialization.Serializable
import org.jetbrains.exposed.sql.Table
import org.jetbrains.exposed.sql.insert
import org.jetbrains.exposed.sql.selectAll
import org.jetbrains.exposed.sql.update
import org.jetbrains.exposed.sql.and
import org.jetbrains.exposed.sql.javatime.timestamp
import java.time.Instant

object Contests : Table("contests") {
 val id = long("id").autoIncrement()
 val title = varchar("title", 120)
 val description = varchar("description", 1000).default("")
 val prize = varchar("prize", 200)
 val status = varchar("status", 16).default("OPEN")
 val winnerUserId = long("winner_user_id").nullable()
 val createdBy = long("created_by")
 val createdAt = timestamp("created_at")
 val finishedAt = timestamp("finished_at").nullable()
 override val primaryKey = PrimaryKey(id)
}
object ContestEntries : Table("contest_entries") {
 val contestId = long("contest_id")
 val userId = long("user_id")
 val joinedAt = timestamp("joined_at")
 override val primaryKey = PrimaryKey(contestId, userId)
}
@Serializable data class CreateContestRequest(val title: String, val description: String = "", val prize: String)
@Serializable data class SelectContestWinnerRequest(val username: String)
@Serializable data class ContestDto(val id: Long, val title: String, val description: String, val prize: String, val status: String, val participants: Int, val winnerUsername: String? = null, val joined: Boolean = false, val createdAt: String)

fun Route.contestRoutes() {
 authenticate("auth") {
  get("/api/contests") {
   val uid = call.requireActiveUser()
   val result = dbQuery {
    Contests.selectAll().map { row ->
     val cid = row[Contests.id]
     val entries = ContestEntries.selectAll().where { ContestEntries.contestId eq cid }.toList()
     val winner = row[Contests.winnerUserId]?.let { wid -> Users.selectAll().where { Users.id eq wid }.singleOrNull()?.get(Users.username) }
     ContestDto(cid, row[Contests.title], row[Contests.description], row[Contests.prize], row[Contests.status], entries.size, winner, entries.any { it[ContestEntries.userId] == uid }, row[Contests.createdAt].toString())
    }.sortedByDescending { it.id }
   }
   call.respond(result)
  }
  post("/api/contests/{id}/join") {
   val uid = call.requireActiveUser()
   val id = call.parameters["id"]?.toLongOrNull() ?: badRequest("Некорректный ID конкурса")
   dbQuery {
    val contest = Contests.selectAll().where { Contests.id eq id }.singleOrNull() ?: notFound("Конкурс не найден")
    if (contest[Contests.status] != "OPEN") conflict("Регистрация на конкурс закрыта")
    val exists = ContestEntries.selectAll().where { (ContestEntries.contestId eq id) and (ContestEntries.userId eq uid) }.any()
    if (exists) conflict("Ты уже участвуешь в этом конкурсе")
    ContestEntries.insert { it[ContestEntries.contestId] = id; it[ContestEntries.userId] = uid; it[ContestEntries.joinedAt] = Instant.now() }
   }
   call.respond(HttpStatusCode.Created, OkBody(message = "Ты участвуешь в конкурсе"))
  }
  route("/api/owner/contests") {
   post {
    val owner = call.requireOwner()
    val req = call.receive<CreateContestRequest>()
    if (req.title.isBlank() || req.title.length > 120) badRequest("Название: 1–120 символов")
    if (req.description.length > 1000) badRequest("Описание: максимум 1000 символов")
    if (req.prize.isBlank() || req.prize.length > 200) badRequest("Приз: 1–200 символов")
    val id = dbQuery {
     Contests.insert { it[Contests.title] = req.title.trim(); it[Contests.description] = req.description.trim(); it[Contests.prize] = req.prize.trim(); it[Contests.createdBy] = owner; it[Contests.createdAt] = Instant.now() }[Contests.id].also { audit(owner, "contest_create", "id=" + it + " prize=" + req.prize.trim()) }
    }
    call.respond(HttpStatusCode.Created, OkBody(message = "Конкурс #" + id + " создан"))
   }
   post("/{id}/winner") {
    val owner = call.requireOwner()
    val id = call.parameters["id"]?.toLongOrNull() ?: badRequest("Некорректный ID конкурса")
    val req = call.receive<SelectContestWinnerRequest>()
    dbQuery {
     val contest = Contests.selectAll().where { Contests.id eq id }.singleOrNull() ?: notFound("Конкурс не найден")
     if (contest[Contests.status] != "OPEN") conflict("Конкурс уже завершён")
     val user = findUserByName(req.username)
     val uid = user[Users.id]
     val entered = ContestEntries.selectAll().where { (ContestEntries.contestId eq id) and (ContestEntries.userId eq uid) }.any()
     if (!entered) badRequest("Этот пользователь не участвует в конкурсе")
     Contests.update({ Contests.id eq id }) { it[Contests.status] = "FINISHED"; it[Contests.winnerUserId] = uid; it[Contests.finishedAt] = Instant.now() }
     audit(owner, "contest_winner", "contest=" + id + " winner=" + req.username)
    }
    call.respond(OkBody(message = "Победитель конкурса #" + id + ": " + req.username))
   }
  }
 }
}