package app.blackgram.server

import at.favre.lib.crypto.bcrypt.BCrypt
import com.zaxxer.hikari.HikariConfig
import com.zaxxer.hikari.HikariDataSource
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.flywaydb.core.Flyway
import org.jetbrains.exposed.sql.Database
import org.jetbrains.exposed.sql.ResultRow
import org.jetbrains.exposed.sql.Table
import org.jetbrains.exposed.sql.Transaction
import org.jetbrains.exposed.sql.insert
import org.jetbrains.exposed.sql.javatime.timestamp
import org.jetbrains.exposed.sql.selectAll
import org.jetbrains.exposed.sql.transactions.transaction
import org.jetbrains.exposed.sql.update
import java.time.Instant

const val WELCOME_BONUS_MESSAGE = "Добро пожаловать в BLACKGRAM! Вам начислено 1000 STARS"

object Users : Table("users") {
    val id = long("id").autoIncrement()
    val username = varchar("username", 32)
    val passwordHash = text("password_hash")
    val role = varchar("role", 16).default("USER")
    val stars = long("stars").default(0L)
    val premiumUntil = timestamp("premium_until").nullable()
    val displayName = varchar("display_name", 64).default("")
    val bio = varchar("bio", 300).default("")
    val avatarFile = varchar("avatar_file", 64).nullable()
    val isBanned = bool("is_banned").default(false)
    val banReason = varchar("ban_reason", 256).nullable()
    val telegramUserId = long("telegram_user_id").nullable()
    val welcomeBonusClaimed = bool("welcome_bonus_claimed").default(false)
    val createdAt = timestamp("created_at").clientDefault { Instant.now() }
    val updatedAt = timestamp("updated_at").clientDefault { Instant.now() }
    override val primaryKey = PrimaryKey(id)
}

object UserSessions : Table("user_sessions") {
    val jti = varchar("jti", 64)
    val userId = long("user_id")
    val deviceInfo = varchar("device_info", 128).default("Android")
    val createdAt = timestamp("created_at").clientDefault { Instant.now() }
    val expiresAt = timestamp("expires_at")
    val revokedAt = timestamp("revoked_at").nullable()
    override val primaryKey = PrimaryKey(jti)
}

object AuthCodes : Table("auth_codes") {
    val id = long("id").autoIncrement()
    val telegramUserId = long("telegram_user_id")
    val virtualNumber = varchar("virtual_number", 20)
    val codeHash = varchar("code_hash", 64)
    val purpose = varchar("purpose", 16)
    val attempts = integer("attempts").default(0)
    val maxAttempts = integer("max_attempts").default(5)
    val expiresAt = timestamp("expires_at")
    val usedAt = timestamp("used_at").nullable()
    val createdAt = timestamp("created_at").clientDefault { Instant.now() }
    override val primaryKey = PrimaryKey(id)
}

object PlatformSettings : Table("platform_settings") {
    val settingKey = varchar("setting_key", 64)
    val settingValue = varchar("setting_value", 128)
    val updatedAt = timestamp("updated_at").clientDefault { Instant.now() }
    override val primaryKey = PrimaryKey(settingKey)
}

object PremiumSubscriptions : Table("premium_subscriptions") {
    val id = long("id").autoIncrement()
    val userId = long("user_id")
    val days = integer("days")
    val priceStars = long("price_stars").default(0L)
    val grantedBy = long("granted_by").nullable()
    val subscriptionSource = varchar("source", 16)
    val startsAt = timestamp("starts_at")
    val expiresAt = timestamp("expires_at")
    val createdAt = timestamp("created_at").clientDefault { Instant.now() }
    override val primaryKey = PrimaryKey(id)
}

object StoredFiles : Table("stored_files") {
    val name = varchar("name", 64)
    val contentType = varchar("content_type", 64)
    val sizeBytes = long("size_bytes")
    val uploadedBy = long("uploaded_by").nullable()
    val createdAt = timestamp("created_at").clientDefault { Instant.now() }
    override val primaryKey = PrimaryKey(name)
}

