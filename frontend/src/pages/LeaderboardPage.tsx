import React, { useState, useEffect } from 'react';
import { useQuery } from '@tanstack/react-query';
import { useLanguage } from '../contexts/LanguageContext';
import { useAuth } from '../contexts/AuthContext';
import type {
  LeaderboardEntry,
  Race,
  PredictionResult,
  SeasonInfo,
  SeasonProgress,
} from '../api/client';
import { api } from '../api/client';
import LoginButton from '../components/common/LoginButton';
import PositionChangeIndicator from '../components/prediction/PositionChangeIndicator';
import ChampionHero from '../components/leaderboard/ChampionHero';
import SeasonProgressChart from '../components/leaderboard/SeasonProgressChart';
import type { ChampionEntry } from '../components/leaderboard/ChampionHero';
import { getSeasonState } from '../utils/timeUtils';

type ViewMode = 'season' | 'race' | 'progress';

const LeaderboardPage: React.FC = () => {
  const { t } = useLanguage();
  const { user, isLoading: isLoadingAuth } = useAuth();
  const [viewMode, setViewMode] = useState<ViewMode>('season');
  const [selectedRaceId, setSelectedRaceId] = useState<string | null>(null);

  // Which season the API is answering for; may be a past one off-season.
  const { data: seasonInfo } = useQuery<SeasonInfo>({
    queryKey: ['season-info'],
    queryFn: () => api.getSeasonInfo(),
  });

  // Fetch all races to get completed ones for the race menu
  const { data: allRaces = [] } = useQuery<Race[]>({
    queryKey: ['races', 'all'],
    queryFn: () => api.getCurrentSeasonRaces(),
  });

  // Get completed races for the sidebar menu
  const completedRaces = allRaces
    .filter((race) => race.completed)
    .sort((a, b) => new Date(b.date).getTime() - new Date(a.date).getTime());

  // Set first completed race as default when switching to race mode
  useEffect(() => {
    if (viewMode === 'race' && completedRaces.length > 0 && !selectedRaceId) {
      setSelectedRaceId(completedRaces[0].id);
    }
  }, [viewMode, completedRaces, selectedRaceId]);

  // Fetch season leaderboard
  const { data: seasonLeaderboard = [], isLoading: isLoadingSeason } = useQuery<LeaderboardEntry[]>(
    {
      queryKey: ['leaderboard', 'season'],
      queryFn: () => api.getLeaderboard(),
      enabled: viewMode === 'season',
    }
  );

  // Fetch race leaderboard
  const { data: raceLeaderboard = [], isLoading: isLoadingRace } = useQuery<PredictionResult[]>({
    queryKey: ['leaderboard', 'race', selectedRaceId],
    queryFn: () => api.getRaceLeaderboard(selectedRaceId!),
    enabled: viewMode === 'race' && !!selectedRaceId,
  });

  // Championship graph: only fetched once its tab is opened.
  const {
    data: seasonProgress,
    isLoading: isLoadingProgress,
    isError: isProgressError,
  } = useQuery<SeasonProgress>({
    queryKey: ['leaderboard', 'progress'],
    queryFn: () => api.getSeasonProgress(),
    enabled: viewMode === 'progress',
  });

  const isLoading =
    (viewMode === 'season' && isLoadingSeason) ||
    (viewMode === 'race' && isLoadingRace) ||
    (viewMode === 'progress' && isLoadingProgress);

  if (isLoadingAuth) {
    return (
      <div className="flex justify-center items-center min-h-screen">
        <div className="animate-spin rounded-full h-12 w-12 border-t-2 border-b-2 border-f1-red"></div>
      </div>
    );
  }

  if (!user) {
    return (
      <div className="flex justify-center items-center min-h-[60vh]">
        <div className="card max-w-md w-full p-8 text-center">
          <div className="text-5xl mb-4">🏆</div>
          <h1 className="text-2xl font-bold text-white mb-3 uppercase tracking-f1">
            {t('leaderboard.teaserTitle')}
          </h1>
          <p className="text-slate-400 mb-6">{t('leaderboard.teaserDescription')}</p>
          <div className="bg-f1-surface-elevated rounded-lg border border-f1-border p-4 mb-6 text-left">
            <div className="space-y-3">
              <div className="flex items-center gap-3">
                <span className="text-green-400 font-bold">✓</span>
                <span className="text-slate-300">{t('leaderboard.teaserFeature1')}</span>
              </div>
              <div className="flex items-center gap-3">
                <span className="text-green-400 font-bold">✓</span>
                <span className="text-slate-300">{t('leaderboard.teaserFeature2')}</span>
              </div>
              <div className="flex items-center gap-3">
                <span className="text-green-400 font-bold">✓</span>
                <span className="text-slate-300">{t('leaderboard.teaserFeature3')}</span>
              </div>
            </div>
          </div>
          <LoginButton className="btn btn-primary inline-flex items-center" />
        </div>
      </div>
    );
  }

  if (isLoading) {
    return (
      <div className="flex justify-center items-center min-h-screen">
        <div className="animate-spin rounded-full h-12 w-12 border-t-2 border-b-2 border-f1-red"></div>
      </div>
    );
  }

  const seasonState = getSeasonState(allRaces);

  const renderEmptyState = () => {
    if (seasonState === 'pre-season') {
      return (
        <div className="card p-8 text-center max-w-lg mx-auto">
          <div className="text-6xl mb-4">🏁</div>
          <h3 className="text-lg font-semibold mb-2 text-white">{t('common.seasonNotStarted')}</h3>
          <p className="text-slate-400">{t('common.seasonNotStartedDescription')}</p>
        </div>
      );
    }
    return (
      <div className="card p-8 text-center max-w-lg mx-auto">
        <div className="text-6xl mb-4">⏳</div>
        <h3 className="text-lg font-semibold mb-2 text-white">{t('common.waitingForResults')}</h3>
        <p className="text-slate-400">{t('common.waitingForResultsDescription')}</p>
      </div>
    );
  };

  /** Both view modes carry the same people; only the score field differs. */
  const toChampionEntries = (data: (LeaderboardEntry | PredictionResult)[]): ChampionEntry[] =>
    data.slice(0, 3).map((entry) => ({
      userId: entry.userId,
      userName: entry.userName,
      profilePictureUrl: entry.profilePictureUrl,
      score:
        viewMode === 'season'
          ? (entry as LeaderboardEntry).totalScore
          : (entry as PredictionResult).score,
      seasonPosition: (entry as PredictionResult).seasonPosition,
      previousSeasonPosition: (entry as PredictionResult).previousSeasonPosition,
    }));

  const renderPodium = (data: (LeaderboardEntry | PredictionResult)[]) => (
    <ChampionHero
      entries={toChampionEntries(data)}
      mode={viewMode === 'race' ? 'race' : 'season'}
      racesCompleted={completedRaces.length}
      fieldSize={data.length}
    />
  );

  const renderLeaderboardTable = (data: (LeaderboardEntry | PredictionResult)[]) => {
    const restOfLeaderboard = data.slice(3);

    if (restOfLeaderboard.length === 0) {
      return (
        <div className="card p-8 text-center">
          <p className="text-slate-400 text-lg">
            {viewMode === 'season' ? t('leaderboard.noResults') : t('leaderboard.noRaceResults')}
          </p>
        </div>
      );
    }

    return (
      <div className="card overflow-hidden">
        <table className="min-w-full divide-y divide-f1-border">
          <thead className="bg-f1-bg">
            <tr>
              <th
                scope="col"
                className="px-6 py-3 text-left text-xs font-medium text-slate-500 uppercase tracking-wider"
              >
                {t('leaderboard.position')}
              </th>
              <th
                scope="col"
                className="px-6 py-3 text-left text-xs font-medium text-slate-500 uppercase tracking-wider"
              >
                {t('leaderboard.user')}
              </th>
              <th
                scope="col"
                className="px-6 py-3 text-left text-xs font-medium text-slate-500 uppercase tracking-wider"
              >
                {t('leaderboard.points')}
              </th>
              {viewMode === 'race' && (
                <th
                  scope="col"
                  className="px-6 py-3 text-left text-xs font-medium text-slate-500 uppercase tracking-wider"
                >
                  {t('leaderboard.change')}
                </th>
              )}
            </tr>
          </thead>
          <tbody className="bg-f1-surface divide-y divide-f1-border">
            {restOfLeaderboard.map((entry, index) => (
              <tr
                key={entry.userId}
                className="standings-row"
                // Rows arrive one after another, in standings order. The stagger
                // stops after ten: a row waits at opacity 0 for its whole delay,
                // so without a cap a large league leaves its tail blank for
                // seconds while someone is already scrolled down to it.
                style={{ animationDelay: `${0.9 + Math.min(index, 10) * 0.08}s` }}
              >
                <td className="px-6 py-4 whitespace-nowrap">
                  <span className="standings-pos">{index + 4}</span>
                </td>
                <td className="px-6 py-4 whitespace-nowrap text-base text-slate-200">
                  {entry.userName}
                </td>
                <td className="px-6 py-4 whitespace-nowrap text-base font-bold text-white tnum">
                  {viewMode === 'season'
                    ? (entry as LeaderboardEntry).totalScore
                    : (entry as PredictionResult).score}
                </td>
                {viewMode === 'race' && (
                  <td className="px-6 py-4 whitespace-nowrap text-sm text-slate-300">
                    <PositionChangeIndicator
                      currentPosition={(entry as PredictionResult).seasonPosition}
                      previousPosition={(entry as PredictionResult).previousSeasonPosition}
                    />
                  </td>
                )}
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    );
  };

  return (
    <div className="container mx-auto px-4 py-8">
      <h1 className="flex items-center gap-3 text-3xl sm:text-4xl font-bold uppercase tracking-f1 text-white mb-4">
        <span aria-hidden="true" className="section-mark flex-shrink-0" />
        {t('leaderboard.title')}
      </h1>

      {/* Say plainly when these standings are a finished season rather than a
          live one, which happens between the last race and the new calendar. */}
      {seasonInfo?.isOffSeason && (
        <div
          className="mb-8 rounded-lg border border-podium-gold/30 bg-podium-gold/10 px-4 py-3"
          data-testid="off-season-banner"
        >
          <p className="font-semibold text-podium-gold">
            {t('leaderboard.offSeason').replace('{season}', String(seasonInfo.season))}
          </p>
          <p className="text-sm text-slate-400">{t('leaderboard.offSeasonHint')}</p>
        </div>
      )}

      {/* View Mode Toggle */}
      {completedRaces.length > 0 && (
        <div className="mb-8">
          <div className="flex gap-4">
            <button
              className={`btn ${viewMode === 'season' ? 'btn-primary' : 'btn-secondary'}`}
              onClick={() => setViewMode('season')}
            >
              {t('leaderboard.seasonTotal')}
            </button>
            <button
              className={`btn ${viewMode === 'race' ? 'btn-primary' : 'btn-secondary'}`}
              onClick={() => setViewMode('race')}
            >
              {t('leaderboard.raceResults')}
            </button>
            <button
              className={`btn ${viewMode === 'progress' ? 'btn-primary' : 'btn-secondary'}`}
              onClick={() => setViewMode('progress')}
            >
              {t('leaderboard.progress')}
            </button>
          </div>
        </div>
      )}

      {/* Content */}
      {completedRaces.length === 0 ? (
        renderEmptyState()
      ) : viewMode === 'season' ? (
        <>
          {renderPodium(seasonLeaderboard)}
          {renderLeaderboardTable(seasonLeaderboard)}
        </>
      ) : viewMode === 'progress' ? (
        // Without this the tab would render a bar of buttons and nothing underneath when
        // the request fails: no chart, no explanation.
        seasonProgress ? (
          <SeasonProgressChart progress={seasonProgress} currentUserId={user?.id ?? null} />
        ) : isProgressError ? (
          <div className="card p-8 text-center max-w-lg mx-auto" data-testid="progress-error">
            <div className="text-6xl mb-4">⚠️</div>
            <h3 className="text-lg font-semibold mb-2 text-white">
              {t('leaderboard.progressErrorTitle')}
            </h3>
            <p className="text-slate-400">{t('leaderboard.progressErrorDescription')}</p>
          </div>
        ) : (
          renderEmptyState()
        )
      ) : (
        <div className="flex gap-8">
          {/* Race Sidebar */}
          <div className="w-80 flex-shrink-0">
            <div className="card p-6">
              <h3 className="text-lg font-semibold text-white mb-4">
                {t('leaderboard.selectRace')}
              </h3>
              {completedRaces.length === 0 ? (
                <div className="text-center py-4 text-slate-500">
                  {t('leaderboard.noCompletedRaces')}
                </div>
              ) : (
                <div className="space-y-2">
                  {completedRaces.map((race) => (
                    <button
                      key={race.id}
                      className={`w-full text-left p-2 rounded-lg transition-colors ${
                        selectedRaceId === race.id
                          ? 'bg-f1-red text-white'
                          : 'bg-f1-bg text-slate-300 hover:bg-f1-surface-elevated'
                      }`}
                      onClick={() => setSelectedRaceId(race.id)}
                    >
                      <div className="flex justify-between items-center">
                        <div className="font-medium text-sm">{race.raceName}</div>
                        <div className="text-xs opacity-75">
                          {new Date(race.date).toLocaleDateString()}
                        </div>
                      </div>
                    </button>
                  ))}
                </div>
              )}
            </div>
          </div>

          {/* Race Results */}
          <div className="flex-1">
            {selectedRaceId && completedRaces.length > 0 ? (
              <>
                {renderPodium(raceLeaderboard)}
                {renderLeaderboardTable(raceLeaderboard)}
              </>
            ) : (
              <div className="text-center py-12 text-slate-500">
                {t('leaderboard.noCompletedRaces')}
              </div>
            )}
          </div>
        </div>
      )}
    </div>
  );
};

export default LeaderboardPage;
