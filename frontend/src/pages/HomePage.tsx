import React, { useMemo } from 'react';
import { Link } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import { api } from '../api/client';
import type {
  LeaderboardEntry,
  Prediction,
  PredictionResult,
  Race,
  SeasonInfo,
} from '../api/client';
import RaceCard from '../components/race/RaceCard';
import SectionHeading from '../components/common/SectionHeading';
import StandingsTable from '../components/home/StandingsTable';
import NextRacePanel from '../components/home/NextRacePanel';
import YourPredictionPanel from '../components/home/YourPredictionPanel';
import UpcomingRacesPanel from '../components/home/UpcomingRacesPanel';
import LastRacePanel from '../components/home/LastRacePanel';
import { useAuth } from '../contexts/AuthContext';
import { useLanguage } from '../contexts/LanguageContext';
import { getSeasonState, hasRaceStarted, isLessThanFiveMinutes } from '../utils/timeUtils';

const StatTile: React.FC<{ label: string; value: string; suffix?: string; accent?: boolean }> = ({
  label,
  value,
  suffix,
  accent = false,
}) => (
  <div className={`card py-3 ${accent ? 'border-l-4 border-l-f1-red' : ''}`}>
    <div className="text-[11px] uppercase tracking-f1 text-slate-500">{label}</div>
    <div className="text-2xl font-bold text-white tnum leading-tight">
      {value}
      {suffix && <span className="text-base font-normal text-slate-500 ml-1">{suffix}</span>}
    </div>
  </div>
);

