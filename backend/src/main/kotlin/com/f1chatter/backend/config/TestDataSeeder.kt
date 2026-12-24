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
    private val environment: Environment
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
        val users = seedUsers()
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
            SeedDriver("norris", "NOR", "4", "Lando", "Norris", "1999-11-13", "British", "mclaren", 1),
            SeedDriver("piastri", "PIA", "81", "Oscar", "Piastri", "2001-04-06", "Australian", "mclaren", 2),
            SeedDriver("max_verstappen", "VER", "1", "Max", "Verstappen", "1997-09-30", "Dutch", "red_bull", 3),
            SeedDriver("russell", "RUS", "63", "George", "Russell", "1998-02-15", "British", "mercedes", 4),
            SeedDriver("leclerc", "LEC", "16", "Charles", "Leclerc", "1997-10-16", "Monegasque", "ferrari", 5),
            SeedDriver("antonelli", "ANT", "12", "Andrea Kimi", "Antonelli", "2006-08-25", "Italian", "mercedes", 6),
            SeedDriver("hamilton", "HAM", "44", "Lewis", "Hamilton", "1985-01-07", "British", "ferrari", 7),
            SeedDriver("albon", "ALB", "23", "Alexander", "Albon", "1996-03-23", "Thai", "williams", 8),
            SeedDriver("lawson", "LAW", "30", "Liam", "Lawson", "2002-02-11", "New Zealander", "rb", 9),
            SeedDriver("hadjar", "HAD", "6", "Isack", "Hadjar", "2004-09-28", "French", "red_bull", 10),
            SeedDriver("arvid_lindblad", "LIN", "41", "Arvid", "Lindblad", "2007-08-08", "British", "rb", 11),
            SeedDriver("sainz", "SAI", "55", "Carlos", "Sainz", "1994-09-01", "Spanish", "williams", 12),
            SeedDriver("bearman", "BEA", "87", "Oliver", "Bearman", "2005-05-08", "British", "haas", 13),
            SeedDriver("alonso", "ALO", "14", "Fernando", "Alonso", "1981-07-29", "Spanish", "aston_martin", 14),
            SeedDriver("stroll", "STR", "18", "Lance", "Stroll", "1998-10-29", "Canadian", "aston_martin", 15),
            SeedDriver("hulkenberg", "HUL", "27", "Nico", "Hülkenberg", "1987-08-19", "German", "audi", 16),
            SeedDriver("ocon", "OCO", "31", "Esteban", "Ocon", "1996-09-17", "French", "haas", 17),
            SeedDriver("bortoleto", "BOR", "5", "Gabriel", "Bortoleto", "2004-10-14", "Brazilian", "audi", 18),
            SeedDriver("gasly", "GAS", "10", "Pierre", "Gasly", "1996-02-07", "French", "alpine", 19),
            SeedDriver("colapinto", "COL", "43", "Franco", "Colapinto", "2003-05-27", "Argentine", "alpine", 20),
            SeedDriver("perez", "PER", "11", "Sergio", "Pérez", "1990-01-26", "Mexican", "cadillac", 21),
            SeedDriver("bottas", "BOT", "77", "Valtteri", "Bottas", "1989-08-28", "Finnish", "cadillac", 22),
            // Stood in for a race or two, so they are in the standings but hold no race seat.
            SeedDriver("ryo_hirakawa", "HIR", "50", "Ryo", "Hirakawa", "1994-03-07", "Japanese", "haas", 23),
            SeedDriver("rafael_camara", "CAM", "51", "Rafael", "Camara", "2005-05-05", "Brazilian", "haas", 24),
            SeedDriver("tsunoda", "TSU", "22", "Yuki", "Tsunoda", "2000-05-11", "Japanese", "rb", 25)
        )

        // Rookies who only ran a practice session: no team, no standings position.
        val reserveDrivers = listOf(
            SeedDriver("paul_aron", "ARO", null, "Paul", "Aron", "2004-02-04", "Estonian", null, null),
            SeedDriver("dino_beganovic", "BEG", "38", "Dino", "Beganovic", "2004-01-19", "Swedish", null, null),
            SeedDriver("luke_browning", "BRO", "46", "Luke", "Browning", "2002-01-31", "British", null, null),
            SeedDriver("jak_crawford", "CRA", "34", "Jak", "Crawford", "2005-05-02", "American", null, null),
            SeedDriver("colton_herta", "HER", null, "Colton", "Herta", "2000-03-30", "American", null, null),
            SeedDriver("ayumu_iwasa", "IWA", "36", "Ayumu", "Iwasa", "2001-09-22", "Japanese", null, null),
            SeedDriver("gabriele_mini", "MIN", "61", "Gabriele", "Mini", "2005-03-20", "Italian", null, null),
            SeedDriver("leonardo_fornaroli", "FOR", "67", "Leonardo", "Fornaroli", "2004-12-03", "Italian", null, null)
        )

        val drivers = (raceDrivers + reserveDrivers).map { seed ->
            Driver(
                id = seed.id,
                code = seed.code,
                permanentNumber = seed.number,
                givenName = seed.givenName,
                familyName = seed.familyName,
                dateOfBirth = seed.dateOfBirth,
                nationality = seed.nationality,
                url = "",
                constructor = seed.constructorId?.let { constructors[it] },
                standingsPosition = seed.standingsPosition
            )
        }
        driverRepository.saveAll(drivers)
    }

    private data class SeedDriver(
        val id: String,
        val code: String,
        val number: String?,
        val givenName: String,
        val familyName: String,
        val dateOfBirth: String,
        val nationality: String,
        val constructorId: String?,
        val standingsPosition: Int?
    )

    /** Only drivers who hold a race seat can show up on a podium. */
    private fun raceSeatDriverIds(): List<String> =
        driverRepository.findAll()
            .filter { it.constructor != null && (it.standingsPosition ?: Int.MAX_VALUE) <= 22 }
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
                time = LocalTime.of(14, 0)
            )

            race.practice1Date = date.minusDays(2)
            race.practice1Time = LocalTime.of(11, 30)
            race.qualifyingDate = date.minusDays(1)
            race.qualifyingTime = LocalTime.of(14, 0)

            if (isSprint) {
                race.isSprintWeekend = true
                race.sprintQualifyingDate = date.minusDays(2)
                race.sprintQualifyingTime = LocalTime.of(14, 30)
                race.sprintDate = date.minusDays(1)
                race.sprintTime = LocalTime.of(11, 0)
            } else {
                race.practice2Date = date.minusDays(2)
                race.practice2Time = LocalTime.of(15, 0)
                race.practice3Date = date.minusDays(1)
                race.practice3Time = LocalTime.of(11, 30)
            }

            if (round <= COMPLETED_ROUNDS) {
                val podium = podiumPool.shuffled(random).take(4)
                race.firstPlaceDriverId = podium[0]
                race.secondPlaceDriverId = podium[1]
                race.thirdPlaceDriverId = podium[2]
                race.fastestLapDriverId = podium[3]
                race.driverOfTheDayId = podium[1]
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
                val podium = podiumPool.shuffled(random).take(3)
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
                val accuracy = 0.75 - (userIndex * 0.13)
                fun pick(actual: String?): String =
                    if (actual != null && random.nextDouble() < accuracy) actual
                    else podiumPool.random(random)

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
            val random = Random(RANDOM_SEED + 100 + userIndex)

            completed.forEach { sprintRace ->
                val accuracy = 0.70 - (userIndex * 0.12)
                fun pick(actual: String?): String =
                    if (actual != null && random.nextDouble() < accuracy) actual
                    else podiumPool.random(random)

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

    private val CIRCUITS = listOf(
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