object Collections : Table("collections") {
    val id = long("id").autoIncrement()
    val slug = varchar("slug", 64)
    val title = varchar("title", 128)
    val description = varchar("description", 500).default("")
    val coverFile = varchar("cover_file", 64).nullable()
    val isActive = bool("is_active").default(true)
    val createdAt = timestamp("created_at").clientDefault { Instant.now() }
    override val primaryKey = PrimaryKey(id)
}

object GiftModels : Table("gift_models") {
    val id = long("id").autoIncrement()
    val collectionId = long("collection_id")
    val name = varchar("name", 128)
    val description = varchar("description", 500).default("")
    val category = varchar("category", 32).default("COLLECTIBLE")
    val rarity = varchar("rarity", 16).default("COMMON")
    val imageFile = varchar("image_file", 64)
    val animationFile = varchar("animation_file", 64).nullable()
    val supplyLimit = integer("supply_limit").nullable()
    val minted = integer("minted").default(0)
    val priceStars = long("price_stars").nullable()
    val isActive = bool("is_active").default(true)
    val createdAt = timestamp("created_at").clientDefault { Instant.now() }
    override val primaryKey = PrimaryKey(id)
}

object GiftItems : Table("gift_items") {
    val id = long("id").autoIncrement()
    val modelId = long("model_id")
    val serial = integer("serial")
    val ownerId = long("owner_id")
    val createdAt = timestamp("created_at").clientDefault { Instant.now() }
    override val primaryKey = PrimaryKey(id)
}

object GiftTransfers : Table("gift_transfers") {
    val id = long("id").autoIncrement()
    val itemId = long("item_id")
    val fromUserId = long("from_user_id").nullable()
    val toUserId = long("to_user_id")
    val transferType = varchar("transfer_type", 16)
    val priceStars = long("price_stars").nullable()
    val message = varchar("message", 256).nullable()
    val createdAt = timestamp("created_at").clientDefault { Instant.now() }
    override val primaryKey = PrimaryKey(id)
}

object Listings : Table("listings") {
    val id = long("id").autoIncrement()
    val itemId = long("item_id")
    val sellerId = long("seller_id")
    val price = long("price")
    val status = varchar("status", 16).default("ACTIVE")
    val createdAt = timestamp("created_at").clientDefault { Instant.now() }
    val closedAt = timestamp("closed_at").nullable()
    override val primaryKey = PrimaryKey(id)
}

object MarketReports : Table("market_reports") {
    val id = long("id").autoIncrement()
    val listingId = long("listing_id")
    val reporterId = long("reporter_id")
    val reason = varchar("reason", 300)
    val status = varchar("status", 16).default("OPEN")
    val reviewedBy = long("reviewed_by").nullable()
    val resolutionNote = varchar("resolution_note", 300).nullable()
    val createdAt = timestamp("created_at").clientDefault { Instant.now() }
    val resolvedAt = timestamp("resolved_at").nullable()
    override val primaryKey = PrimaryKey(id)
}

object StarLedger : Table("star_ledger") {
    val id = long("id").autoIncrement()
    val userId = long("user_id")
    val delta = long("delta")
    val reason = varchar("reason", 64)
    val createdAt = timestamp("created_at").clientDefault { Instant.now() }
    override val primaryKey = PrimaryKey(id)
}

object AuditLog : Table("audit_log") {
    val id = long("id").autoIncrement()
    val actorId = long("actor_id").nullable()
    val action = varchar("action", 64)
    val details = text("details")
    val createdAt = timestamp("created_at").clientDefault { Instant.now() }
    override val primaryKey = PrimaryKey(id)
}

object Chats : Table("chats") {
    val id = long("id").autoIncrement()
    val userA = long("user_a")
    val userB = long("user_b")
    val isGroup = bool("is_group").default(false)
    val title = varchar("title", 64).nullable()
    val lastMessageAt = timestamp("last_message_at").clientDefault { Instant.now() }
    val createdAt = timestamp("created_at").clientDefault { Instant.now() }
    override val primaryKey = PrimaryKey(id)
}

object ChatMembers : Table("chat_members") {
    val chatId = long("chat_id")
    val userId = long("user_id")
    val role = varchar("role", 16).default("MEMBER")
    val joinedAt = timestamp("joined_at").clientDefault { Instant.now() }
    override val primaryKey = PrimaryKey(chatId, userId)
}

