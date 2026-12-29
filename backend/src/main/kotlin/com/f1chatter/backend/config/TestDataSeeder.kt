package com.f1chatter.backend.config

import com.f1chatter.backend.model.Constructor
import com.f1chatter.backend.model.Driver
import com.f1chatter.backend.model.Prediction
import com.f1chatter.backend.model.Race
import com.f1chatter.backend.model.SprintPrediction
import com.f1chatter.backend.model.SprintRace
import com.f1chatter.backend.model.User
import com.f1chatter.backend.repository.ConstructorRepository
import com.f1chatter.backend.repository.DriverRepository
import com.f1chatter.backend.repository.PredictionRepository
import com.f1chatter.backend.repository.RaceRepository
import com.f1chatter.backend.repository.SprintPredictionRepository
import com.f1chatter.backend.repository.SprintRaceRepository
import com.f1chatter.backend.repository.UserRepository
import com.f1chatter.backend.service.PredictionService
import com.f1chatter.backend.service.SprintPredictionService
import io.github.oshai.kotlinlogging.KotlinLogging
import org.springframework.boot.context.event.ApplicationReadyEvent
import org.springframework.context.ApplicationListener
import org.springframework.context.annotation.Profile
import org.springframework.core.env.Environment
import org.springframework.data.repository.findByIdOrNull
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.stereotype.Component
import java.time.LocalDate
import java.time.LocalTime
import kotlin.random.Random

/**
 * Fills the database with a complete, self-contained season so the app can be worked on
 * between two real seasons, when the live APIs have no upcoming race to predict.
 *
 * Only active under the `seed` profile:
 *
 *     ./gradlew bootRun --args='--spring.profiles.active=dev,seed'
 *
 * It replaces everything it owns on every start, so never point it at a database you care
 * about. Running it together with the `render` profile is refused outright.
 *
 * What it produces, relative to today:
 * - rounds 1-6 finished, with results and scored predictions from five fake users
 * - round 7 four days out, so the prediction form is open and the deadline has not passed
 * - rounds 8-23 further in the future
 * - round 3 a finished sprint weekend, round 8 an upcoming one
 * - Haas with four drivers and Racing Bulls with three, so the stand-in handling is visible
 */
