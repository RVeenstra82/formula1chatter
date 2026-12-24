package com.f1chatter.backend.service

import com.f1chatter.backend.model.ApiCache
import com.f1chatter.backend.model.Constructor
import com.f1chatter.backend.model.Driver
import com.f1chatter.backend.model.Race
import com.f1chatter.backend.model.SprintRace
import com.f1chatter.backend.repository.ApiCacheRepository
import com.f1chatter.backend.repository.ConstructorRepository
import com.f1chatter.backend.repository.DriverRepository
import com.f1chatter.backend.repository.RaceRepository
import com.f1chatter.backend.repository.SprintRaceRepository
import com.f1chatter.backend.util.F1SeasonUtils
import com.fasterxml.jackson.core.type.TypeReference
import com.fasterxml.jackson.databind.ObjectMapper
import io.github.oshai.kotlinlogging.KotlinLogging
import org.springframework.beans.factory.annotation.Value
import org.springframework.data.repository.findByIdOrNull
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.web.client.HttpClientErrorException
import org.springframework.web.client.RestTemplate
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.pow

@Service
class JolpicaApiService(
    private val restTemplate: RestTemplate,
    private val objectMapper: ObjectMapper,
    private val raceRepository: RaceRepository,
    private val sprintRaceRepository: SprintRaceRepository,
    private val driverRepository: DriverRepository,
    private val constructorRepository: ConstructorRepository,
    private val apiCacheRepository: ApiCacheRepository,
    @param:Value("\${jolpica.api.base-url}")
    private val baseUrl: String,
    @param:Value("\${jolpica.api.rate-limit.requests-per-second:3}")
    private val requestsPerSecond: Int,
    @param:Value("\${jolpica.api.rate-limit.max-retries:3}")
    private val maxRetries: Int
) {
    private val logger = KotlinLogging.logger {}
    private val requestDelayMs = (MILLIS_PER_SECOND / requestsPerSecond)
    private var lastRequestTime = 0L

    private fun getCurrentSeason(): Int = F1SeasonUtils.getCurrentSeason()

    // L1 cache: in-memory for ultra-fast reads when the server is warm
    private val memoryCache = ConcurrentHashMap<String, Map<*, *>>()

    private fun clearExpiredMemoryCache() {
        val currentTime = System.currentTimeMillis()
        val expiredUrls = memoryCache.entries
            .filter { entry ->
                val timestamp = entry.value["_cacheTimestamp"] as? Long ?: 0L
                (currentTime - timestamp) > CACHE_EXPIRY_MS
            }
            .map { it.key }

        expiredUrls.forEach { memoryCache.remove(it) }
    }

    private fun storeInDatabaseCache(url: String, responseJson: String) {
        try {
            val now = LocalDateTime.now()
            val cacheEntry = ApiCache(
                url = url,
                responseData = responseJson,
                lastFetched = now,
                expiresAt = now.plusHours(CACHE_EXPIRY_HOURS),
                responseSize = responseJson.toByteArray().size
            )
            apiCacheRepository.save(cacheEntry)
            logger.debug { "Stored response in database cache for $url (${cacheEntry.responseSize} bytes)" }
        } catch (e: Exception) {
            logger.warn(e) { "Failed to store response in database cache for $url" }
        }
    }

    /**
     * Result of a paginated Jolpica fetch. [complete] is false when one of the pages failed,
     * so callers can avoid destructive actions (like pruning) on partial data.
     */
    private data class PagedResult(val items: List<Map<*, *>>, val complete: Boolean)

    /**
     * Jolpica paginates every collection endpoint and defaults to a limit of 30. A season can
     * easily return more than 30 drivers (regular drivers plus mandatory rookie FP1 entries),
     * so fetching a single page silently truncates the list. This walks all pages.
     */
    private fun fetchAllPages(
        requestUrl: String,
        extract: (Map<*, *>) -> List<Map<*, *>>
    ): PagedResult {
        val all = mutableListOf<Map<*, *>>()
        var offset = 0
        var page = 0

        while (page < MAX_PAGES) {
            val separator = if (requestUrl.contains("?")) "&" else "?"
            val url = "$requestUrl${separator}limit=$PAGE_SIZE&offset=$offset"

            val response = makeApiRequest(url, Map::class.java)
            if (response == null) {
                logger.warn { "Paginated fetch of $requestUrl failed at offset $offset" }
                return PagedResult(all, complete = false)
            }

            val data = response["MRData"] as? Map<*, *>
                ?: return PagedResult(all, complete = false)

            val items = extract(data)
            all.addAll(items)

            val total = when (val raw = data["total"]) {
                is Number -> raw.toInt()
                is String -> raw.toIntOrNull()
                else -> null
            }

            // No pagination metadata (or nothing left): treat what we have as the full result.
            if (items.isEmpty() || total == null || all.size >= total) {
                return PagedResult(all, complete = true)
            }

            offset += items.size
            page++
        }

        logger.warn { "Paginated fetch of $requestUrl hit the page limit of $MAX_PAGES" }
        return PagedResult(all, complete = false)
    }


    private fun loadFromDatabaseCache(url: String): Map<*, *>? {
        return try {
            val cached = apiCacheRepository.findValidCacheByUrl(url, LocalDateTime.now())
            if (cached != null) {
                val map = objectMapper.readValue(cached.responseData, object : TypeReference<Map<String, Any>>() {})
                // Populate L1 memory cache for subsequent fast reads
                val memoryCopy = HashMap(map)
                memoryCopy["_cacheTimestamp"] = System.currentTimeMillis()
                memoryCache[url] = memoryCopy
                logger.debug { "Loaded response from database cache (L2) for $url" }
                map
            } else {
                null
            }
        } catch (e: Exception) {
            logger.warn(e) { "Failed to load response from database cache for $url" }
            null
        }
    }

    private fun <T> makeApiRequest(url: String, responseType: Class<T>): T? {
        @Suppress("UNCHECKED_CAST")
        val cached = readFromCache(url, responseType) as T?
        if (cached != null) return cached

        throttle()

        // Try the request with exponential backoff for retries
        var retries = 0
        while (retries <= maxRetries) {
            try {
                lastRequestTime = System.currentTimeMillis()
                val response = restTemplate.getForObject(url, responseType)
                if (response is Map<*, *> && responseType == Map::class.java) {
                    writeToCache(url, response)
                }
                return response
            } catch (e: HttpClientErrorException) {
                // Anything other than a rate limit is the caller's problem.
                if (e.statusCode != HttpStatus.TOO_MANY_REQUESTS) throw e

                retries++
                backOffOrRethrow(url, retries, e)
            }
        }

        return null
    }

    private fun readFromCache(url: String, responseType: Class<*>): Map<*, *>? {
        if (responseType != Map::class.java) return null

        // L1: in-memory
        memoryCache[url]?.let {
            logger.debug { "Cache hit (L1 memory) for $url" }
            return it
        }

        // L2: database
        return loadFromDatabaseCache(url)
    }

    private fun writeToCache(url: String, response: Map<*, *>) {
        val responseCopy = HashMap(response)
        responseCopy["_cacheTimestamp"] = System.currentTimeMillis()
        memoryCache[url] = responseCopy

        // Store clean response (without _cacheTimestamp) in database
        storeInDatabaseCache(url, objectMapper.writeValueAsString(response))
    }

    /** Keeps us under the agreed requests-per-second against Jolpica. */
    private fun throttle() {
        val elapsedSinceLastRequest = System.currentTimeMillis() - lastRequestTime
        if (elapsedSinceLastRequest >= requestDelayMs || lastRequestTime <= 0) return

        val sleepTime = requestDelayMs - elapsedSinceLastRequest
        logger.debug { "Rate limiting: Sleeping for $sleepTime ms before next API request" }
        sleepQuietly(sleepTime)
    }

    private fun backOffOrRethrow(url: String, retries: Int, cause: HttpClientErrorException) {
        if (retries > maxRetries) {
            logger.error { "Max retries reached for API request to $url" }
            throw cause
        }

        val waitTime = (BACKOFF_BASE.pow(retries.toDouble())).toLong() * MILLIS_PER_SECOND
        logger.warn { "Rate limit exceeded. Retrying in $waitTime ms (retry $retries/$maxRetries)" }
        if (!sleepQuietly(waitTime)) throw cause
    }

    /** Returns false when the sleep was interrupted. */
    private fun sleepQuietly(millis: Long): Boolean = try {
        Thread.sleep(millis)
        true
    } catch (e: InterruptedException) {
        logger.debug(e) { "Interrupted while waiting between API requests" }
        Thread.currentThread().interrupt()
        false
    }

    fun fetchCurrentSeasonRaces() {
        // First check if we already have races for the current season in the database
        val currentSeason = getCurrentSeason()
        val existingRaces = raceRepository.findBySeason(currentSeason)

        if (existingRaces.isNotEmpty()) {
            logger.info { "Using ${existingRaces.size} existing races for season $currentSeason from database" }
            // Still fetch weekend schedules for existing races
            fetchWeekendSchedules(currentSeason)
            return
        }

        val url = "$baseUrl/$currentSeason.json"
        logger.info { "Fetching races from $url for season $currentSeason" }
        
        val races = fetchAllPages(url) { data ->
            val raceTable = data["RaceTable"] as? Map<*, *>
            raceTable?.get("Races") as? List<Map<*, *>> ?: emptyList()
        }.items

        races.forEach { raceMap ->
            val round = raceMap["round"].toString().toInt()
            val raceName = raceMap["raceName"].toString()

            val circuit = raceMap["Circuit"] as Map<*, *>
            val circuitId = circuit["circuitId"].toString()
            val circuitName = circuit["circuitName"].toString()

            val location = circuit["Location"] as Map<*, *>
            val locality = location["locality"].toString()
            val country = location["country"].toString()

            val date = LocalDate.parse(raceMap["date"].toString())

            val time = if (raceMap["time"] != null) {
                LocalTime.parse(raceMap["time"].toString().replace("Z", ""))
            } else {
                LocalTime.NOON
            }

            val raceId = "$currentSeason-$round"

            val race = Race(
                id = raceId,
                season = currentSeason,
                round = round,
                raceName = raceName,
                circuitId = circuitId,
                circuitName = circuitName,
                country = country,
                locality = locality,
                date = date,
                time = time
            )

            raceRepository.save(race)
        }

        logger.info { "Successfully imported ${races.size} races for season $currentSeason" }
    }

    fun fetchDriversForSeason(season: Int? = null, forceRefresh: Boolean = false) {
        // Use provided season or determine current season
        val dataYear = season ?: getCurrentSeason()

        if (!forceRefresh) {
            // Check if we already have drivers stored
            val existingDrivers = driverRepository.findAll().toList()
            val existingConstructors = constructorRepository.findAll().toList()

            // If we have drivers and constructors and they have relationships, we can skip fetching
            if (existingDrivers.isNotEmpty() && existingConstructors.isNotEmpty() &&
                existingDrivers.any { it.constructor != null }
            ) {
                logger.info {
                    "Using ${existingDrivers.size} existing drivers and " +
                        "${existingConstructors.size} constructors from database"
                }
                return
            }
        }

        logger.info { "Fetching drivers and constructors for season $dataYear (forceRefresh=$forceRefresh)" }
        fetchDrivers(dataYear)
        fetchConstructorsForSeason(dataYear)
        assignDriversToConstructors(dataYear)
    }

    private fun fetchDrivers(dataYear: Int) {
        val url = "$baseUrl/$dataYear/drivers.json"
        logger.info { "Fetching drivers from $url" }

        val result = fetchAllPages(url) { data ->
            val driverTable = data["DriverTable"] as? Map<*, *>
            driverTable?.get("Drivers") as? List<Map<*, *>> ?: emptyList()
        }
        val drivers = result.items

        if (drivers.isEmpty()) {
            logger.warn { "No drivers returned for season $dataYear, keeping existing driver data" }
            return
        }

        val existingById = driverRepository.findAll().associateBy { it.id }
        val fetchedIds = mutableSetOf<String>()

        drivers.forEach { driverMap ->
            val driverId = driverMap["driverId"].toString()
            val code = driverMap["code"]?.toString().orEmpty()
            val permanentNumber = driverMap["permanentNumber"]?.toString()
            val givenName = driverMap["givenName"].toString()
            val familyName = driverMap["familyName"].toString()
            val dateOfBirth = driverMap["dateOfBirth"].toString()
            val nationality = driverMap["nationality"].toString()
            val driverUrl = driverMap["url"].toString()

            fetchedIds.add(driverId)
            val existing = existingById[driverId]

            val driver = Driver(
                id = driverId,
                code = code,
                permanentNumber = permanentNumber,
                givenName = givenName,
                familyName = familyName,
                dateOfBirth = dateOfBirth,
                nationality = nationality,
                url = driverUrl
            )
            // Upsert rather than delete-and-recreate, so we keep data that only we have:
            // the OpenF1 headshot and the constructor assigned by a previous sync.
            driver.profilePictureUrl = existing?.profilePictureUrl
            driver.constructor = existing?.constructor
            driver.standingsPosition = existing?.standingsPosition

            driverRepository.save(driver)
        }

        // Only prune when every page came back; a partial fetch must never delete real drivers.
        if (result.complete) {
            val stale = existingById.values.filter { it.id !in fetchedIds }
            if (stale.isNotEmpty()) {
                logger.info { "Removing ${stale.size} drivers no longer listed for season $dataYear" }
                driverRepository.deleteAll(stale)
            }
        } else {
            logger.warn { "Driver fetch for season $dataYear was incomplete, skipping cleanup of stale drivers" }
        }

        logger.info { "Successfully imported ${drivers.size} drivers" }
    }

    private fun fetchConstructorsForSeason(season: Int) {
        val url = "$baseUrl/$season/constructors.json"
        logger.info { "Fetching constructors from $url" }
        
        val constructors = fetchAllPages(url) { data ->
            val constructorTable = data["ConstructorTable"] as? Map<*, *>
            constructorTable?.get("Constructors") as? List<Map<*, *>> ?: emptyList()
        }.items

        constructors.forEach { constructorMap ->
            val constructorId = constructorMap["constructorId"].toString()
            val name = constructorMap["name"].toString()
            val nationality = constructorMap["nationality"].toString()
            val constructorUrl = constructorMap["url"].toString()

            val constructor = Constructor(
                id = constructorId,
                name = name,
                nationality = nationality,
                url = constructorUrl
            )

            constructorRepository.save(constructor)
        }

        logger.info { "Successfully imported ${constructors.size} constructors" }
    }

    private fun assignDriversToConstructors(season: Int) {
        // First try driver standings (available once the season has started)
        val url = "$baseUrl/$season/driverStandings.json"
        logger.info { "Fetching driver standings to assign constructors from $url" }

        // The standings list itself is paginated by driver, so a 30-driver page would drop
        // the tail of the grid and leave those drivers without a constructor.
        val driverStandings = fetchAllPages(url) { data ->
            val standingsTable = data["StandingsTable"] as? Map<*, *>
            val standingsLists = standingsTable?.get("StandingsLists") as? List<Map<*, *>> ?: emptyList()
            if (standingsLists.isEmpty()) emptyList()
            else standingsLists[0]["DriverStandings"] as? List<Map<*, *>> ?: emptyList()
        }.items

        if (driverStandings.isNotEmpty()) {
            driverStandings.forEach { standingMap ->
                val driverId = (standingMap["Driver"] as Map<*, *>)["driverId"].toString()
                val position = standingMap["position"]?.toString()?.toIntOrNull()
                val constructorsList = (standingMap["Constructors"] as? List<Map<*, *>>).orEmpty()
                if (constructorsList.isNotEmpty()) {
                    val constructorId = constructorsList[0]["constructorId"].toString()
                    linkDriverToConstructor(driverId, constructorId, position)
                }
            }
            logger.info { "Assigned constructors via driver standings" }
            return
        }

        // Fallback: query each constructor's drivers (works before season starts)
        logger.info { "No standings available for season $season, fetching drivers per constructor" }
        val constructors = constructorRepository.findAll()
        constructors.forEach { constructor ->
            try {
                val driversUrl = "$baseUrl/$season/constructors/${constructor.id}/drivers.json"
                val drivers = fetchAllPages(driversUrl) { data ->
                    val driverTable = data["DriverTable"] as? Map<*, *>
                    driverTable?.get("Drivers") as? List<Map<*, *>> ?: emptyList()
                }.items

                drivers.forEach { driverMap ->
                    val driverId = driverMap["driverId"].toString()
                    linkDriverToConstructor(driverId, constructor.id)
                }
            } catch (e: Exception) {
                logger.error(e) { "Failed to fetch drivers for constructor ${constructor.name}" }
            }
        }
        logger.info { "Assigned constructors via per-constructor driver lists" }
    }

    private fun linkDriverToConstructor(
        driverId: String,
        constructorId: String,
        standingsPosition: Int? = null
    ) {
        val driver = driverRepository.findByIdOrNull(driverId)
        val constructor = constructorRepository.findByIdOrNull(constructorId)
        if (driver != null && constructor != null) {
            driver.constructor = constructor
            driver.standingsPosition = standingsPosition
            driverRepository.save(driver)
        }
    }

    fun updateRaceResults(raceId: String) {
        val race = raceRepository.findByIdOrNull(raceId) ?: return

        // If the race is already completed, no need to fetch results again
        if (race.raceCompleted) {
            logger.info { "Race ${race.raceName} is already completed, skipping result update" }
            return
        }

        val url = "$baseUrl/${race.season}/${race.round}/results.json"
        logger.info { "Fetching race results from $url" }

        val response = makeApiRequest(url, Map::class.java) ?: return
        val data = response["MRData"] as? Map<*, *>
        val raceTable = data?.get("RaceTable") as? Map<*, *>
        val races = (raceTable?.get("Races") as? List<Map<*, *>>).orEmpty()
        val results = (races.firstOrNull()?.get("Results") as? List<Map<*, *>>).orEmpty()

        // Nothing to record until the full podium is published.
        if (results.size < PODIUM_SIZE) return

        race.firstPlaceDriverId = results[0].driverId()
        race.secondPlaceDriverId = results[1].driverId()
        race.thirdPlaceDriverId = results[2].driverId()
        race.fastestLapDriverId = results.firstOrNull { it.fastestLapRank() == "1" }?.driverId()

        race.raceCompleted = true
        raceRepository.save(race)
        logger.info { "Successfully updated results for race ${race.raceName}" }
    }

    private fun Map<*, *>.driverId(): String = (this["Driver"] as Map<*, *>)["driverId"].toString()

    private fun Map<*, *>.fastestLapRank(): String? = (this["FastestLap"] as? Map<*, *>)?.get("rank")?.toString()

    fun fetchWeekendSchedules(season: Int) {
        logger.info { "Fetching weekend schedules for season $season" }

        val races = raceRepository.findBySeason(season)
        if (races.isEmpty()) {
            logger.warn { "No races found for season $season, cannot fetch weekend schedules" }
            return
        }

        races.forEach { race ->
            try {
                fetchWeekendScheduleForRace(race)
                // Rate limiting between requests
                Thread.sleep(requestDelayMs)
            } catch (e: Exception) {
                logger.error(e) { "Failed to fetch weekend schedule for race ${race.raceName}" }
            }
        }

        logger.info { "Completed fetching weekend schedules for ${races.size} races" }
    }

    fun fetchSprintRaces(season: Int) {
        logger.info { "Fetching sprint races for season $season" }

        val races = raceRepository.findBySeason(season)
        if (races.isEmpty()) {
            logger.warn { "No races found for season $season, cannot fetch sprint races" }
            return
        }

        races.forEach { race ->
            try {
                fetchSprintRaceForRace(race)
                // Rate limiting between requests
                Thread.sleep(requestDelayMs)
            } catch (e: Exception) {
                logger.error(e) { "Failed to fetch sprint race for race ${race.raceName}" }
            }
        }

        logger.info { "Completed fetching sprint races for ${races.size} races" }
    }

    private fun fetchWeekendScheduleForRace(race: Race) {
        val url = "$baseUrl/${race.season}/${race.round}.json"
        logger.debug { "Fetching weekend schedule from $url for race ${race.raceName}" }

        val response = makeApiRequest(url, Map::class.java) ?: return
        val raceData = response["MRData"] as? Map<*, *>
        val raceTable = raceData?.get("RaceTable") as? Map<*, *>
        val races = (raceTable?.get("Races") as? List<Map<*, *>>).orEmpty()

        if (races.isNotEmpty()) {
            val weekendData = races[0]

            // Extract practice and qualifying times
            val practice1 = weekendData["FirstPractice"] as? Map<*, *>
            val practice2 = weekendData["SecondPractice"] as? Map<*, *>
            val practice3 = weekendData["ThirdPractice"] as? Map<*, *>
            val qualifying = weekendData["Qualifying"] as? Map<*, *>

            // Extract sprint weekend information
            val sprint = weekendData["Sprint"] as? Map<*, *>
            val sprintQualifying = weekendData["SprintQualifying"] as? Map<*, *>

            // Update race with weekend schedule
            if (practice1 != null) {
                race.practice1Date = LocalDate.parse(practice1["date"].toString())
                race.practice1Time = LocalTime.parse(practice1["time"].toString().replace("Z", ""))
            }

            if (practice2 != null) {
                race.practice2Date = LocalDate.parse(practice2["date"].toString())
                race.practice2Time = LocalTime.parse(practice2["time"].toString().replace("Z", ""))
            }

            if (practice3 != null) {
                race.practice3Date = LocalDate.parse(practice3["date"].toString())
                race.practice3Time = LocalTime.parse(practice3["time"].toString().replace("Z", ""))
            }

            if (qualifying != null) {
                race.qualifyingDate = LocalDate.parse(qualifying["date"].toString())
                race.qualifyingTime = LocalTime.parse(qualifying["time"].toString().replace("Z", ""))
            }

            // Update sprint weekend information
            if (sprint != null) {
                race.isSprintWeekend = true
                race.sprintDate = LocalDate.parse(sprint["date"].toString())
                race.sprintTime = LocalTime.parse(sprint["time"].toString().replace("Z", ""))
            }

            if (sprintQualifying != null) {
                race.sprintQualifyingDate = LocalDate.parse(sprintQualifying["date"].toString())
                race.sprintQualifyingTime = LocalTime.parse(sprintQualifying["time"].toString().replace("Z", ""))
            }

            raceRepository.save(race)
            logger.debug { "Updated weekend schedule for race ${race.raceName}" }
        }
    }

    private fun fetchSprintRaceForRace(race: Race) {
        // Only fetch sprint race data if this is a sprint weekend
        if (race.isSprintWeekend != true) {
            return
        }

        val url = "$baseUrl/${race.season}/${race.round}/sprint.json"
        logger.debug { "Fetching sprint race data from $url for race ${race.raceName}" }

        val response = makeApiRequest(url, Map::class.java) ?: return
        val sprintData = response["MRData"] as? Map<*, *>
        val sprintTable = sprintData?.get("SprintTable") as? Map<*, *>
        val sprints = (sprintTable?.get("Sprints") as? List<Map<*, *>>).orEmpty()

        // The payload itself is only a confirmation that a sprint exists; the
        // schedule we store comes from the race we already have.
        if (sprints.isNotEmpty()) {
            // Check if sprint race already exists
            val existingSprintRace = sprintRaceRepository.findBySeasonAndRound(race.season, race.round)

            if (existingSprintRace == null) {
                // Create new sprint race
                val sprintRace = SprintRace(
                    id = "${race.season}-${race.round}-sprint",
                    season = race.season,
                    round = race.round,
                    raceName = "${race.raceName} Sprint",
                    circuitId = race.circuitId,
                    circuitName = race.circuitName,
                    country = race.country,
                    locality = race.locality,
                    date = race.sprintDate ?: race.date,
                    time = race.sprintTime ?: race.time,
                    sprintQualifyingDate = race.sprintQualifyingDate,
                    sprintQualifyingTime = race.sprintQualifyingTime
                )

                sprintRaceRepository.save(sprintRace)
                logger.debug { "Created sprint race for ${race.raceName}" }
            }
        }
    }

    // Periodically clear expired cache entries (L1 memory + L2 database)
    @org.springframework.scheduling.annotation.Scheduled(fixedRate = 3600000) // Once per hour
    fun cleanupCache() {
        logger.debug { "Cleaning up expired cache entries" }
        clearExpiredMemoryCache()
        logger.debug { "L1 memory cache size after cleanup: ${memoryCache.size}" }

        try {
            apiCacheRepository.deleteByExpiresAtBefore(LocalDateTime.now())
            val validCount = apiCacheRepository.countValidCaches(LocalDateTime.now())
            logger.debug { "L2 database cache: $validCount valid entries remaining" }
        } catch (e: Exception) {
            logger.warn(e) { "Failed to clean up database cache" }
        }
    }

    private companion object {
        const val MILLIS_PER_SECOND = 1_000L

        /** Jolpica race data is effectively static once published. */
        const val CACHE_EXPIRY_HOURS = 24L
        const val CACHE_EXPIRY_MS = CACHE_EXPIRY_HOURS * 60 * 60 * MILLIS_PER_SECOND

        /** Exponential backoff: 2s, 4s, 8s, ... after a 429. */
        const val BACKOFF_BASE = 2.0

        /** Results are only recorded once all three podium places are published. */
        const val PODIUM_SIZE = 3

        /** Jolpica's maximum page size; its default is only 30. */
        const val PAGE_SIZE = 100

        /** Safety net so a misbehaving API can never spin us forever. */
        const val MAX_PAGES = 20
    }
}
