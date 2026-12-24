import React from 'react';
import type { LeaderboardEntry } from '../../api/client';
import { useLanguage } from '../../contexts/LanguageContext';
import PositionChangeIndicator from '../prediction/PositionChangeIndicator';

interface StandingsTableProps {
  entries: LeaderboardEntry[];
  /** Highlights this user's row and pins it below the cut-off when out of view. */
  currentUserId?: number;
  /** Per-user season position before/after the last completed race, for the +/- column. */
  movements?: Map<number, { current?: number; previous?: number }>;
  /** How many rows to show before the cut-off. */
  limit?: number;
  /** Drops the gap and position-change columns, for narrow placements. */
  compact?: boolean;
  isLoading?: boolean;
}

const positionStyles = (position: number): string => {
  if (position === 1) return 'bg-podium-gold text-gray-900';
  if (position === 2) return 'bg-podium-silver text-gray-900';
  if (position === 3) return 'bg-podium-bronze text-gray-900';
  return 'bg-f1-surface-elevated text-slate-300';
};

const Avatar: React.FC<{ entry: LeaderboardEntry }> = ({ entry }) =>
  entry.profilePictureUrl ? (
    <img
      src={entry.profilePictureUrl}
      alt=""
      loading="lazy"
      className="w-7 h-7 rounded-full object-cover border border-f1-border flex-shrink-0"
    />
  ) : (
    <span className="w-7 h-7 rounded-full bg-f1-surface-elevated border border-f1-border flex items-center justify-center text-[11px] font-bold text-slate-400 flex-shrink-0">
      {entry.userName.charAt(0).toUpperCase()}
    </span>
  );

const StandingsTable: React.FC<StandingsTableProps> = ({
  entries,
  currentUserId,
  movements,
  limit = 8,
  compact = false,
  isLoading = false,
}) => {
  const { t } = useLanguage();

  if (isLoading) {
    return (
      <div className="space-y-px" aria-busy="true">
        {Array.from({ length: 6 }).map((_, i) => (
          <div key={i} className="h-11 bg-f1-surface-elevated/60 animate-pulse rounded-sm" />
        ))}
      </div>
    );
  }

  const leaderScore = entries[0]?.totalScore ?? 0;
  const visible = entries.slice(0, limit);
  const userIndex = currentUserId ? entries.findIndex((e) => e.userId === currentUserId) : -1;
  const userIsBelowCut = userIndex >= limit;

  const renderRow = (entry: LeaderboardEntry, position: number) => {
    const isCurrentUser = entry.userId === currentUserId;
    const gap = leaderScore - entry.totalScore;
    const movement = movements?.get(entry.userId);

    return (
      <tr
        key={entry.userId}
        className={`border-l-2 transition-colors ${
          isCurrentUser
            ? 'border-l-f1-red bg-f1-red/10'
            : 'border-l-transparent hover:bg-f1-surface-elevated/50'
        }`}
      >
        <td className="py-2 pl-2 pr-1 w-10">
          <span
            className={`inline-flex items-center justify-center w-7 h-7 rounded text-sm font-bold tnum ${positionStyles(
              position
            )}`}
          >
            {position}
          </span>
        </td>
        <td className="py-2 px-2">
          <div className="flex items-center gap-2.5 min-w-0">
            <Avatar entry={entry} />
            <span
              className={`font-body text-sm truncate ${
                isCurrentUser ? 'text-white font-semibold' : 'text-slate-300'
              }`}
            >
              {entry.userName}
            </span>
            {isCurrentUser && (
              <span className="text-[10px] uppercase tracking-f1 text-f1-red font-bold flex-shrink-0">
                {t('standings.you')}
              </span>
            )}
          </div>
        </td>
        <td className="py-2 px-2 text-right">
          <span className="text-sm font-bold text-white tnum">{entry.totalScore}</span>
        </td>
        {!compact && (
          <>
            <td className="py-2 px-2 text-right hidden sm:table-cell">
              <span className="text-sm text-slate-500 tnum">{gap === 0 ? '—' : `-${gap}`}</span>
            </td>
            <td className="py-2 pl-2 pr-2 text-right w-12">
              {movement ? (
                <PositionChangeIndicator
                  currentPosition={movement.current}
                  previousPosition={movement.previous}
                />
              ) : (
                <span className="text-xs text-slate-600">-</span>
              )}
            </td>
          </>
        )}
      </tr>
    );
  };

  return (
    <table className="w-full table-fixed">
      <thead>
        <tr className="text-[11px] uppercase tracking-f1 text-slate-500 border-b border-f1-border">
          <th scope="col" className="py-2 pl-2 pr-1 text-left font-medium w-12">
            {t('standings.pos')}
          </th>
          <th scope="col" className="py-2 px-2 text-left font-medium">
            {t('standings.participant')}
          </th>
          <th scope="col" className="py-2 px-2 text-right font-medium w-16">
            {t('standings.points')}
          </th>
          {!compact && (
            <>
              <th
                scope="col"
                className="py-2 px-2 text-right font-medium w-16 hidden sm:table-cell"
              >
                {t('standings.gap')}
              </th>
              <th scope="col" className="py-2 px-2 text-right font-medium w-14">
                <span className="sr-only">{t('standings.change')}</span>
                <span aria-hidden="true">+/-</span>
              </th>
            </>
          )}
        </tr>
      </thead>
      <tbody className="divide-y divide-f1-border/60">
        {visible.map((entry, index) => renderRow(entry, index + 1))}
        {userIsBelowCut && (
          <>
            <tr>
              <td
                colSpan={compact ? 3 : 5}
                className="py-1 text-center text-slate-600 text-xs leading-none"
              >
                ···
              </td>
            </tr>
            {renderRow(entries[userIndex], userIndex + 1)}
          </>
        )}
      </tbody>
    </table>
  );
};

export default StandingsTable;