object Messages : Table("messages") {
    val id = long("id").autoIncrement()
    val chatId = long("chat_id")
    val senderId = long("sender_id")
    val clientMsgId = varchar("client_msg_id", 64).nullable()
    val body = text("body").default("")
    val attachmentFile = varchar("attachment_file", 64).nullable()
    val attachmentType = varchar("attachment_type", 16).default("NONE")
    val attachmentName = varchar("attachment_name", 255).nullable()
    val attachmentSize = long("attachment_size").nullable()
    val giftItemId = long("gift_item_id").nullable()
    val replyToMessageId = long("reply_to_message_id").nullable()
    val editedAt = timestamp("edited_at").nullable()
    val isDeleted = bool("is_deleted").default(false)
    val status = varchar("status", 16).default("SENT")
    val deliveredAt = timestamp("delivered_at").nullable()
    val readAt = timestamp("read_at").nullable()
    val createdAt = timestamp("created_at").clientDefault { Instant.now() }
    override val primaryKey = PrimaryKey(id)
}

object MediaAccess : Table("media_access") {
    val fileName = varchar("file_name", 64)
    val ownerId = long("owner_id")
    val chatId = long("chat_id").nullable()
    val createdAt = timestamp("created_at").clientDefault { Instant.now() }
    override val primaryKey = PrimaryKey(fileName)
}

object Notifications : Table("notifications") {
    val id = long("id").autoIncrement()
    val userId = long("user_id")
    val type = varchar("type", 32)
    val title = varchar("title", 128)
    val body = text("body")
    val isRead = bool("is_read").default(false)
    val createdAt = timestamp("created_at").clientDefault { Instant.now() }
    override val primaryKey = PrimaryKey(id)
}

object Bots : Table("bots") {
    val id = long("id").autoIncrement()
    val slug = varchar("slug", 64)
    val name = varchar("name", 64)
    val username = varchar("username", 64)
    val description = text("description")
    val category = varchar("category", 24)
    val iconFile = varchar("icon_file", 64).nullable()
    val permissionsJson = text("permissions_json").default("[\"profile_read\"]")
    val ageRestricted = bool("age_restricted").default(false)
    val isApproved = bool("is_approved").default(true)
    val isActive = bool("is_active").default(true)
    val createdBy = long("created_by").nullable()
    val createdAt = timestamp("created_at").clientDefault { Instant.now() }
    override val primaryKey = PrimaryKey(id)
}

object BotFavorites : Table("bot_favorites") {
    val userId = long("user_id")
    val botId = long("bot_id")
    val createdAt = timestamp("created_at").clientDefault { Instant.now() }
    override val primaryKey = PrimaryKey(userId, botId)
}

object BotUserPermissions : Table("bot_user_permissions") {
    val userId = long("user_id")
    val botId = long("bot_id")
    val permissionsJson = text("permissions_json")
    val updatedAt = timestamp("updated_at").clientDefault { Instant.now() }
    override val primaryKey = PrimaryKey(userId, botId)
}

object IdempotencyKeys : Table("idempotency_keys") {
    val userId = long("user_id")
    val idempotencyKey = varchar("idempotency_key", 64)
    val endpoint = varchar("endpoint", 64)
    val statusCode = integer("status_code")
    val responseJson = text("response_json")
    val createdAt = timestamp("created_at").clientDefault { Instant.now() }
    override val primaryKey = PrimaryKey(userId, idempotencyKey, endpoint)
}

object Db {
    fun init(cfg: AppConfig) {
        val hc = HikariConfig().apply {
            jdbcUrl = cfg.dbUrl
            username = cfg.dbUser
            password = cfg.dbPassword
            maximumPoolSize = 10
            transactionIsolation = "TRANSACTION_READ_COMMITTED"
        }
        val ds = HikariDataSource(hc)
        Flyway.configure().dataSource(ds).locations("classpath:db/migration").load().migrate()
        Database.connect(ds)
    }

