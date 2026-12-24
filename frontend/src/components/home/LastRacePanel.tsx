import React from 'react';
import { Link } from 'react-router-dom';
import type { PredictionResult, Race } from '../../api/client';
import { useLanguage } from '../../contexts/LanguageContext';
import { getCountryFlag } from '../../utils/countryFlags';

interface LastRacePanelProps {
  race: Race;
  results: PredictionResult[];
  userId?: number;
  isLoading?: boolean;
}

const medalClass = (position: number): string => {
  if (position === 1) return 'text-podium-gold';
  if (position === 2) return 'text-podium-silver';
  return 'text-podium-bronze';
};

/** How the pool — and you — did in the most recently scored race. */
const LastRacePanel: React.FC<LastRacePanelProps> = ({ race, results, userId, isLoading }) => {
  const { t } = useLanguage();

  const flag = getCountryFlag(race.country);
  const sorted = [...results].sort((a, b) => b.score - a.score);
  const top3 = sorted.slice(0, 3);
  const userIndex = userId ? sorted.findIndex((r) => r.userId === userId) : -1;
  const userResult = userIndex >= 0 ? sorted[userIndex] : null;

  if (isLoading) {
    return <div className="card h-28 animate-pulse" aria-busy="true" />;
  }

  return (
    <div className="card">
      <div className="flex flex-col sm:flex-row sm:items-center gap-4">
        <div className="sm:w-56 flex-shrink-0">
          <div className="flex items-center gap-2">
            {flag && (
              <span className="text-xl leading-none" aria-hidden="true">
                {flag}
              </span>
            )}
            <span className="text-sm font-bold text-white uppercase tracking-f1 truncate">
              {race.raceName}
            </span>
          </div>
          {userResult ? (
            <p className="mt-1 text-sm text-slate-400 font-body">
              {t('lastRace.yourScore')}:{' '}
              <span className="text-white font-bold tnum">{userResult.score}</span>{' '}
              {t('common.points')} · P
              <span className="text-white font-bold tnum">{userIndex + 1}</span>
            </p>
          ) : (
            <p className="mt-1 text-sm text-slate-500 font-body">{t('lastRace.noPrediction')}</p>
          )}
        </div>

        <ol className="flex-1 grid grid-cols-1 sm:grid-cols-3 gap-2 min-w-0">
          {top3.map((result, index) => (
            <li
              key={result.userId}
              className="flex items-center gap-2 bg-f1-surface-elevated rounded px-3 py-2 min-w-0"
            >
              <span className={`text-sm font-bold tnum ${medalClass(index + 1)}`}>
                {index + 1}
              </span>
              <span className="text-sm text-slate-300 font-body truncate flex-1 min-w-0">
                {result.userName}
              </span>
              <span className="text-sm font-bold text-white tnum">{result.score}</span>
            </li>
          ))}
          {top3.length === 0 && (
            <li className="text-sm text-slate-500 font-body col-span-full">
              {t('results.noPredictionsMade')}
            </li>
          )}
        </ol>

        <Link
          to={`/races/${race.id}/results`}
          className="btn btn-outline text-sm flex-shrink-0"
        >
          {t('races.viewResults')}
        </Link>
      </div>
    </div>
  );
};

export default LastRacePanel;
