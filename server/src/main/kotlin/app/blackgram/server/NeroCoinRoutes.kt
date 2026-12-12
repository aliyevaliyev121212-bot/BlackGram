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
import org.jetbrains.exposed.sql.SortOrder
import java.time.Instant

object NeroWallets : Table("nerogram_wallets") {
    val userId = long("user_id")
    val balance = long("balance").default(0L)
    val updatedAt = org.jetbrains.exposed.sql.javatime.timestamp("updated_at")
    override val primaryKey = PrimaryKey(userId)
}
object NeroCoinLedger : Table("nerogram_coin_ledger") {
    val id = long("id").autoIncrement()
    val userId = long("user_id")
    val delta = long("delta")
    val reason = varchar("reason", 64)
    val createdAt = org.jetbrains.exposed.sql.javatime.timestamp("created_at")
    override val primaryKey = PrimaryKey(id)
}
@Serializable data class GrantNeroCoinsRequest(val username: String, val amount: Long)
@Serializable data class NeroWalletDto(val balance: Long)
@Serializable data class NeroCoinEntryDto(val id: Long, val delta: Long, val reason: String, val createdAt: String)

fun Route.neroCoinRoutes() {
    authenticate("auth") {
        get("/api/nerogram/wallet") {
            val uid = call.requireActiveUser()
            val wallet = dbQuery {
                ensureNeroWallet(uid)
                NeroWallets.selectAll().where { NeroWallets.userId eq uid }.single()
            }
            call.respond(NeroWalletDto(wallet[NeroWallets.balance]))
        }
        get("/api/nerogram/wallet/ledger") {
            val uid = call.requireActiveUser()
            val entries = dbQuery {
                ensureNeroWallet(uid)
                NeroCoinLedger.selectAll().where { NeroCoinLedger.userId eq uid }
                    .orderBy(NeroCoinLedger.id, SortOrder.DESC).limit(100)
                    .map { NeroCoinEntryDto(it[NeroCoinLedger.id], it[NeroCoinLedger.delta], it[NeroCoinLedger.reason], it[NeroCoinLedger.createdAt].toString()) }
            }
            call.respond(entries)
        }
        route("/api/owner/nerogram-coins") {
            post("/grant") {
                val owner = call.requireOwner()
                val req = call.receive<GrantNeroCoinsRequest>()
                if (req.amount == 0L || req.amount !in -1_000_000_000L..1_000_000_000L) badRequest("Количество: от -1 000 000 000 до 1 000 000 000, кроме 0")
                dbQuery {
                    val target = findUserByName(req.username)[Users.id]
                    ensureNeroWallet(target)
                    val wallet = NeroWallets.selectAll().where { NeroWallets.userId eq target }.forUpdate().single()
                    val next = Math.addExact(wallet[NeroWallets.balance], req.amount)
                    if (next < 0) conflict("Недостаточно NeroGram Coins")
                    NeroWallets.update({ NeroWallets.userId eq target }) {
                        it[NeroWallets.balance] = next
                        it[NeroWallets.updatedAt] = Instant.now()
                    }
                    NeroCoinLedger.insert {
                        it[NeroCoinLedger.userId] = target
                        it[NeroCoinLedger.delta] = req.amount
                        it[NeroCoinLedger.reason] = if (req.amount > 0) "owner_grant" else "owner_deduct"
                        it[NeroCoinLedger.createdAt] = Instant.now()
                    }
                    createNotification(target, "NEROGRAM_COINS", if (req.amount > 0) "Начислены NeroGram Coins" else "Списаны NeroGram Coins", "Изменение баланса: ${req.amount}")
                    audit(owner, "nerogram_coins_change", "to=${req.username} amount=${req.amount}")
                }
                call.respond(OkBody(message = "Баланс NeroGram Coins обновлён"))
            }
        }
    }
}

private fun org.jetbrains.exposed.sql.Transaction.ensureNeroWallet(userId: Long) {
    if (!NeroWallets.selectAll().where { NeroWallets.userId eq userId }.any()) {
        NeroWallets.insert {
            it[NeroWallets.userId] = userId
            it[NeroWallets.balance] = 0L
            it[NeroWallets.updatedAt] = Instant.now()
        }
    }
}
