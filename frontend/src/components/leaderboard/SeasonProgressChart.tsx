import React, { useEffect, useMemo, useRef, useState } from 'react';
import {
  CartesianGrid,
  Line,
  LineChart,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts';
import type { SeasonProgress } from '../../api/client';
import { useLanguage } from '../../contexts/LanguageContext';
import { DURATION_MS as ANIMATION_MS } from '../../hooks/useCountUp';
import { useReducedMotion } from '../../hooks/useReducedMotion';

const COLORS = {
  /** The signed-in player. 3.7:1 against the card surface, enough for a graphical object. */
  you: '#e10600',
  /**
   * Everyone else. Deliberately a context grey, not a series colour of its own, but a
   * light enough one to clear 3:1 against the card at the resting opacity below.
   */
  others: '#94a3b8',
  grid: '#2d2d44',
  axis: '#94a3b8',
};

/** Resting opacity of a grey line: #94a3b8 at 0.6 over #15151e is 3.3:1, just over WCAG 1.4.11. */
const OTHERS_RESTING_OPACITY = 0.6;
/** The dimmed state during a hover. Meant to recede; the lifted line carries the meaning. */
const OTHERS_DIMMED_OPACITY = 0.12;

/** Recharts keys a series by object property, so each player needs a stable key. */
function seriesKey(userId: number): string {
  return `p${userId}`;
}

/** Marks the invisible hit line so the delegated hover handler can read the player off it. */
const HIT_CLASS = 'season-progress-hit';

interface Props {
  progress: SeasonProgress;
  /** Null when nobody is signed in; then no line is highlighted. */
  currentUserId: number | null;
}

const SeasonProgressChart: React.FC<Props> = ({ progress, currentUserId }) => {
  const { t } = useLanguage();
  const [hoveredUserId, setHoveredUserId] = useState<number | null>(null);
  const containerRef = useRef<HTMLDivElement>(null);
  const reducedMotion = useReducedMotion();

  // Recharts does not forward a Line's mouse events to the rendered path, so the hover is
  // delegated from the container and the player read off the hit line's own class.
  useEffect(() => {
    const container = containerRef.current;
    if (!container) return undefined;

    const onOver = (event: Event) => {
      const target = event.target as Element | null;
      const hit = target?.closest?.(`.${HIT_CLASS}`);
      const id = hit?.getAttribute('class')?.match(/season-progress-hit-(\d+)/)?.[1];
      setHoveredUserId(id === undefined ? null : Number(id));
    };
    const onLeave = () => setHoveredUserId(null);

    container.addEventListener('mouseover', onOver);
    container.addEventListener('mouseleave', onLeave);
    return () => {
      container.removeEventListener('mouseover', onOver);
      container.removeEventListener('mouseleave', onLeave);
    };
  }, []);

  const rows = useMemo(
    () =>
      progress.rounds.map((round, index) => {
        const row: Record<string, string | number> = {
          round: round.round,
          label: `R${round.round}`,
          raceName: round.raceName,
        };
        progress.players.forEach((player) => {
          row[seriesKey(player.userId)] = player.cumulativePoints[index];
        });
        return row;
      }),
    [progress]
  );

  if (progress.rounds.length === 0 || progress.players.length === 0) {
    return (
      <div className="card text-center text-slate-400 py-10">{t('leaderboard.noResults')}</div>
    );
  }

  const animate = !reducedMotion;

  // Someone who has not predicted this season has no line, so promising one in the
  // legend would send them looking for something that is not there.
  const hasOwnLine = progress.players.some((player) => player.userId === currentUserId);

  return (
    <div className="card">
      <h2 className="text-lg font-semibold mb-1">{t('leaderboard.progressTitle')}</h2>
      <p className="text-sm text-slate-400 mb-4">{t('leaderboard.progressSubtitle')}</p>

      {/* The <details> table below carries exactly these numbers and is reachable by
          keyboard, so the SVG is hidden from screen readers rather than read out as a
          pile of bare axis ticks. */}
      <div className="h-80 w-full" ref={containerRef} aria-hidden="true">
        <ResponsiveContainer width="100%" height="100%">
          <LineChart data={rows} margin={{ top: 8, right: 16, bottom: 8, left: -16 }}>
            <CartesianGrid stroke={COLORS.grid} strokeDasharray="3 3" vertical={false} />
            <XAxis
              dataKey="label"
              stroke={COLORS.axis}
              tickLine={false}
              axisLine={{ stroke: COLORS.grid }}
              fontSize={12}
            />
            <YAxis
              stroke={COLORS.axis}
              tickLine={false}
              axisLine={false}
              fontSize={12}
              allowDecimals={false}
              width={44}
            />
            <Tooltip
              content={
                <ProgressTooltip
                  progress={progress}
                  currentUserId={currentUserId}
                  hoveredUserId={hoveredUserId}
                />
              }
              cursor={{ stroke: COLORS.axis, strokeDasharray: '3 3' }}
            />

            {progress.players.map((player) => {
              const isYou = player.userId === currentUserId;
              const isHovered = player.userId === hoveredUserId;
              const someoneHovered = hoveredUserId !== null;

              return (
                <Line
                  key={player.userId}
                  type="monotone"
                  dataKey={seriesKey(player.userId)}
                  name={player.userName}
                  stroke={isYou ? COLORS.you : COLORS.others}
                  strokeWidth={isHovered || (isYou && !someoneHovered) ? 3 : 2}
                  strokeOpacity={lineOpacity({ isYou, isHovered, someoneHovered })}
                  dot={false}
                  activeDot={{ r: isYou || isHovered ? 5 : 4, strokeWidth: 0 }}
                  isAnimationActive={animate}
                  animationDuration={ANIMATION_MS}
                  animationEasing="ease-out"
                />
              );
            })}

            {/* Transparent, far wider copies: a 2px line is too thin to aim at, so these
                carry the hover. Drawn last so they sit on top of the visible lines. */}
            {progress.players.map((player) => (
              <Line
                key={`hit-${player.userId}`}
                type="monotone"
                dataKey={seriesKey(player.userId)}
                stroke="transparent"
                strokeWidth={14}
                dot={false}
                activeDot={false}
                isAnimationActive={false}
                legendType="none"
                className={`${HIT_CLASS} ${HIT_CLASS}-${player.userId}`}
                style={{ cursor: 'pointer' }}
              />
            ))}
          </LineChart>
        </ResponsiveContainer>
      </div>

      <ul className="flex flex-wrap gap-4 mt-3 text-sm text-slate-400">
        {hasOwnLine && (
          <li className="flex items-center gap-2">
            <span
              aria-hidden="true"
              className="inline-block w-4 h-0.5 rounded"
              style={{ backgroundColor: COLORS.you }}
            />
            {t('leaderboard.progressYou')}
          </li>
        )}
        <li className="flex items-center gap-2">
          <span
            aria-hidden="true"
            className="inline-block w-4 h-0.5 rounded opacity-60"
            style={{ backgroundColor: COLORS.others }}
          />
          {t('leaderboard.progressOthers')}
        </li>
      </ul>

      <ProgressTable
        progress={progress}
        currentUserId={currentUserId}
        hoveredUserId={hoveredUserId}
        onHover={setHoveredUserId}
      />
    </div>
  );
};

interface TooltipInjectedProps {
  /** Recharts injects these; its own exported type does not include this shape of `payload`. */
  active?: boolean;
  payload?: { payload?: { round?: number } }[];
}

/**
 * Picking a line out of the field by lifting it and dimming the rest, rather than by
 * giving it a colour. Colour runs out after a handful of series; this does not.
 */
function lineOpacity({
  isYou,
  isHovered,
  someoneHovered,
}: {
  isYou: boolean;
  isHovered: boolean;
  someoneHovered: boolean;
}): number {
  if (isHovered) return 1;
  // The red only just clears 3:1 at full strength, so your own line steps back by losing
  // weight rather than opacity; fading it would push it under the contrast floor.
  if (isYou) return 1;
  return someoneHovered ? OTHERS_DIMMED_OPACITY : OTHERS_RESTING_OPACITY;
}

/** Lists every player's standing at the hovered race, best first. */
const ProgressTooltip: React.FC<
  TooltipInjectedProps & {
    progress: SeasonProgress;
    currentUserId: number | null;
    hoveredUserId: number | null;
  }
> = ({ active, payload, progress, currentUserId, hoveredUserId }) => {
  if (!active) return null;

  // Recharts hands the whole row back, so the round comes off the data rather than out of
  // the axis label — no rebuilding `R${n}` and comparing strings.
  const hoveredRound = payload?.[0]?.payload?.round;
  const index = progress.rounds.findIndex((round) => round.round === hoveredRound);
  if (index < 0) return null;

  const round = progress.rounds[index];
  const standings = progress.players
    .map((player) => ({
      userId: player.userId,
      userName: player.userName,
      points: player.cumulativePoints[index],
    }))
    .sort((a, b) => b.points - a.points);

  return (
    <div className="bg-f1-surface-elevated border border-f1-border rounded-lg px-3 py-2 text-sm shadow-lg">
      <p className="font-semibold text-white mb-1">
        R{round.round} · {round.raceName}
      </p>
      <ol className="space-y-0.5">
        {standings.map((entry, position) => (
          <li
            key={entry.userId}
            className={tooltipRowClass({
              isYou: entry.userId === currentUserId,
              isHovered: entry.userId === hoveredUserId,
              someoneHovered: hoveredUserId !== null,
            })}
          >
            {position + 1}. {entry.userName} — {entry.points}
          </li>
        ))}
      </ol>
    </div>
  );
};

function tooltipRowClass({
  isYou,
  isHovered,
  someoneHovered,
}: {
  isYou: boolean;
  isHovered: boolean;
  someoneHovered: boolean;
}): string {
  if (isHovered) return 'text-white font-semibold';
  // text-f1-red is 3.3:1 on this surface — fine for a line, under AA for text. red-400 is 5.9:1.
  if (isYou) return 'text-red-400 font-semibold';
  return someoneHovered ? 'text-slate-400' : 'text-slate-300';
}

function tableRowClass({ isYou, isHovered }: { isYou: boolean; isHovered: boolean }): string {
  const base = 'border-t border-f1-border transition-colors';
  if (isHovered) return `${base} bg-f1-surface-elevated text-white`;
  // Same reason as above: on the card surface text-f1-red is 3.7:1, text-red-400 is 6.6:1.
  if (isYou) return `${base} text-red-400`;
  return `${base} text-slate-200`;
}

/**
 * The same numbers as a table, for screen readers and for anyone who would rather
 * read the figures than the lines. Hovering a row also lifts that player's line out
 * of the chart above, which is the easier aim of the two on a desktop.
 */
const ProgressTable: React.FC<{
  progress: SeasonProgress;
  currentUserId: number | null;
  hoveredUserId: number | null;
  onHover: (userId: number | null) => void;
}> = ({ progress, currentUserId, hoveredUserId, onHover }) => {
  const { t } = useLanguage();

  return (
    <details className="mt-4">
      <summary className="cursor-pointer text-sm text-slate-400 hover:text-slate-200">
        {t('leaderboard.progressTable')}
      </summary>
      <div className="overflow-x-auto mt-3">
        <table className="w-full text-sm">
          <caption className="sr-only">{t('leaderboard.progressTitle')}</caption>
          <thead>
            <tr className="text-slate-400 text-left">
              <th scope="col" className="py-1 pr-4 font-medium">
                {t('leaderboard.user')}
              </th>
              {progress.rounds.map((round) => (
                <th key={round.raceId} scope="col" className="py-1 px-2 font-medium text-right">
                  R{round.round}
                </th>
              ))}
            </tr>
          </thead>
          <tbody>
            {progress.players.map((player) => (
              <tr
                key={player.userId}
                // Pointing at a row lights up that player's line, and the other way round.
                // Focus does the same, so tabbing through the table works like hovering it.
                tabIndex={0}
                onMouseEnter={() => onHover(player.userId)}
                onMouseLeave={() => onHover(null)}
                onFocus={() => onHover(player.userId)}
                onBlur={() => onHover(null)}
                className={tableRowClass({
                  isYou: player.userId === currentUserId,
                  isHovered: player.userId === hoveredUserId,
                })}
              >
                <th scope="row" className="py-1 pr-4 font-normal text-left">
                  {player.userName}
                </th>
                {player.cumulativePoints.map((points, index) => (
                  <td key={progress.rounds[index].raceId} className="py-1 px-2 text-right">
                    {points}
                  </td>
                ))}
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </details>
  );
};

export default SeasonProgressChart;