const HomePage: React.FC = () => {
  const { user, login } = useAuth();
  const { t } = useLanguage();

  const { data: nextRace, isLoading: isLoadingRace } = useQuery<Race>({
    queryKey: ['nextRace'],
    queryFn: () => api.getNextRace(),
  });

  const { data: allRaces = [] } = useQuery<Race[]>({
    queryKey: ['races', 'all'],
    queryFn: () => api.getCurrentSeasonRaces(),
  });

  // Shares its cache key with LeaderboardPage.
  const { data: seasonInfo } = useQuery<SeasonInfo>({
    queryKey: ['season-info'],
    queryFn: () => api.getSeasonInfo(),
  });

  // Only fetched once logged in: participant names are not public information.
  const { data: leaderboard = [], isLoading: isLoadingLeaderboard } = useQuery<LeaderboardEntry[]>({
    queryKey: ['leaderboard', 'season'],
    queryFn: () => api.getLeaderboard(),
    enabled: !!user,
  });

  const lastCompletedRace = useMemo(
    () =>
      allRaces
        .filter((race) => race.completed)
        .sort((a, b) => new Date(b.date).getTime() - new Date(a.date).getTime())[0] ?? null,
    [allRaces]
  );

  const { data: lastRaceResults = [], isLoading: isLoadingLastRace } = useQuery<PredictionResult[]>(
    {
      queryKey: ['leaderboard', 'race', lastCompletedRace?.id],
      queryFn: () => api.getRaceLeaderboard(lastCompletedRace!.id),
      enabled: !!user && !!lastCompletedRace,
    }
  );

  // Shares its cache key with YourPredictionPanel, so this costs no extra request.
  const { data: nextRacePrediction } = useQuery<Prediction | null>({
    queryKey: ['prediction', user?.id, nextRace?.id],
    queryFn: () => api.getUserPredictionForRace(user!.id, nextRace!.id),
    enabled: !!user && !!nextRace,
  });

  /** Position gained/lost in the last scored race, keyed by user. */
  const movements = useMemo(() => {
    const map = new Map<number, { current?: number; previous?: number }>();
    lastRaceResults.forEach((result) => {
      if (result.seasonPosition && result.previousSeasonPosition) {
        map.set(result.userId, {
          current: result.seasonPosition,
          previous: result.previousSeasonPosition,
        });
      }
    });
    return map;
  }, [lastRaceResults]);

  const upcomingRaces = useMemo(
    () =>
      allRaces
        .filter((race) => !race.completed && !hasRaceStarted(race.date, race.time))
        .filter((race) => race.id !== nextRace?.id)
        .sort((a, b) => new Date(a.date).getTime() - new Date(b.date).getTime())
        .slice(0, 4),
    [allRaces, nextRace]
  );

  const userStanding = useMemo(() => {
    if (!user || leaderboard.length === 0) return null;
    const index = leaderboard.findIndex((entry) => entry.userId === user.id);
    if (index === -1) return null;
    return {
      position: index + 1,
      total: leaderboard.length,
      score: leaderboard[index].totalScore,
      gap: leaderboard[0].totalScore - leaderboard[index].totalScore,
    };
  }, [user, leaderboard]);

  const seasonState = allRaces.length > 0 ? getSeasonState(allRaces) : null;
  const hasStandings = leaderboard.length > 0 && seasonState === 'data-available';

  const predictionOpen = nextRace ? !isLessThanFiveMinutes(nextRace.date, nextRace.time) : false;
  const showPredictReminder = !!user && !!nextRace && predictionOpen && !nextRacePrediction;

  // ---------------------------------------------------------------- logged out
  if (!user) {
    return (
      <div>
        <div className="relative text-center mb-8 sm:mb-12 py-12 px-4 overflow-hidden">
          <div className="absolute inset-0 bg-gradient-to-b from-f1-red/5 to-transparent"></div>

          <div className="relative z-10">
            <h1 className="text-2xl sm:text-3xl lg:text-5xl font-bold mb-4 uppercase tracking-f1">
              <span className="text-f1-red drop-shadow-[0_0_15px_rgba(225,6,0,0.5)]">
                Formula 1
              </span>
              <br />
              <span className="text-white">{t('home.title')}</span>
            </h1>
            <p className="text-lg sm:text-xl text-slate-400 mb-6 px-4 font-body">
              {t('home.subtitle')}
            </p>

            <button
              onClick={login}
              className="btn btn-primary text-base sm:text-lg px-6 sm:px-8 py-3 red-glow-hover"
            >
              {t('home.loginToStart')}
            </button>
          </div>

          <div className="absolute top-0 left-0 w-1 h-full bg-gradient-to-b from-f1-red to-transparent"></div>
        </div>

        <div className="grid grid-cols-1 lg:grid-cols-3 gap-6 mb-8">
          <div className="lg:col-span-2">
            <SectionHeading title={t('races.nextRace')} />
            {isLoadingRace ? (
              <div className="card animate-pulse min-h-[220px]" aria-busy="true" />
            ) : nextRace ? (
              <RaceCard race={nextRace} isNext={true} carbon={false} />
            ) : (
              <div className="card">
                <p className="text-slate-400">{t('home.noUpcomingRaces')}</p>
              </div>
            )}
          </div>

          {/* No participant names before login — the standings stay behind the login. */}
          <div>
            <SectionHeading title={t('standings.title')} />
            <div className="card flex flex-col items-start gap-3">
              <span aria-hidden="true" className="text-slate-600">
                <svg className="w-7 h-7" fill="none" stroke="currentColor" viewBox="0 0 24 24">
                  <path
                    strokeLinecap="round"
                    strokeLinejoin="round"
                    strokeWidth={1.5}
                    d="M16.5 10.5V6.75a4.5 4.5 0 10-9 0v3.75m-.75 11.25h10.5a2.25 2.25 0 002.25-2.25v-6.75a2.25 2.25 0 00-2.25-2.25H6.75a2.25 2.25 0 00-2.25 2.25v6.75a2.25 2.25 0 002.25 2.25z"
                  />
                </svg>
              </span>
              <p className="text-sm text-slate-400 font-body">{t('leaderboard.loginToView')}</p>
              <button onClick={login} className="btn btn-secondary">
                {t('common.login')}
              </button>
            </div>
          </div>
        </div>

        <div className="mb-8">
          <SectionHeading title={t('home.howItWorks')} />
          <div className="card grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
            {[t('home.step1'), t('home.step2'), t('home.step3'), t('home.step4')].map(
              (step, index) => (
                <div key={index} className="flex items-start gap-3">
                  <span className="bg-f1-red text-white rounded-full w-7 h-7 flex items-center justify-center flex-shrink-0 text-sm font-bold">
                    {index + 1}
                  </span>
                  <p className="text-sm text-slate-300 font-body">{step}</p>
                </div>
              )
            )}
          </div>
        </div>
      </div>
    );
  }

  // ----------------------------------------------------------------- logged in
  return (
    <div className="pb-8">
      <div className="flex flex-wrap items-baseline justify-between gap-2 mb-5">
        <h1 className="text-xl sm:text-2xl font-bold uppercase tracking-f1 text-white">
          {t('home.welcome')}, <span className="text-f1-red">{user.name.split(' ')[0]}</span>
        </h1>
        {(seasonInfo?.season ?? nextRace?.season) && (
          <span className="text-sm text-slate-500 font-body">
            {t('races.season')} {seasonInfo?.season ?? nextRace?.season}
          </span>
        )}
      </div>

      {/* Mobile-only nudge: on large screens the prediction panel on the right carries this CTA. */}
      {showPredictReminder && nextRace && (
        <div className="card border-l-4 border-l-f1-red mb-6 flex flex-col sm:flex-row sm:items-center gap-3 lg:hidden">
          <p className="flex-1 text-sm text-slate-300 font-body">
            <span className="text-white font-semibold">{t('prediction.notYet')}</span>{' '}
            {t('prediction.reminderFor')} {nextRace.raceName}.
          </p>
          <Link to={`/races/${nextRace.id}/predict`} className="btn btn-primary flex-shrink-0">
            {t('races.makePredict')}
          </Link>
        </div>
      )}

      {userStanding && (
        <div className="grid grid-cols-3 gap-3 sm:gap-4 mb-6">
          <StatTile
            label={t('standings.yourPosition')}
            value={`P${userStanding.position}`}
            suffix={`/ ${userStanding.total}`}
            accent
          />
          <StatTile label={t('standings.yourPoints')} value={`${userStanding.score}`} />
          <StatTile
            label={t('standings.gapToLeader')}
            value={userStanding.gap === 0 ? '—' : `-${userStanding.gap}`}
          />
        </div>
      )}

      <div className="grid grid-cols-1 lg:grid-cols-3 gap-6">
        {/* Standings — the thing you came here to check */}
        <div className="lg:col-span-2 space-y-6">
          <section>
            <SectionHeading
              title={t('standings.title')}
              subtitle={
                hasStandings ? `${leaderboard.length} ${t('standings.participants')}` : undefined
              }
              action={
                hasStandings ? (
                  <Link
                    to="/leaderboard"
                    className="text-xs uppercase tracking-f1 text-slate-400 hover:text-f1-red transition-colors"
                  >
                    {t('standings.viewAll')}
                  </Link>
                ) : undefined
              }
            />
            {/* Say plainly when these standings are a finished season rather than a
                live one, which happens between the last race and the new calendar. */}
            {seasonInfo?.isOffSeason && (
              <div
                className="mb-3 rounded-lg border border-podium-gold/30 bg-podium-gold/10 px-4 py-2"
                data-testid="off-season-banner"
              >
                <p className="text-sm font-semibold text-podium-gold">
                  {t('leaderboard.offSeason').replace('{season}', String(seasonInfo.season))}
                </p>
                <p className="text-xs text-slate-400 font-body">{t('leaderboard.offSeasonHint')}</p>
              </div>
            )}
            <div className="card">
              {hasStandings || isLoadingLeaderboard ? (
                <StandingsTable
                  entries={leaderboard}
                  currentUserId={user.id}
                  movements={movements}
                  limit={10}
                  isLoading={isLoadingLeaderboard}
                />
              ) : (
                <p className="text-sm text-slate-400 font-body">
                  {seasonState === 'pre-season'
                    ? t('common.seasonNotStartedDescription')
                    : t('common.waitingForResultsDescription')}
                </p>
              )}
            </div>
          </section>

          {lastCompletedRace && (
            <section>
              <SectionHeading title={t('lastRace.title')} />
              <LastRacePanel
                race={lastCompletedRace}
                results={lastRaceResults}
                userId={user.id}
                isLoading={isLoadingLastRace}
              />
            </section>
          )}
        </div>

        {/* Next race, your prediction, what's coming */}
        <div className="space-y-6">
          <section>
            <SectionHeading title={t('home.nextGrandPrix')} />
            {isLoadingRace ? (
              <div className="card animate-pulse min-h-[180px]" aria-busy="true" />
            ) : nextRace ? (
              <NextRacePanel race={nextRace} />
            ) : (
              <div className="card">
                <p className="text-sm text-slate-400 font-body">{t('home.noUpcomingRaces')}</p>
              </div>
            )}
          </section>

          {nextRace && (
            <section>
              <SectionHeading title={t('predict.yourPrediction')} />
              <YourPredictionPanel race={nextRace} userId={user.id} />
            </section>
          )}

          {upcomingRaces.length > 0 && (
            <section>
              <SectionHeading
                title={t('home.calendar')}
                action={
                  <Link
                    to="/races"
                    className="text-xs uppercase tracking-f1 text-slate-400 hover:text-f1-red transition-colors"
                  >
                    {t('standings.viewAll')}
                  </Link>
                }
              />
              <div className="card">
                <UpcomingRacesPanel races={upcomingRaces} />
              </div>
            </section>
          )}
        </div>
      </div>
    </div>
  );
};

export default HomePage;