    fun ensureOwner(cfg: AppConfig) = transaction {
        val existing = Users.selectAll().where { Users.username eq cfg.ownerUsername }.singleOrNull()
        if (existing == null) {
            Users.insert {
                it[Users.username] = cfg.ownerUsername
                it[Users.passwordHash] = hashPassword(cfg.ownerPassword)
                it[Users.role] = "OWNER"
                it[Users.displayName] = "Owner"
                it[Users.welcomeBonusClaimed] = true
            }
        } else if (existing[Users.role] != "OWNER") {
            error("OWNER_USERNAME is already registered as a normal user. Refusing to promote an existing account; choose an unused OWNER_USERNAME.")
        }
    }
}

suspend fun <T> dbQuery(block: Transaction.() -> T): T = withContext(Dispatchers.IO) { transaction { block() } }

fun hashPassword(plain: String): String = BCrypt.withDefaults().hashToString(12, plain.toCharArray())
fun verifyPassword(plain: String, hash: String): Boolean =
    BCrypt.verifyer().verify(plain.toCharArray(), hash).verified

fun Transaction.audit(actorId: Long?, action: String, details: String) {
    AuditLog.insert {
        it[AuditLog.actorId] = actorId
        it[AuditLog.action] = action
        it[AuditLog.details] = details
    }
}

fun Transaction.findUserByName(username: String): ResultRow =
    Users.selectAll().where { Users.username eq username.lowercase() }.singleOrNull()
        ?: notFound("Пользователь «$username» не найден")

fun Transaction.findUserByLoginOrNumber(input: String): ResultRow? {
    val phone = PhoneNumbers.normalize(input)
    return if (phone != null) {
        VirtualNumbers.selectAll().where { VirtualNumbers.number eq phone }.singleOrNull()
            ?.let { n -> Users.selectAll().where { Users.id eq n[VirtualNumbers.userId] }.singleOrNull() }
    } else {
        Users.selectAll().where { Users.username eq input.trim().lowercase() }.singleOrNull()
    }
}

fun Transaction.getSettingLong(key: String, default: Long): Long =
    PlatformSettings.selectAll().where { PlatformSettings.settingKey eq key }.singleOrNull()
        ?.get(PlatformSettings.settingValue)?.toLongOrNull() ?: default

fun Transaction.setSetting(key: String, value: String) {
    val exists = PlatformSettings.selectAll().where { PlatformSettings.settingKey eq key }.any()
    if (exists) {
        PlatformSettings.update({ PlatformSettings.settingKey eq key }) {
            it[PlatformSettings.settingValue] = value
            it[PlatformSettings.updatedAt] = Instant.now()
        }
    } else {
        PlatformSettings.insert {
            it[PlatformSettings.settingKey] = key
            it[PlatformSettings.settingValue] = value
        }
    }
}

fun Transaction.createNotification(userId: Long, type: String, title: String, body: String) {
    Notifications.insert {
        it[Notifications.userId] = userId
        it[Notifications.type] = type
        it[Notifications.title] = title
        it[Notifications.body] = body
    }
}

/** Изменяет баланс звёзд под блокировкой строки и пишет запись в журнал. Баланс не может уйти в минус. */
fun Transaction.changeStars(userId: Long, delta: Long, reason: String) {
    val row = Users.selectAll().where { Users.id eq userId }.forUpdate().singleOrNull()
        ?: notFound("Пользователь не найден")
    val next = Math.addExact(row[Users.stars], delta)
    if (next < 0) throw ApiException(HttpStatusCode.Conflict, "Недостаточно звёзд")
    Users.update({ Users.id eq userId }) {
        it[Users.stars] = next
        it[Users.updatedAt] = Instant.now()
    }
    StarLedger.insert {
        it[StarLedger.userId] = userId
        it[StarLedger.delta] = delta
        it[StarLedger.reason] = reason
    }
}

/**
 * Приветственный бонус 1000 STARS: начисляется сервером строго 1 раз в транзакции создания аккаунта.
 * Повторный вход, переустановка или повторная регистрация по тому же telegram_user_id не дают новый бонус.
 */
