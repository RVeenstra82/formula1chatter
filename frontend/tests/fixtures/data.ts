import type {
  Driver,
  LeaderboardEntry,
  Prediction,
  PredictionResult,
  Race,
  SprintPrediction,
  SprintRace,
  User,
} from '../../src/api/client';

/** Offset a date from today and format as the API does: "YYYY-MM-DD". */
export function dayOffset(days: number): string {
  const d = new Date();
  d.setDate(d.getDate() + days);
  return d.toISOString().split('T')[0];
}

/** A UTC time-of-day offset from now, formatted as "HH:MM:SS". */
export function hourOffset(hours: number): string {
  const d = new Date();
  d.setUTCHours(d.getUTCHours() + hours);
  return d.toISOString().split('T')[1].slice(0, 8);
}

export const testUser: User = {
  id: 7,
  name: 'Test User',
  email: 'testuser@f1chatter.com',
  profilePictureUrl: null,
};

export const otherUser: User = {
  id: 99,
  name: 'Rival User',
  email: 'rival@f1chatter.com',
  profilePictureUrl: null,
};

export const drivers: Driver[] = [
  {
    id: 'verstappen',
    code: 'VER',
    number: '1',
    firstName: 'Max',
    lastName: 'Verstappen',
    nationality: 'Dutch',
    constructorId: 'red_bull',
    constructorName: 'Red Bull',
    profilePictureUrl: null,
  },
  {
    id: 'norris',
    code: 'NOR',
    number: '4',
    firstName: 'Lando',
    lastName: 'Norris',
    nationality: 'British',
    constructorId: 'mclaren',
    constructorName: 'McLaren',
    profilePictureUrl: null,
  },
  {
    id: 'leclerc',
    code: 'LEC',
    number: '16',
    firstName: 'Charles',
    lastName: 'Leclerc',
    nationality: 'Monegasque',
    constructorId: 'ferrari',
    constructorName: 'Ferrari',
    profilePictureUrl: null,
  },
  {
    id: 'hamilton',
    code: 'HAM',
    number: '44',
    firstName: 'Lewis',
    lastName: 'Hamilton',
    nationality: 'British',
    constructorId: 'ferrari',
    constructorName: 'Ferrari',
    profilePictureUrl: null,
  },
  {
    id: 'russell',
    code: 'RUS',
    number: '63',
    firstName: 'George',
    lastName: 'Russell',
    nationality: 'British',
    constructorId: 'mercedes',
    constructorName: 'Mercedes',
    profilePictureUrl: null,
  },
  {
    id: 'piastri',
    code: 'PIA',
    number: '81',
    firstName: 'Oscar',
    lastName: 'Piastri',
    nationality: 'Australian',
    constructorId: 'mclaren',
    constructorName: 'McLaren',
    profilePictureUrl: null,
  },
];

const baseRace: Race = {
  id: '2026-1',
  season: 2026,
  round: 1,
  raceName: 'Australian Grand Prix',
  circuitName: 'Albert Park Grand Prix Circuit',
  country: 'Australia',
  locality: 'Melbourne',
  date: dayOffset(23),
  time: '04:00:00',
  isSprintWeekend: false,
  firstPlaceDriverId: null,
  secondPlaceDriverId: null,
  thirdPlaceDriverId: null,
  fastestLapDriverId: null,
  driverOfTheDayId: null,
  completed: false,
};

/** Race comfortably in the future: predictions open. */
export const upcomingRace: Race = { ...baseRace };

/**
 * Race starting in 2 minutes. The backend closes predictions at the 5 minute
 * mark, so this is the "window just slammed shut" case.
 */
export const closingRace: Race = {
  ...baseRace,
  id: '2026-closing',
  raceName: 'Closing Window Grand Prix',
  date: dayOffset(0),
  time: hourOffset(0.03),
};

/** Race already under way but without results yet. */
export const startedRace: Race = {
  ...baseRace,
  id: '2026-started',
  raceName: 'Race In Progress',
  date: dayOffset(-1),
  time: '14:00:00',
  completed: false,
};

/** Finished race with a full set of results. */
export const completedRace: Race = {
  ...baseRace,
  id: '2025-24',
  season: 2025,
  round: 24,
  raceName: 'Abu Dhabi Grand Prix',
  circuitName: 'Yas Marina Circuit',
  country: 'UAE',
  locality: 'Abu Dhabi',
  date: dayOffset(-7),
  time: '14:00:00',
  completed: true,
  firstPlaceDriverId: 'verstappen',
  secondPlaceDriverId: 'norris',
  thirdPlaceDriverId: 'leclerc',
  fastestLapDriverId: 'verstappen',
  driverOfTheDayId: 'norris',
};

