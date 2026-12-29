import { useEffect, useRef, useState } from 'react';
import { prefersReducedMotion } from './useReducedMotion';

/**
 * How long a number takes to count up. Exported because the championship graph fills at
 * the same pace, and the two drifting apart would be visible on the leaderboard.
 */
export const DURATION_MS = 1600;

/**
 * Counts from 0 up to `value` once, starting after `delayMs`.
 *
 * Returns `value` straight away when the user asked for reduced motion, so the
 * number is never withheld from anyone who turned animation off.
 */
export function useCountUp(value: number, delayMs = 0): number {
  const [display, setDisplay] = useState(() => (prefersReducedMotion() ? value : 0));
  const frameRef = useRef<number | undefined>(undefined);
  const timerRef = useRef<ReturnType<typeof setTimeout> | undefined>(undefined);

  useEffect(() => {
    if (prefersReducedMotion()) {
      setDisplay(value);
      return;
    }

    setDisplay(0);
    let start: number | null = null;

    const step = (timestamp: number) => {
      if (start === null) start = timestamp;
      const progress = Math.min(1, (timestamp - start) / DURATION_MS);
      // Ease-out cubic: fast at first, settling gently on the final number.
      const eased = 1 - Math.pow(1 - progress, 3);
      setDisplay(Math.round(value * eased));
      if (progress < 1) {
        frameRef.current = requestAnimationFrame(step);
      }
    };

    timerRef.current = setTimeout(() => {
      frameRef.current = requestAnimationFrame(step);
    }, delayMs);

    return () => {
      if (timerRef.current !== undefined) clearTimeout(timerRef.current);
      if (frameRef.current !== undefined) cancelAnimationFrame(frameRef.current);
    };
  }, [value, delayMs]);

  return display;
}
