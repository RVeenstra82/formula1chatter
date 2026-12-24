import React from 'react';
import { Link } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import { api } from '../../api/client';
import type { Driver, Prediction, Race, SprintPrediction, SprintRace } from '../../api/client';
import { useLanguage } from '../../contexts/LanguageContext';
import { isLessThanFiveMinutes } from '../../utils/timeUtils';

interface YourPredictionPanelProps {
  race: Race;
  userId: number;
}

/**
 * Shows at a glance whether you already predicted the next race, and what you picked.
 * Doubles as the main call to action when you haven't.
 */
const YourPredictionPanel: React.FC<YourPredictionPanelProps> = ({ race, userId }) => {
  const { t } = useLanguage();

  const { data: prediction, isLoading: isLoadingPrediction } = useQuery<Prediction | null>({
    queryKey: ['prediction', userId, race.id],
    queryFn: () => api.getUserPredictionForRace(userId, race.id),
  });

  const { data: drivers = [] } = useQuery<Driver[]>({
    queryKey: ['drivers', 'active', race.id],
    queryFn: () => api.getActiveDriversForRace(race.id),
  });

  // Only look up the sprint race when this is a sprint weekend.
  const { data: sprintRace } = useQuery<SprintRace | null>({
    queryKey: ['sprintRace', race.season, race.round],
    queryFn: () => api.getSprintRaceBySeasonAndRound(race.season, race.round),
    enabled: !!race.isSprintWeekend,
  });

  const { data: sprintPrediction } = useQuery<SprintPrediction | null>({
    queryKey: ['sprintPrediction', userId, sprintRace?.id],
    queryFn: () => api.getUserSprintPredictionForRace(userId, sprintRace!.id),
    enabled: !!sprintRace?.id,
  });

  const closed = isLessThanFiveMinutes(race.date, race.time);

  const driverName = (driverId: string | undefined): string => {
    if (!driverId) return '—';
    const driver = drivers.find((d) => d.id === driverId);
    return driver ? `${driver.firstName} ${driver.lastName}` : '—';
  };

  if (isLoadingPrediction) {
    return (
      <div className="card space-y-2" aria-busy="true">
        <div className="h-5 w-1/2 bg-f1-surface-elevated animate-pulse rounded" />
        <div className="h-24 bg-f1-surface-elevated animate-pulse rounded" />
      </div>
    );
  }

  // Not predicted yet — make this the loudest thing on the panel.
  if (!prediction) {
    return (
      <div className="card border-l-4 border-l-f1-red" data-testid="your-prediction-panel">
        <p className="text-sm uppercase tracking-f1 font-bold text-f1-red mb-1">
          {closed ? t('prediction.missed') : t('prediction.notYet')}
        </p>
        <p className="text-sm text-slate-400 font-body mb-4">
          {closed ? t('prediction.missedHint') : t('prediction.notYetHint')}
        </p>
        {!closed && (
          <Link to={`/races/${race.id}/predict`} className="btn btn-primary w-full">
            {t('races.makePredict')}
          </Link>
        )}
      </div>
    );
  }

  const rows: { label: string; driverId: string }[] = [
    { label: t('race.firstPlace'), driverId: prediction.firstPlaceDriverId },
    { label: t('race.secondPlace'), driverId: prediction.secondPlaceDriverId },
    { label: t('race.thirdPlace'), driverId: prediction.thirdPlaceDriverId },
    { label: t('race.fastestLap'), driverId: prediction.fastestLapDriverId },
    { label: t('race.driverOfDay'), driverId: prediction.driverOfTheDayId },
  ];

  const sprintMissing = !!sprintRace && !sprintPrediction && !closed;

  return (
    <div className="card" data-testid="your-prediction-panel">
      <div className="flex items-center justify-between gap-3 mb-2">
        <span className="text-xs uppercase tracking-f1 text-slate-500 truncate">
          {race.raceName}
        </span>
        <span className="badge-green flex-shrink-0">{t('prediction.submitted')}</span>
      </div>

      <dl className="divide-y divide-f1-border/60">
        {rows.map((row) => (
          <div key={row.label} className="flex items-baseline justify-between gap-3 py-1.5">
            <dt className="text-xs uppercase tracking-f1 text-slate-500 flex-shrink-0">
              {row.label}
            </dt>
            <dd className="text-sm text-white font-body text-right truncate">
              {driverName(row.driverId)}
            </dd>
          </div>
        ))}
      </dl>

      {sprintMissing && (
        <p className="mt-3 text-sm text-yellow-400 font-body">{t('prediction.sprintMissing')}</p>
      )}

      {closed ? (
        <p className="mt-3 text-xs text-slate-500 font-body">{t('prediction.locked')}</p>
      ) : (
        <Link to={`/races/${race.id}/predict`} className="btn btn-secondary w-full mt-4">
          {t('prediction.change')}
        </Link>
      )}
    </div>
  );
};

export default YourPredictionPanel;