fun Transaction.grantWelcomeBonusIfEligible(userId: Long): Boolean {
    val row = Users.selectAll().where { Users.id eq userId }.forUpdate().singleOrNull() ?: return false
    if (row[Users.welcomeBonusClaimed]) return false
    val alreadyInLedger = StarLedger.selectAll()
        .where { StarLedger.userId eq userId }
        .any { it[StarLedger.reason] == "welcome_bonus" }
    if (alreadyInLedger) {
        Users.update({ Users.id eq userId }) { it[Users.welcomeBonusClaimed] = true }
        return false
    }
    val bonus = getSettingLong("welcome_bonus_stars", 1000L).coerceAtLeast(0L)
    Users.update({ Users.id eq userId }) {
        it[Users.welcomeBonusClaimed] = true
        it[Users.updatedAt] = Instant.now()
    }
    if (bonus > 0) {
        changeStars(userId, bonus, "welcome_bonus")
        createNotification(
            userId = userId,
            type = "WELCOME_BONUS",
            title = "Добро пожаловать в BLACKGRAM!",
            body = WELCOME_BONUS_MESSAGE,
        )
        audit(userId, "welcome_bonus", "user=$userId amount=$bonus")
    }
    return bonus > 0
}

fun Transaction.recordGiftTransfer(
    itemId: Long,
    fromUserId: Long?,
    toUserId: Long,
    type: String,
    priceStars: Long? = null,
    message: String? = null,
) {
    GiftTransfers.insert {
        it[GiftTransfers.itemId] = itemId
        it[GiftTransfers.fromUserId] = fromUserId
        it[GiftTransfers.toUserId] = toUserId
        it[GiftTransfers.transferType] = type
        it[GiftTransfers.priceStars] = priceStars
        it[GiftTransfers.message] = message?.take(256)
    }
}

/** Выпускает новый экземпляр подарка с очередным порядковым номером. Соблюдает лимит тиража. */
fun Transaction.mintItem(
    modelId: Long,
    ownerId: Long,
    transferType: String = "MINT",
    priceStars: Long? = null,
    message: String? = null,
): Long {
    val model = GiftModels.selectAll().where { GiftModels.id eq modelId }.forUpdate().singleOrNull()
        ?: notFound("Модель подарка не найдена")
    val nextSerial = model[GiftModels.minted] + 1
    val limit = model[GiftModels.supplyLimit]
    if (limit != null && nextSerial > limit) conflict("Тираж модели исчерпан")
    GiftModels.update({ GiftModels.id eq modelId }) { it[GiftModels.minted] = nextSerial }
    val itemId = GiftItems.insert {
        it[GiftItems.modelId] = modelId
        it[GiftItems.serial] = nextSerial
        it[GiftItems.ownerId] = ownerId
    }[GiftItems.id]
    recordGiftTransfer(itemId, null, ownerId, transferType, priceStars, message)
    return itemId
}

fun userDto(r: ResultRow, urls: Urls? = null): UserDto {
    val now = Instant.now()
    val activePremium = r[Users.premiumUntil]?.takeIf { it.isAfter(now) }
    return UserDto(
        id = r[Users.id],
        username = r[Users.username],
        displayName = r[Users.displayName],
        bio = r[Users.bio],
        avatarUrl = urls?.file(r[Users.avatarFile]),
        role = r[Users.role],
        stars = r[Users.stars],
        premiumUntil = activePremium?.toString(),
        isBanned = r[Users.isBanned],
        banReason = r[Users.banReason],
        telegramLinked = r[Users.telegramUserId] != null,
        welcomeBonusClaimed = r[Users.welcomeBonusClaimed],
        createdAt = r[Users.createdAt].toString(),
    )
}

fun modelDto(r: ResultRow, urls: Urls) = GiftModelDto(
    id = r[GiftModels.id],
    collectionId = r[GiftModels.collectionId],
    name = r[GiftModels.name],
    description = r[GiftModels.description],
    category = r[GiftModels.category],
    rarity = r[GiftModels.rarity],
    imageUrl = urls.file(r[GiftModels.imageFile])!!,
    animationUrl = urls.file(r[GiftModels.animationFile]),
    supplyLimit = r[GiftModels.supplyLimit],
    minted = r[GiftModels.minted],
    priceStars = r[GiftModels.priceStars],
)

fun itemDto(r: ResultRow, urls: Urls) = GiftItemDto(r[GiftItems.id], r[GiftItems.serial], modelDto(r, urls))