@Component
@Profile("seed")
class TestDataSeeder(
    private val constructorRepository: ConstructorRepository,
    private val driverRepository: DriverRepository,
    private val raceRepository: RaceRepository,
    private val sprintRaceRepository: SprintRaceRepository,
    private val userRepository: UserRepository,
    private val predictionRepository: PredictionRepository,
    private val sprintPredictionRepository: SprintPredictionRepository,
    private val predictionService: PredictionService,
    private val sprintPredictionService: SprintPredictionService,
    private val environment: Environment,
    private val jdbcTemplate: JdbcTemplate
) : ApplicationListener<ApplicationReadyEvent> {

    private val logger = KotlinLogging.logger {}

    private companion object {
        const val TOTAL_ROUNDS = 23
        const val COMPLETED_ROUNDS = 6
        const val NEXT_ROUND = COMPLETED_ROUNDS + 1
        const val DAYS_UNTIL_NEXT_RACE = 4L
        const val FINISHED_SPRINT_ROUND = 3
        const val UPCOMING_SPRINT_ROUND = 8

        /** Fixed so two runs produce the same league table. */
        const val RANDOM_SEED = 20_260_315L

        /** Race start, and the session times derived from it. */
        val RACE_START: LocalTime = LocalTime.of(14, 0)
        val PRACTICE_1_START: LocalTime = LocalTime.of(11, 30)
        val PRACTICE_2_START: LocalTime = LocalTime.of(15, 0)
        val PRACTICE_3_START: LocalTime = LocalTime.of(11, 30)
        val QUALIFYING_START: LocalTime = LocalTime.of(14, 0)
        val SPRINT_QUALIFYING_START: LocalTime = LocalTime.of(14, 30)
        val SPRINT_START: LocalTime = LocalTime.of(11, 0)

        const val DAYS_BEFORE_RACE_EARLY_SESSION = 2L
        const val DAYS_BEFORE_RACE_LATE_SESSION = 1L

        /** A podium plus the fastest-lap driver. */
        const val RESULT_DRIVERS = 4
        const val PODIUM_SIZE = 3

        /** Share of predictions the best player gets right, dropping off per player. */
        const val TOP_PLAYER_ACCURACY = 0.75
        const val TOP_PLAYER_SPRINT_ACCURACY = 0.70
        const val ACCURACY_DROP_PER_PLAYER = 0.13
        const val SPRINT_ACCURACY_DROP_PER_PLAYER = 0.12

        /** Keeps the sprint prediction seeds clear of the race prediction seeds. */
        const val SPRINT_SEED_OFFSET = 100

        /** Standings positions above this belong to stand-ins, not to a race seat. */
        const val LAST_RACE_SEAT_POSITION = 22

        val CIRCUITS = listOf(
            SeedCircuit("Australian Grand Prix", "albert_park", "Albert Park Circuit", "Australia", "Melbourne"),
            SeedCircuit("Chinese Grand Prix", "shanghai", "Shanghai International Circuit", "China", "Shanghai"),
            SeedCircuit("Japanese Grand Prix", "suzuka", "Suzuka Circuit", "Japan", "Suzuka"),
            SeedCircuit("Bahrain Grand Prix", "bahrain", "Bahrain International Circuit", "Bahrain", "Sakhir"),
            SeedCircuit("Saudi Arabian Grand Prix", "jeddah", "Jeddah Corniche Circuit", "Saudi Arabia", "Jeddah"),
            SeedCircuit("Miami Grand Prix", "miami", "Miami International Autodrome", "USA", "Miami"),
            SeedCircuit("Canadian Grand Prix", "villeneuve", "Circuit Gilles Villeneuve", "Canada", "Montreal"),
            SeedCircuit("Monaco Grand Prix", "monaco", "Circuit de Monaco", "Monaco", "Monte-Carlo"),
            SeedCircuit("Spanish Grand Prix", "catalunya", "Circuit de Barcelona-Catalunya", "Spain", "Montmeló"),
            SeedCircuit("Austrian Grand Prix", "red_bull_ring", "Red Bull Ring", "Austria", "Spielberg"),
            SeedCircuit("British Grand Prix", "silverstone", "Silverstone Circuit", "UK", "Silverstone"),
            SeedCircuit("Belgian Grand Prix", "spa", "Circuit de Spa-Francorchamps", "Belgium", "Spa"),
            SeedCircuit("Hungarian Grand Prix", "hungaroring", "Hungaroring", "Hungary", "Budapest"),
            SeedCircuit("Dutch Grand Prix", "zandvoort", "Circuit Park Zandvoort", "Netherlands", "Zandvoort"),
            SeedCircuit("Italian Grand Prix", "monza", "Autodromo Nazionale di Monza", "Italy", "Monza"),
            SeedCircuit("Spanish Grand Prix (Madrid)", "madring", "Madring", "Spain", "Madrid"),
            SeedCircuit("Azerbaijan Grand Prix", "baku", "Baku City Circuit", "Azerbaijan", "Baku"),
            SeedCircuit("Singapore Grand Prix", "marina_bay", "Marina Bay Street Circuit", "Singapore", "Singapore"),
            SeedCircuit("United States Grand Prix", "americas", "Circuit of the Americas", "USA", "Austin"),
            SeedCircuit("Mexico City Grand Prix", "rodriguez", "Autódromo Hermanos Rodríguez", "Mexico", "Mexico City"),
            SeedCircuit("São Paulo Grand Prix", "interlagos", "Autódromo José Carlos Pace", "Brazil", "São Paulo"),
            SeedCircuit("Las Vegas Grand Prix", "vegas", "Las Vegas Strip Street Circuit", "USA", "Las Vegas"),
            SeedCircuit("Abu Dhabi Grand Prix", "yas_marina", "Yas Marina Circuit", "UAE", "Abu Dhabi")
        )
    }

    override fun onApplicationEvent(event: ApplicationReadyEvent) {
        if (environment.activeProfiles.contains("render")) {
            logger.error { "Refusing to seed test data: the render profile is active" }
            return
        }

        logger.info { "Seeding test data (seed profile active)" }

        clearExistingData()
        val constructors = seedConstructors()
        seedDrivers(constructors)
        val races = seedRaces()
        val sprintRaces = seedSprintRaces(races)
        // The test user predicts alongside the rest: signed in as them, you want to see
        // your own scores and your own line in the championship graph.
        val users = seedUsers() + seedTestUser()
        seedPredictions(users, races)
        seedSprintPredictions(users, sprintRaces)

        val nextRace = races.first { it.round == NEXT_ROUND }
        logger.info {
            "Test data ready: ${races.size} races, ${driverRepository.count()} drivers, " +
                "${users.size} users. Next race is ${nextRace.raceName} on ${nextRace.date}"
        }
    }

    private fun clearExistingData() {
        predictionRepository.deleteAll()
        sprintPredictionRepository.deleteAll()
        sprintRaceRepository.deleteAll()
        raceRepository.deleteAll()
        driverRepository.deleteAll()
        constructorRepository.deleteAll()
        userRepository.deleteAll()
    }

    // ---------------------------------------------------------------- teams and drivers

    private fun seedConstructors(): Map<String, Constructor> {
        val constructors = listOf(
            Constructor("mclaren", "McLaren", "British", ""),
            Constructor("red_bull", "Red Bull", "Austrian", ""),
            Constructor("mercedes", "Mercedes", "German", ""),
            Constructor("ferrari", "Ferrari", "Italian", ""),
            Constructor("williams", "Williams", "British", ""),
            Constructor("rb", "RB F1 Team", "Italian", ""),
            Constructor("haas", "Haas F1 Team", "American", ""),
            Constructor("aston_martin", "Aston Martin", "British", ""),
            Constructor("audi", "Audi", "German", ""),
            Constructor("alpine", "Alpine F1 Team", "French", ""),
            Constructor("cadillac", "Cadillac F1 Team", "American", "")
        )
        return constructorRepository.saveAll(constructors).associateBy { it.id }
    }

    /**
     * The race drivers carry a standings position; Haas has four and Racing Bulls three,
     * because a reserve stood in for a race. The FP1-only rookies at the end have neither a
     * team nor a position, exactly like the real Jolpica season list.
     */
    private fun seedDrivers(constructors: Map<String, Constructor>) {
        val raceDrivers = listOf(
            SeedDriver("norris", "NOR", "4", "Lando", "Norris", "1999-11-13", "British", "mclaren"),
            SeedDriver("piastri", "PIA", "81", "Oscar", "Piastri", "2001-04-06", "Australian", "mclaren"),
            SeedDriver("max_verstappen", "VER", "1", "Max", "Verstappen", "1997-09-30", "Dutch", "red_bull"),
            SeedDriver("russell", "RUS", "63", "George", "Russell", "1998-02-15", "British", "mercedes"),
            SeedDriver("leclerc", "LEC", "16", "Charles", "Leclerc", "1997-10-16", "Monegasque", "ferrari"),
            SeedDriver("antonelli", "ANT", "12", "Andrea Kimi", "Antonelli", "2006-08-25", "Italian", "mercedes"),
            SeedDriver("hamilton", "HAM", "44", "Lewis", "Hamilton", "1985-01-07", "British", "ferrari"),
            SeedDriver("albon", "ALB", "23", "Alexander", "Albon", "1996-03-23", "Thai", "williams"),
            SeedDriver("lawson", "LAW", "30", "Liam", "Lawson", "2002-02-11", "New Zealander", "rb"),
            SeedDriver("hadjar", "HAD", "6", "Isack", "Hadjar", "2004-09-28", "French", "red_bull"),
            SeedDriver("arvid_lindblad", "LIN", "41", "Arvid", "Lindblad", "2007-08-08", "British", "rb"),
            SeedDriver("sainz", "SAI", "55", "Carlos", "Sainz", "1994-09-01", "Spanish", "williams"),
            SeedDriver("bearman", "BEA", "87", "Oliver", "Bearman", "2005-05-08", "British", "haas"),
            SeedDriver("alonso", "ALO", "14", "Fernando", "Alonso", "1981-07-29", "Spanish", "aston_martin"),
            SeedDriver("stroll", "STR", "18", "Lance", "Stroll", "1998-10-29", "Canadian", "aston_martin"),
            SeedDriver("hulkenberg", "HUL", "27", "Nico", "Hülkenberg", "1987-08-19", "German", "audi"),
            SeedDriver("ocon", "OCO", "31", "Esteban", "Ocon", "1996-09-17", "French", "haas"),
            SeedDriver("bortoleto", "BOR", "5", "Gabriel", "Bortoleto", "2004-10-14", "Brazilian", "audi"),
            SeedDriver("gasly", "GAS", "10", "Pierre", "Gasly", "1996-02-07", "French", "alpine"),
            SeedDriver("colapinto", "COL", "43", "Franco", "Colapinto", "2003-05-27", "Argentine", "alpine"),
            SeedDriver("perez", "PER", "11", "Sergio", "Pérez", "1990-01-26", "Mexican", "cadillac"),
            SeedDriver("bottas", "BOT", "77", "Valtteri", "Bottas", "1989-08-28", "Finnish", "cadillac"),
            // Stood in for a race or two, so they are in the standings but hold no race seat.
            SeedDriver("ryo_hirakawa", "HIR", "50", "Ryo", "Hirakawa", "1994-03-07", "Japanese", "haas"),
            SeedDriver("rafael_camara", "CAM", "51", "Rafael", "Camara", "2005-05-05", "Brazilian", "haas"),
            SeedDriver("tsunoda", "TSU", "22", "Yuki", "Tsunoda", "2000-05-11", "Japanese", "rb")
        )

        // Rookies who only ran a practice session: no team, no standings position.
        val reserveDrivers = listOf(
            SeedDriver("paul_aron", "ARO", null, "Paul", "Aron", "2004-02-04", "Estonian", null),
            SeedDriver("dino_beganovic", "BEG", "38", "Dino", "Beganovic", "2004-01-19", "Swedish", null),
            SeedDriver("luke_browning", "BRO", "46", "Luke", "Browning", "2002-01-31", "British", null),
            SeedDriver("jak_crawford", "CRA", "34", "Jak", "Crawford", "2005-05-02", "American", null),
            SeedDriver("colton_herta", "HER", null, "Colton", "Herta", "2000-03-30", "American", null),
            SeedDriver("ayumu_iwasa", "IWA", "36", "Ayumu", "Iwasa", "2001-09-22", "Japanese", null),
            SeedDriver("gabriele_mini", "MIN", "61", "Gabriele", "Mini", "2005-03-20", "Italian", null),
            SeedDriver("leonardo_fornaroli", "FOR", "67", "Leonardo", "Fornaroli", "2004-12-03", "Italian", null)
        )

        // raceDrivers is listed in standings order, so the index is the position.
        val drivers = raceDrivers.mapIndexed { index, seed -> seed.toDriver(constructors, index + 1) } +
            reserveDrivers.map { seed -> seed.toDriver(constructors, standingsPosition = null) }

        driverRepository.saveAll(drivers)
    }

    private fun SeedDriver.toDriver(
        constructors: Map<String, Constructor>,
        standingsPosition: Int?
    ) = Driver(
        id = id,
        code = code,
        permanentNumber = number,
        givenName = givenName,
        familyName = familyName,
        dateOfBirth = dateOfBirth,
        nationality = nationality,
        url = "",
        constructor = constructorId?.let { constructors[it] },
        standingsPosition = standingsPosition
    )

    private data class SeedDriver(
        val id: String,
        val code: String,
        val number: String?,
        val givenName: String,
        val familyName: String,
        val dateOfBirth: String,
        val nationality: String,
        val constructorId: String?
    )

    /** Only drivers who hold a race seat can show up on a podium. */
    private fun raceSeatDriverIds(): List<String> =
        driverRepository.findAll()
            .filter { it.constructor != null && (it.standingsPosition ?: Int.MAX_VALUE) <= LAST_RACE_SEAT_POSITION }
            .sortedBy { it.standingsPosition }
            .map { it.id }

    // ------------------------------------------------------------------------- calendar

    private fun seedRaces(): List<Race> {
        val season = LocalDate.now().year
        val nextRaceDate = LocalDate.now().plusDays(DAYS_UNTIL_NEXT_RACE)
        val podiumPool = raceSeatDriverIds()
        val random = Random(RANDOM_SEED)

        val races = CIRCUITS.take(TOTAL_ROUNDS).mapIndexed { index, circuit ->
            val round = index + 1
            val date = nextRaceDate.plusWeeks((round - NEXT_ROUND).toLong())
            val isSprint = round == FINISHED_SPRINT_ROUND || round == UPCOMING_SPRINT_ROUND

            val race = Race(
                id = "$season-$round",
                season = season,
                round = round,
                raceName = circuit.raceName,
                circuitId = circuit.circuitId,
                circuitName = circuit.circuitName,
                country = circuit.country,
                locality = circuit.locality,
                date = date,
                time = RACE_START
            )

            race.practice1Date = date.minusDays(DAYS_BEFORE_RACE_EARLY_SESSION)
            race.practice1Time = PRACTICE_1_START
            race.qualifyingDate = date.minusDays(DAYS_BEFORE_RACE_LATE_SESSION)
            race.qualifyingTime = QUALIFYING_START

            if (isSprint) {
                race.isSprintWeekend = true
                race.sprintQualifyingDate = date.minusDays(DAYS_BEFORE_RACE_EARLY_SESSION)
                race.sprintQualifyingTime = SPRINT_QUALIFYING_START
                race.sprintDate = date.minusDays(DAYS_BEFORE_RACE_LATE_SESSION)
                race.sprintTime = SPRINT_START
            } else {
                race.practice2Date = date.minusDays(DAYS_BEFORE_RACE_EARLY_SESSION)
                race.practice2Time = PRACTICE_2_START
                race.practice3Date = date.minusDays(DAYS_BEFORE_RACE_LATE_SESSION)
                race.practice3Time = PRACTICE_3_START
            }

            if (round <= COMPLETED_ROUNDS) {
                val classification = podiumPool.shuffled(random).take(RESULT_DRIVERS)
                val (first, second, third) = classification
                race.firstPlaceDriverId = first
                race.secondPlaceDriverId = second
                race.thirdPlaceDriverId = third
                race.fastestLapDriverId = classification[PODIUM_SIZE]
                race.driverOfTheDayId = second
                race.raceCompleted = true
            }

            race
        }

        return raceRepository.saveAll(races).toList()
    }

    private fun seedSprintRaces(races: List<Race>): List<SprintRace> {
        val podiumPool = raceSeatDriverIds()
        val random = Random(RANDOM_SEED + 1)

        val sprintRaces = races.filter { it.isSprintWeekend == true }.map { race ->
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

            if (race.raceCompleted) {
                val podium = podiumPool.shuffled(random).take(PODIUM_SIZE)
                sprintRace.firstPlaceDriverId = podium[0]
                sprintRace.secondPlaceDriverId = podium[1]
                sprintRace.thirdPlaceDriverId = podium[2]
                sprintRace.sprintCompleted = true
            }

            sprintRace
        }

        return sprintRaceRepository.saveAll(sprintRaces).toList()
    }

    // ------------------------------------------------------------- users and predictions

    private fun seedUsers(): List<User> {
        val users = listOf(
            "Rick Veenstra" to "rick",
            "Daan de Vries" to "daan",
            "Sophie Jansen" to "sophie",
            "Tom Bakker" to "tom",
            "Noor el Amrani" to "noor"
        ).map { (name, handle) ->
            User(
                facebookId = "seed-$handle",
                name = name,
                email = "$handle@seed.local",
                profilePictureUrl = null
            )
        }
        return userRepository.saveAll(users).toList()
    }

    /**
     * Gives [User.TEST_USER] a real row.
     *
     * On the dev profile `AuthController` accepts a fixed bearer token and answers with that
     * identity, but nothing ever persisted it. Saving a prediction as the test user therefore
     * failed on the foreign key from `predictions` to `users`. Its id is fixed at 0, which an
     * identity column will not accept through JPA, so insert it directly.
     */
    private fun seedTestUser(): User {
        val template = User.TEST_USER
        val testUserId = checkNotNull(template.id) { "User.TEST_USER must carry a fixed id" }
        val saved = userRepository.save(template.copy(id = null))

        // Re-key rather than insert by hand, so the row keeps whatever columns the entity
        // gains later without this seeder having to know about them.
        jdbcTemplate.update("UPDATE users SET id = ? WHERE id = ?", testUserId, saved.id)

        // Re-read: the instance above still carries the generated id, and a prediction
        // pointing at that id would fail the foreign key now the row has moved to 0.
        return checkNotNull(userRepository.findByIdOrNull(testUserId)) {
            "Test user row disappeared after re-keying"
        }
    }

    /**
     * Gives every user a prediction on every finished race, part right and part wrong so the
     * league table spreads out, then lets the real scoring logic fill in the points.
     */
    private fun seedPredictions(users: List<User>, races: List<Race>) {
        val podiumPool = raceSeatDriverIds()
        val completed = races.filter { it.raceCompleted }

        users.forEachIndexed { userIndex, user ->
            val random = Random(RANDOM_SEED + userIndex)

            completed.forEach { race ->
                // The further down this list a user sits, the less often they guess right.
                val accuracy = TOP_PLAYER_ACCURACY - (userIndex * ACCURACY_DROP_PER_PLAYER)
                fun pick(actual: String?): String =
                    if (actual != null && random.nextDouble() < accuracy) {
                        actual
                    } else {
                        podiumPool.random(random)
                    }

                predictionRepository.save(
                    Prediction(
                        user = user,
                        race = race,
                        firstPlaceDriverId = pick(race.firstPlaceDriverId),
                        secondPlaceDriverId = pick(race.secondPlaceDriverId),
                        thirdPlaceDriverId = pick(race.thirdPlaceDriverId),
                        fastestLapDriverId = pick(race.fastestLapDriverId),
                        driverOfTheDayId = pick(race.driverOfTheDayId)
                    )
                )
            }
        }

        completed.forEach { predictionService.calculateScores(it.id) }
    }

    private fun seedSprintPredictions(users: List<User>, sprintRaces: List<SprintRace>) {
        val podiumPool = raceSeatDriverIds()
        val completed = sprintRaces.filter { it.sprintCompleted }

        users.forEachIndexed { userIndex, user ->
            val random = Random(RANDOM_SEED + SPRINT_SEED_OFFSET + userIndex)

            completed.forEach { sprintRace ->
                val accuracy = TOP_PLAYER_SPRINT_ACCURACY - (userIndex * SPRINT_ACCURACY_DROP_PER_PLAYER)
                fun pick(actual: String?): String =
                    if (actual != null && random.nextDouble() < accuracy) {
                        actual
                    } else {
                        podiumPool.random(random)
                    }

                sprintPredictionRepository.save(
                    SprintPrediction(
                        user = user,
                        sprintRace = sprintRace,
                        firstPlaceDriverId = pick(sprintRace.firstPlaceDriverId),
                        secondPlaceDriverId = pick(sprintRace.secondPlaceDriverId),
                        thirdPlaceDriverId = pick(sprintRace.thirdPlaceDriverId)
                    )
                )
            }
        }

        completed.forEach { sprintPredictionService.calculateSprintScores(it.id) }
    }

    private data class SeedCircuit(
        val raceName: String,
        val circuitId: String,
        val circuitName: String,
        val country: String,
        val locality: String
    )
}