export const sprintRace: SprintRace = {
  id: '2026-1-sprint',
  season: 2026,
  round: 1,
  raceName: 'Australian Grand Prix Sprint',
  circuitName: 'Albert Park Grand Prix Circuit',
  country: 'Australia',
  locality: 'Melbourne',
  date: dayOffset(22),
  time: '03:00:00',
  firstPlaceDriverId: null,
  secondPlaceDriverId: null,
  thirdPlaceDriverId: null,
  completed: false,
};

export const fullPrediction: Prediction = {
  firstPlaceDriverId: 'verstappen',
  secondPlaceDriverId: 'norris',
  thirdPlaceDriverId: 'leclerc',
  fastestLapDriverId: 'hamilton',
  driverOfTheDayId: 'russell',
};

export const sprintPrediction: SprintPrediction = {
  firstPlaceDriverId: 'verstappen',
  secondPlaceDriverId: 'norris',
  thirdPlaceDriverId: 'leclerc',
};

/** Three scorers, so the podium has a 1st, 2nd and 3rd to render. */
export const raceResults: PredictionResult[] = [
  {
    userId: testUser.id,
    userName: testUser.name,
    profilePictureUrl: null,
    score: 10,
    prediction: fullPrediction,
    seasonPosition: 1,
    previousSeasonPosition: 2,
  },
  {
    userId: otherUser.id,
    userName: otherUser.name,
    profilePictureUrl: null,
    score: 6,
    prediction: {
      firstPlaceDriverId: 'norris',
      secondPlaceDriverId: 'verstappen',
      thirdPlaceDriverId: 'leclerc',
      fastestLapDriverId: 'norris',
      driverOfTheDayId: 'norris',
    },
    seasonPosition: 2,
    previousSeasonPosition: 1,
  },
  {
    userId: 123,
    userName: 'Third Place',
    profilePictureUrl: null,
    score: 3,
    prediction: {
      firstPlaceDriverId: 'leclerc',
      secondPlaceDriverId: 'hamilton',
      thirdPlaceDriverId: 'russell',
      fastestLapDriverId: 'russell',
      driverOfTheDayId: 'leclerc',
    },
    seasonPosition: 3,
    previousSeasonPosition: 3,
  },
];

/**
 * Five entries on purpose: the page puts the top three on a podium and only
 * ranks 4+ in the table, so a three-entry fixture would never render a table.
 */
export const leaderboard: LeaderboardEntry[] = [
  { userId: testUser.id, userName: testUser.name, profilePictureUrl: null, totalScore: 42 },
  { userId: otherUser.id, userName: otherUser.name, profilePictureUrl: null, totalScore: 31 },
  { userId: 123, userName: 'Third Place', profilePictureUrl: null, totalScore: 17 },
  { userId: 124, userName: 'Fourth Place', profilePictureUrl: null, totalScore: 11 },
  { userId: 125, userName: 'Fifth Place', profilePictureUrl: null, totalScore: 4 },
];

/** Three rounds of the championship graph, matching the totals in `leaderboard`. */
export const seasonProgress = {
  season: completedRace.season,
  rounds: [
    { round: 1, raceId: '2026-1', raceName: 'Bahrain Grand Prix', country: 'Bahrain' },
    { round: 2, raceId: '2026-2', raceName: 'Saudi Arabian Grand Prix', country: 'Saudi Arabia' },
    { round: 3, raceId: '2026-3', raceName: 'Australian Grand Prix', country: 'Australia' },
  ],
  players: leaderboard.map((entry) => ({
    userId: entry.userId,
    userName: entry.userName,
    cumulativePoints: [
      Math.round(entry.totalScore / 3),
      Math.round((entry.totalScore * 2) / 3),
      entry.totalScore,
    ],
  })),
};

/** The slice the leaderboard table actually renders (ranks 4 and below). */
export const leaderboardTableRows = leaderboard.slice(3);

export const statsOverview = {
  totalUsers: 3,
  completedRaces: 24,
  totalPredictions: 68,
  averageScore: 4.2,
  mostPredictedDriver: { driverCode: 'VER', driverName: 'Max Verstappen' },
};
